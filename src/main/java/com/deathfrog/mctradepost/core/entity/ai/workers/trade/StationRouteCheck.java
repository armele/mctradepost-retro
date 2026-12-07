package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Runs the stationmaster's route policy and bounded external admission on the server thread. */
@EventBusSubscriber(modid = MCTradePostMod.MODID)
public final class StationRouteCheck
{
    private static final int WAIT_TICKS = 100;
    private static final int TICKET_RADIUS = 2;
    @SuppressWarnings("null")
    private static final TicketType<UUID> TICKET = TicketType.create(
        "mctradepost_endpoint_admission", UUID::compareTo, WAIT_TICKS + 2);
    private static final List<Pending> PENDING = new ArrayList<>();

    /** Outcome of the admission stage after applying the physical route policy. */
    public enum Admission
    {
        NOT_REQUIRED, ADMITTED, REFUSED, READINESS_TIMEOUT, MISSING_ENDPOINT, ADAPTER_ERROR, NOT_RUN, CANCELLED
    }

    /**
     * Describes a completed check.
     *
     * @param route physical route result, if evaluated
     * @param admission outcome of external admission
     * @param validatedCache whether the route came from cached validation
     */
    public record Result(@Nullable RouteConnectionResult route, Admission admission, boolean validatedCache)
    {
        /** @return whether production may commit this connection */
        public boolean connected()
        {
            return route != null && route.isConnected()
                && (admission == Admission.ADMITTED || admission == Admission.NOT_REQUIRED);
        }
    }

    private StationRouteCheck()
    {
    }

    /**
     * Checks one destination using the supplied cache snapshot and completes on the server thread.
     *
     * @param station source station
     * @param remote destination
     * @param cached current cached result, if any
     * @param active caller-specific lifecycle check
     * @param complete receives the result without any connection cache writes by this class
     */
    public static void check(BuildingStation station, @Nonnull StationData remote, @Nullable RouteConnectionResult cached,
        BooleanSupplier active, Consumer<Result> complete)
    {
        check(station, remote, cached, false, active, complete);
    }

    /**
     * Checks a destination, optionally bypassing cached validation to search with chunk loading enabled.
     *
     * @param station source station
     * @param remote destination
     * @param cached current cached result, if any
     * @param forceChunkLoading whether to run a fresh search with the existing chunk-loading limits
     * @param active caller-specific lifecycle check
     * @param complete receives the result without any connection cache writes by this class
     */
    @SuppressWarnings("null")
    public static void check(BuildingStation station, @Nonnull StationData remote, @Nullable RouteConnectionResult cached,
        boolean forceChunkLoading, BooleanSupplier active, Consumer<Result> complete)
    {
        MinecraftServer server = station.getColony().getWorld().getServer();
        BooleanSupplier eligible = () -> active.getAsBoolean() && station.getStationmaster() != null
            && station.getColony().getServerBuildingManager().getBuilding(station.getPosition()) == station
            && station.shouldAttemptConnection(remote);
        if (server == null || !eligible.getAsBoolean())
        {
            complete.accept(new Result(null, Admission.NOT_RUN, false));
            return;
        }

        ITradeEndpoint endpoint = remote.isAdapterEndpoint() ? remote.getEndpoint() : null;

        ServerLevel level = server.getLevel(remote.getDimension());
        if (remote.isAdapterEndpoint() && endpoint == null
            && (TradeEndpointRegistry.getDescriptor(remote.getGlobalPosition()) == null || missingBlock(level, remote)))
        {
            complete.accept(new Result(null, Admission.MISSING_ENDPOINT, false));
            return;
        }

        BlockPos anchor = remote.getRouteStartPosition();
        boolean established = cached != null && cached.isConnected();
        BlockPos cachedAnchor = cached == null ? null : cached.externalAdmissionAnchor;
        if (cachedAnchor == null && established && remote.isAdapterEndpoint())
        {
            cachedAnchor = cached.closestPoint;
        }
        boolean anchorChanged = cachedAnchor != null && !anchor.equals(cachedAnchor);
        boolean validate = !forceChunkLoading && cached != null && !anchorChanged
            && (established || anchor.equals(cached.externalAdmissionAnchor));
        
        RouteConnectionResult route = null;
        if (validate)
        {
            route = new RouteConnectionResult(cached.connected, cached.closestPoint, cached.route, cached.lastChecked, cached.failureDiagnostic);
            route.setConsecutiveDiscoveryFailures(cached.getConsecutiveDiscoveryFailures());
            route.setConnected(TradeRouteConnection.validateExistingRoute(server, route)
                && (remote.isAdapterEndpoint() ? AirRouteConnection.validateCachedExternalRoute(station, route.getRoute())
                    : AirRouteConnection.validateCachedRoute(station, remote.getStation(), route.getRoute())));
        }

        if (!validate || (!established && !route.isConnected()))
        {
            route = discover(station, remote, cached, forceChunkLoading || cached == null || anchorChanged || validate);
            validate = false;
        }

        BlockPos searchedAnchor = validate || route.closestPoint == null ? anchor : route.closestPoint;
        route.externalAdmissionAnchor = remote.isAdapterEndpoint() && route.isConnected() ? searchedAnchor : null;
        if (!route.isConnected() || !remote.isAdapterEndpoint() || (established && !anchorChanged))
        {
            complete.accept(new Result(route, Admission.NOT_REQUIRED, validate));
            return;
        }

        if (endpoint != null)
        {
            complete.accept(new Result(route, admit(endpoint, station), validate));
            return;
        }

        if (level == null)
        {
            complete.accept(new Result(route, Admission.READINESS_TIMEOUT, validate));
            return;
        }
        Pending pending = new Pending(station, remote, cached, eligible, complete, route, validate, searchedAnchor,
            level, new ChunkPos(remote.getBuildingPosition()), UUID.randomUUID(), server.getTickCount());
        level.getChunkSource().addRegionTicket(TICKET, pending.chunk, TICKET_RADIUS, pending.key);
        PENDING.add(pending);
    }

    private static boolean missingBlock(@Nullable ServerLevel level, StationData remote)
    {
        BlockPos position = remote.getBuildingPosition();

        if (position == null) return true;

        return level != null && level.isLoaded(position) && !(level.getBlockEntity(position) instanceof ITradeEndpoint);
    }

    private static RouteConnectionResult discover(BuildingStation station, StationData remote,
        @Nullable RouteConnectionResult cached, boolean loadChunks)
    {
        RouteConnectionResult route = TradeRouteConnection.findRoute(station, remote, loadChunks);
        route.recordDiscoveryOutcome(cached);
        return route;
    }

    private static Admission admit(ITradeEndpoint endpoint, @Nonnull BuildingStation station)
    {
        try
        {
            return endpoint.mayConnect(new StationData(station)) ? Admission.ADMITTED : Admission.REFUSED;
        }
        catch (RuntimeException exception)
        {
            MCTradePostMod.LOGGER.error("Trade endpoint admission failed.", exception);
            return Admission.ADAPTER_ERROR;
        }
    }

    /** @param event completed server tick used to advance pending admission attempts */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event)
    {
        for (Pending pending : new ArrayList<>(PENDING))
        {
            Result result;
            try
            {
                result = pending.poll(event.getServer().getTickCount());
            }
            catch (RuntimeException exception)
            {
                MCTradePostMod.LOGGER.error("Trade endpoint readiness check failed.", exception);
                result = new Result(pending.route, Admission.ADAPTER_ERROR, pending.validatedCache);
            }
            if (result != null)
            {
                PENDING.remove(pending);
                try
                {
                    pending.complete.accept(result);
                }
                catch (RuntimeException exception)
                {
                    MCTradePostMod.LOGGER.error("Trade route check completion failed.", exception);
                }
                finally
                {
                    pending.release();
                }
            }
        }
    }

    /** @param event server stopping event used to release outstanding tickets */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event)
    {
        for (Pending pending : PENDING)
        {
            pending.release();
        }
        PENDING.clear();
    }

    private record Pending(@Nonnull BuildingStation station, StationData remote, @Nullable RouteConnectionResult cached,
        BooleanSupplier eligible, Consumer<Result> complete, RouteConnectionResult route, boolean validatedCache,
        BlockPos anchor, ServerLevel level, ChunkPos chunk, UUID key, int started)
    {
        @SuppressWarnings("null")
        private Result poll(int now)
        {
            if (!eligible.getAsBoolean() || level.getServer().getLevel(level.dimension()) != level)
            {
                return new Result(null, Admission.CANCELLED, false);
            }
            if (now == started)
            {
                return null;
            }
            ITradeEndpoint endpoint = remote.getEndpoint();
            if (endpoint != null)
            {
                if (!anchor.equals(endpoint.getRouteStartPosition()))
                {
                    RouteConnectionResult fresh = discover(station, remote, cached, true);
                    fresh.externalAdmissionAnchor = fresh.isConnected() ? endpoint.getRouteStartPosition() : null;
                    return new Result(fresh, fresh.isConnected() ? admit(endpoint, station) : Admission.NOT_REQUIRED, false);
                }
                return new Result(route, admit(endpoint, station), validatedCache);
            }
            if (now - started >= WAIT_TICKS)
            {
                return new Result(route, missingBlock(level, remote) ? Admission.MISSING_ENDPOINT
                    : Admission.READINESS_TIMEOUT, validatedCache);
            }
            return null;
        }

        @SuppressWarnings("null")
        private void release()
        {
            level.getChunkSource().removeRegionTicket(TICKET, chunk, TICKET_RADIUS, key);
        }
    }
}
