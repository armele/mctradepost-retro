package com.deathfrog.mctradepost.core.colony.buildings.modules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.MCTPConfig;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Coordinates bounded asynchronous chunk ticketing and settlement retries for physically arrived shipments. */
@EventBusSubscriber(modid = MCTradePostMod.MODID)
public final class EndpointSettlementManager
{
    private static final int TICKET_RADIUS = 0;
    private static final int TICKET_ATTEMPT_TICKS = 200;
    private static final int RETRY_COOLDOWN_TICKS = 1200;
    private static final int SETTLEMENT_RETRY_TICKS = 40;
    private static final int MAX_TICKETED_CHUNKS = 8;
    private static final Map<UUID, SettlementJob> JOBS = new HashMap<UUID, SettlementJob>();
    private static final Map<TicketKey, TicketReference> TICKETS = new HashMap<TicketKey, TicketReference>();

    @SuppressWarnings("null")
    private static final @Nonnull TicketType<ChunkPos> ENDPOINT_TICKET = TicketType.create(
        "mctradepost_endpoint_settlement", Comparator.comparingLong(ChunkPos::toLong), TICKET_ATTEMPT_TICKS + 20);

    private EndpointSettlementManager()
    {
    }

    /**
     * Registers an arrived shipment for asynchronous endpoint resolution and settlement.
     *
     * @param station station that owns the persisted shipment
     * @param shipment arrived shipment
     * @param endpointData external endpoint required to finish settlement
     */
    public static void waitFor(@Nonnull BuildingStation station, @Nonnull ExportData shipment,
        @Nonnull StationData endpointData)
    {
        UUID shipmentId = shipment.getShipmentId();
        if (!shipment.isSettlementBlocked() && !JOBS.containsKey(shipmentId))
        {
            SettlementJob job = new SettlementJob(station, shipment, endpointData);
            JOBS.put(shipmentId, job);
        }
    }

    /**
     * Stops runtime work for a shipment removed through another lifecycle path.
     *
     * @param shipment shipment being removed
     */
    public static void cancel(ExportData shipment)
    {
        if (shipment == null)
        {
            return;
        }
        SettlementJob job = JOBS.remove(shipment.getShipmentId());
        if (job != null)
        {
            job.releaseTicket();
        }
    }

    /**
     * Summarizes active automatic settlement work for the registry command.
     *
     * @return pending job and held chunk counts for the current server
     */
    public static @Nonnull String describeActiveWork()
    {
        return "Automatic settlement: " + JOBS.size() + " pending job(s), "
            + TICKETS.size() + " ticketed chunk(s).";
    }

    /**
     * Advances settlement recovery after a completed server tick.
     *
     * @param event completed server tick
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event)
    {
        for (SettlementJob job : new ArrayList<SettlementJob>(JOBS.values()))
        {
            if (job.tick(event.getServer()))
            {
                job.releaseTicket();
                JOBS.remove(job.shipment.getShipmentId(), job);
            }
        }
    }

    /**
     * Releases every transient ticket before the server finishes stopping.
     *
     * @param event server stopping event
     */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event)
    {
        for (SettlementJob job : JOBS.values())
        {
            job.releaseTicket();
        }
        JOBS.clear();
        TICKETS.clear();
    }

    @SuppressWarnings("null")
    private static TicketReference acquireTicket(MinecraftServer server, SettlementJob job)
    {
        TicketKey key = job.ticketKey();
        TicketReference reference = TICKETS.get(key);
        if (reference != null)
        {
            if (server.getTickCount() - reference.expiresAt >= 0)
            {
                return null;
            }
            reference.references++;
            return reference;
        }

        ServerLevel level = server.getLevel(key.dimension());
        if (level == null || TICKETS.size() >= MAX_TICKETED_CHUNKS
            || TradeEndpointRegistry.getDescriptor(job.endpointData.getGlobalPosition()) == null
            || level.isLoaded(job.endpointData.getBuildingPosition()))
        {
            return null;
        }
        
        level.getChunkSource().addRegionTicket(ENDPOINT_TICKET, key.chunk(), TICKET_RADIUS, key.chunk());
        reference = new TicketReference(level, server.getTickCount() + TICKET_ATTEMPT_TICKS);
        TICKETS.put(key, reference);
        return reference;
    }

    @SuppressWarnings("null")
    private static void releaseTicket(SettlementJob job)
    {
        if (job.ticket == null)
        {
            return;
        }
        TicketKey key = job.ticketKey();
        TicketReference reference = TICKETS.get(key);
        job.ticket = null;
        if (reference == null)
        {
            return;
        }
        reference.references--;
        if (reference.references <= 0)
        {
            reference.level.getChunkSource().removeRegionTicket(ENDPOINT_TICKET, key.chunk(), TICKET_RADIUS, key.chunk());
            TICKETS.remove(key);
        }
    }

    private record TicketKey(ResourceKey<Level> dimension, ChunkPos chunk) { }

    private static final class TicketReference
    {
        private final ServerLevel level;
        private final int expiresAt;
        private int references = 1;

        private TicketReference(ServerLevel level, int expiresAt)
        {
            this.level = level;
            this.expiresAt = expiresAt;
        }
    }

    private static final class SettlementJob
    {
        private final BuildingStation station;
        private final ExportData shipment;
        private final StationData endpointData;
        private int cooldownTicks;
        private int settlementRetryTicks;
        private boolean endpointSeen;
        private TicketReference ticket;

        private SettlementJob(BuildingStation station, ExportData shipment, StationData endpointData)
        {
            this.station = station;
            this.shipment = shipment;
            this.endpointData = endpointData;
        }

        @SuppressWarnings("null")
        private TicketKey ticketKey()
        {
            return new TicketKey(endpointData.getDimension(), new ChunkPos(endpointData.getBuildingPosition()));
        }

        private boolean tick(MinecraftServer server)
        {
            if (!shipment.isSettlementPending() || shipment.isSettlementBlocked() || shipment.isCancellationPending())
            {
                return true;
            }
            boolean loadingEnabled = MCTPConfig.loadExternalEndpointsForSettlement.get();
            if (ticket != null && (!loadingEnabled || server.getTickCount() - ticket.expiresAt >= 0))
            {
                MCTradePostMod.LOGGER.debug("Settlement ticket ended for shipment {} at {} (endpoint registered during attempt: {}).",
                    shipment.getShipmentId(), endpointData.getGlobalPosition(), endpointSeen);
                releaseTicket();
                cooldownTicks = RETRY_COOLDOWN_TICKS;
            }
            if (cooldownTicks > 0)
            {
                cooldownTicks--;
            }
            if (settlementRetryTicks > 0)
            {
                settlementRetryTicks--;
            }
            if (endpointData.getEndpoint() != null)
            {
                endpointSeen = true;
                if (settlementRetryTicks == 0)
                {
                    settlementRetryTicks = SETTLEMENT_RETRY_TICKS;
                    station.completeExport(shipment);
                }
                return !shipment.isSettlementPending() || shipment.isSettlementBlocked();
            }
            if (loadingEnabled && ticket == null && cooldownTicks == 0)
            {
                endpointSeen = false;
                ticket = acquireTicket(server, this);
                if (ticket == null)
                {
                    cooldownTicks = SETTLEMENT_RETRY_TICKS;
                }
            }
            return false;
        }

        private void releaseTicket()
        {
            EndpointSettlementManager.releaseTicket(this);
        }
    }
}
