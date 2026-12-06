package com.deathfrog.mctradepost.core.colony.buildings.modules;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nonnull;

import org.jetbrains.annotations.NotNull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.research.MCTPResearchConstants;
import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointDescriptor;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.ITradeCapable;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult.RouteFailureDiagnostic;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TradeRoute;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationRouteCheck;
import com.deathfrog.mctradepost.network.TradePathDebugPacket;
import com.ldtteam.common.network.PlayMessageType;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.core.network.messages.server.AbstractBuildingServerMessage;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Runs a player-local, non-persistent production route diagnostic for one station connection. */
public final class StationRouteDiagnosticMessage extends AbstractBuildingServerMessage<IBuilding>
{
    public static final PlayMessageType<?> TYPE = PlayMessageType.forServer(
        MCTradePostMod.MODID, "station_route_diagnostic", StationRouteDiagnosticMessage::new);

    private static final long COOLDOWN_TICKS = 100L;
    private static final String YES = "yes";
    private static final String NO = "no";
    private static final String EMPTY = "empty";
    private static final String UNAVAILABLE = "unavailable";
    private static final Map<ServerPlayer, Long> LAST_DIAGNOSTIC_TICK = new WeakHashMap<>();

    private StationData destination;
    private final boolean forceChunkLoading;

    /**
     * Creates a diagnostic request for the exact connection row selected by the player.
     *
     * @param building local station view
     * @param destination selected destination identity
     * @param forceChunkLoading whether to run a fresh search with chunk loading enabled
     */
    public StationRouteDiagnosticMessage(final IBuildingView building, final StationData destination,
        final boolean forceChunkLoading)
    {
        super(TYPE, building);
        this.destination = destination;
        this.forceChunkLoading = forceChunkLoading;
    }

    /**
     * Decodes a station-route diagnostic request.
     *
     * @param buf network buffer
     * @param type message type
     */
    protected StationRouteDiagnosticMessage(final RegistryFriendlyByteBuf buf, final PlayMessageType<?> type)
    {
        super(buf, type);
        destination = StationData.fromNBT(buf.readNbt());
        forceChunkLoading = buf.readBoolean();
    }

    /**
     * Encodes the selected destination identity.
     *
     * @param buf destination network buffer
     */
    @Override
    protected void toBytes(@NotNull final RegistryFriendlyByteBuf buf)
    {
        super.toBytes(buf);
        buf.writeNbt(destination.toNBT());
        buf.writeBoolean(forceChunkLoading);
    }

    /**
     * Resolves the canonical connection and runs a read-only production-policy route search.
     *
     * @param ctxIn payload context
     * @param player requesting player
     * @param colony local colony
     * @param building target building
     */
    @Override
    protected void onExecute(final IPayloadContext ctxIn, final ServerPlayer player, final IColony colony, final IBuilding building)
    {
        if (player == null || !(building instanceof BuildingStation station))
        {
            return;
        }

        if (!colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS))
        {
            sendLine(player, "Route diagnostic denied: missing permission to manage huts.");
            return;
        }

        long now = colony.getWorld().getGameTime();
        long lastDiagnostic = LAST_DIAGNOSTIC_TICK.getOrDefault(player, Long.MIN_VALUE);
        if (lastDiagnostic != Long.MIN_VALUE && now - lastDiagnostic < COOLDOWN_TICKS)
        {
            sendLine(player, "Route diagnostic is cooling down; try again in a few seconds.");
            return;
        }
        LAST_DIAGNOSTIC_TICK.put(player, now);

        StationData remote = station.getStationAt(destination.getDimensionalPosition());
        if (remote == null)
        {
            sendLine(player, "Route diagnostic failed: the selected destination is no longer attached to this station.");
            return;
        }

        runDiagnostic(player, station, remote, forceChunkLoading);
    }

    @SuppressWarnings("null")
    private static void runDiagnostic(@Nonnull ServerPlayer player, BuildingStation station, StationData remote,
        boolean forceChunkLoading)
    {
        RouteConnectionResult cached = station.getRouteConnectionResult(remote);
        ITradeEndpoint endpoint = remote.getEndpoint();
        TradeEndpointDescriptor descriptor = remote.isAdapterEndpoint()
            ? TradeEndpointRegistry.getDescriptor(remote.getGlobalPosition()) : null;
        BlockPos sourceAnchor = station.getRouteStartPosition();
        BlockPos destinationAnchor = remote.getRouteStartPosition();
        boolean stationmasterPresent = station.getStationmaster() != null;
        boolean connectionEnabled = station.shouldAttemptConnection(remote);

        sendLine(player, "=== Production route diagnostic: " + endpointName(remote, endpoint, descriptor) + " ===");
        sendLine(player, "Source: hut=" + station.getPosition().toShortString() + " routeAnchor=" +
            sourceAnchor.toShortString() + " colony=" + station.getColony().getID() + " dimension=" +
            station.getColony().getDimension().location() + " stationmasterPresent=" + yesNo(stationmasterPresent));
        sendLine(player, "Destination: kind=" + remote.getEndpointKind().getSerializedName() + " identity=" +
            remote.getDimensionalPosition().shortDescription() + " resolvedRouteAnchor=" + destinationAnchor.toShortString() +
            " connectionEnabled=" + yesNo(connectionEnabled));
        reportExternalEndpoint(player, station, remote, endpoint, descriptor);
        reportProductionPolicy(player, station, remote);

        sendLine(player, "Cached state before diagnostic: " + cachedDescription(cached));
        if (cached != null && cached.validationRejection != null)
        {
            sendLine(player, "Previous cached validation rejection: " + cached.validationRejection);
        }
        if (forceChunkLoading)
        {
            sendLine(player, "Diagnostic mode: fresh route search with chunk loading enabled");
        }
        StationRouteCheck.check(station, remote, cached, forceChunkLoading,
            () -> player.getServer() != null && player.getServer().getPlayerList().getPlayer(player.getUUID()) == player
                && station.getColony().getPermissions().hasPermission(player, Action.MANAGE_HUTS)
                && station.getStationAt(remote.getDimensionalPosition()) == remote
                && station.getRouteConnectionResult(remote) == cached,
            check -> {
                if (player.getServer() != null && player.getServer().getPlayerList().getPlayer(player.getUUID()) == player)
                {
                    reportResult(player, remote, check);
                }
            });
    }

    @SuppressWarnings("null")
    private static void reportResult(@Nonnull ServerPlayer player, StationData remote, StationRouteCheck.Result check)
    {
        RouteConnectionResult result = check.route();
        if (result == null)
        {
            sendLine(player, "Route check: " + check.admission());
            PacketDistributor.sendToPlayer(player, TradePathDebugPacket.clearOverlay());
            return;
        }

        TradeRoute route = result.getRoute();

        boolean physicalConnected = result.isConnected() && route != null;
        String branch = check.validatedCache() ? "Cached validation" : "Route search";

        if (physicalConnected)
        {
            sendLine(player, branch + ": physicalRoute=yes distance=" + result.getRouteDistance() + " modes=" + routeModes(route));
            reportSegments(player, route);
            PacketDistributor.sendToPlayer(player, TradePathDebugPacket.show(route));
        }
        else
        {
            String detail = result.validationRejection == null ? failureDescription(result.failureDiagnostic)
                : "rejected " + result.validationRejection;
            sendLine(player, branch + ": physicalRoute=no " + detail);
            PacketDistributor.sendToPlayer(player, TradePathDebugPacket.clearOverlay());
        }

        if (remote.isAdapterEndpoint())
        {
            String mayConnect = switch (check.admission())
            {
                case ADMITTED -> YES;
                case REFUSED -> NO;
                case ADAPTER_ERROR -> "error";
                default -> "not-called";
            };
            sendLine(player, "External admission: outcome=" + check.admission() + " mayConnect=" + mayConnect);
        }

        sendLine(player, "Production-equivalent result: connected=" + yesNo(check.connected()));
    }

    @SuppressWarnings("null")
    private static void reportExternalEndpoint(ServerPlayer player,
        BuildingStation station,
        StationData remote,
        ITradeEndpoint endpoint,
        TradeEndpointDescriptor descriptor)
    {
        if (!remote.isAdapterEndpoint())
        {
            return;
        }
        String catalogAnchor = descriptor == null ? "missing" : descriptor.routeAnchor().toShortString();
        String liveAnchor = endpoint == null ? UNAVAILABLE : endpoint.getRouteStartPosition().toShortString();
        sendLine(player, "External endpoint: catalogAnchor=" + catalogAnchor + " liveAnchor=" + liveAnchor +
            " anchorsAgree=" + yesNo(endpoint != null && descriptor != null &&
                endpoint.getRouteStartPosition().equals(descriptor.routeAnchor())));

        MinecraftServer server = station.getColony().getWorld().getServer();

        if (server == null)
        {
            return;
        }

        ServerLevel level = server.getLevel(remote.getDimension());

        if (level == null)
        {
            return;
        }

        boolean identityChunkLoaded = level != null && level.isLoaded(remote.getBuildingPosition());
        BlockEntity blockEntity = identityChunkLoaded ? level.getBlockEntity(remote.getBuildingPosition()) : null;
        sendLine(player, "External registry: descriptorPresent=" + yesNo(descriptor != null) + " identityChunkLoaded=" +
            yesNo(identityChunkLoaded) + " endpointBlock=" + yesNo(blockEntity instanceof ITradeEndpoint) +
            " implementation=" + (endpoint == null ? UNAVAILABLE : endpoint.getClass().getName()));
    }

    private static void reportProductionPolicy(ServerPlayer player, BuildingStation station, StationData remote)
    {
        double maritimeStrength = station.getColony().getResearchManager().getResearchEffects()
            .getEffectStrength(MCTPResearchConstants.MARITIME_TRADE);
        double sourceAirStrength = station.getColony().getResearchManager().getResearchEffects()
            .getEffectStrength(MCTPResearchConstants.AIR_TRADE);
        ITradeCapable destinationBuilding = remote.getStation();
        sendLine(player, "Water policy: Maritime Trade strength=" + maritimeStrength + " allowed=" +
            yesNo(maritimeStrength > 0.0D));

        if (destinationBuilding == null)
        {
            boolean sameDimension = station.getColony().getDimension().equals(remote.getDimension());
            boolean airAllowed = remote.isAdapterEndpoint() && sameDimension && sourceAirStrength > 0.0D;
            sendLine(player, "Air policy: native sponsor strength=" + sourceAirStrength + " externalEndpoint=" +
                yesNo(remote.isAdapterEndpoint()) + " sameDimension=" + yesNo(sameDimension) + " eligible=" +
                yesNo(airAllowed));
            return;
        }

        double destinationAirStrength = destinationBuilding.getColony().getResearchManager().getResearchEffects()
            .getEffectStrength(MCTPResearchConstants.AIR_TRADE);
        boolean sameColony = station.getColony().getID() == destinationBuilding.getColony().getID();
        boolean sameDimension = station.getColony().getDimension().equals(destinationBuilding.getColony().getDimension());
        boolean airAllowed = sameDimension && sourceAirStrength > 0.0D &&
            (sameColony || destinationAirStrength > 0.0D);
        sendLine(player, "Air policy: source strength=" + sourceAirStrength + " destination strength=" +
            destinationAirStrength + " sameDimension=" + yesNo(sameDimension) + " eligible=" + yesNo(airAllowed));
    }

    private static String endpointName(StationData remote, ITradeEndpoint endpoint, TradeEndpointDescriptor descriptor)
    {
        if (endpoint != null)
        {
            return endpoint.getTradeEndpointDisplayName().getString();
        }
        if (descriptor != null && !descriptor.displayName().isBlank())
        {
            return descriptor.displayName();
        }
        return remote.getDimensionalPosition().shortDescription();
    }

    private static String routeModes(@Nonnull TradeRoute route)
    {
        List<TradeRoute.SegmentType> modes = route.transportModes();
        StringBuilder description = new StringBuilder();
        for (TradeRoute.SegmentType mode : modes)
        {
            if (!description.isEmpty())
            {
                description.append(" -> ");
            }
            description.append(mode.name());
        }
        return description.toString();
    }

    private static void reportSegments(ServerPlayer player, @Nonnull TradeRoute route)
    {
        List<TradeRoute.Segment> segments = route.segments();
        for (int index = 0; index < segments.size(); index++)
        {
            TradeRoute.Segment segment = segments.get(index);
            String prefix = "  Segment " + (index + 1) + ": " + segment.type().name() + " ";
            if (segment.type() == TradeRoute.SegmentType.TRANSFER)
            {
                sendLine(player, prefix + segment.transferFrom().shortDescription() + " -> " +
                    segment.transferTo().shortDescription());
                continue;
            }

            String start = segment.path().isEmpty() ? EMPTY : segment.path().getFirst().toShortString();
            String end = segment.path().isEmpty() ? EMPTY : segment.path().getLast().toShortString();
            sendLine(player, prefix + "dimension=" + segment.dimension().location() + " nodes=" + segment.path().size() +
                " start=" + start + " end=" + end);
        }
    }

    private static String failureDescription(RouteFailureDiagnostic failure)
    {
        if (failure == null)
        {
            return "failure=no frontier recorded";
        }
        return "failure=" + failure.reason().name() + " attemptedMode=" + failure.attemptedMode().name() +
            " frontier=" + failure.position().shortDescription();
    }

    private static String cachedDescription(RouteConnectionResult cached)
    {
        if (cached == null)
        {
            return "none";
        }
        return "connected=" + yesNo(cached.isConnected()) + " distance=" + cached.getRouteDistance() + " " +
            failureDescription(cached.failureDiagnostic);
    }

    private static String yesNo(boolean value)
    {
        return value ? YES : NO;
    }

    @SuppressWarnings("null")
    private static void sendLine(ServerPlayer player, @Nonnull String text)
    {
        player.sendSystemMessage(Component.literal(text));
    }
}
