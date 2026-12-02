package com.deathfrog.mctradepost.core.colony.buildings.modules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.MCTradePostMod;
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
    private static final int LOG_INTERVAL_TICKS = 1200;
    private static final int TICKET_SAFETY_TIMEOUT = 12020;
    private static final Map<UUID, SettlementJob> JOBS = new HashMap<UUID, SettlementJob>();
    private static final Map<TicketKey, TicketReference> TICKETS = new HashMap<TicketKey, TicketReference>();

    @SuppressWarnings("null")
    private static final @Nonnull TicketType<ChunkPos> ENDPOINT_TICKET = TicketType.create(
        "mctradepost_endpoint_settlement", Comparator.comparingLong(ChunkPos::toLong), TICKET_SAFETY_TIMEOUT);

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
        if (!JOBS.containsKey(shipmentId))
        {
            SettlementJob job = new SettlementJob(station, shipment, endpointData);
            JOBS.put(shipmentId, job);
            job.beginTicketAttempt(station.getColony().getWorld().getServer());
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
    private static void acquireTicket(MinecraftServer server, SettlementJob job)
    {
        TicketKey key = job.ticketKey();
        TicketReference reference = TICKETS.get(key);
        if (reference != null)
        {
            reference.references++;
            job.ticketHeld = true;
            return;
        }

        ServerLevel level = server.getLevel(key.dimension());
        if (level == null)
        {
            return;
        }
        
        level.getChunkSource().addRegionTicket(ENDPOINT_TICKET, key.chunk(), TICKET_RADIUS, key.chunk());
        TICKETS.put(key, new TicketReference(level));
        job.ticketHeld = true;
    }

    @SuppressWarnings("null")
    private static void releaseTicket(SettlementJob job)
    {
        if (!job.ticketHeld)
        {
            return;
        }
        TicketKey key = job.ticketKey();
        TicketReference reference = TICKETS.get(key);
        job.ticketHeld = false;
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
        private int references = 1;

        private TicketReference(ServerLevel level)
        {
            this.level = level;
        }
    }

    private static final class SettlementJob
    {
        private final BuildingStation station;
        private final ExportData shipment;
        private final StationData endpointData;
        private int attemptTicks;
        private int cooldownTicks;
        private int logTicks;
        private boolean ticketHeld;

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

        private void beginTicketAttempt(MinecraftServer server)
        {
            attemptTicks = TICKET_ATTEMPT_TICKS;
            cooldownTicks = 0;
            if (endpointData.getEndpoint() == null)
            {
                acquireTicket(server, this);
            }
        }

        private boolean tick(MinecraftServer server)
        {
            if (!shipment.isSettlementPending())
            {
                return true;
            }
            if (endpointData.getEndpoint() != null)
            {
                station.completeExport(shipment);
                return !shipment.isSettlementPending();
            }
            if (logTicks <= 0)
            {
                MCTradePostMod.LOGGER.info("Shipment {} is waiting for endpoint {} to load before settlement.",
                    shipment.getShipmentId(), endpointData.getGlobalPosition());
                logTicks = LOG_INTERVAL_TICKS;
            }
            else
            {
                logTicks--;
            }
            if (ticketHeld)
            {
                attemptTicks--;
                if (attemptTicks <= 0)
                {
                    releaseTicket();
                    cooldownTicks = RETRY_COOLDOWN_TICKS;
                }
            }
            else if (cooldownTicks > 0)
            {
                cooldownTicks--;
            }
            else
            {
                beginTicketAttempt(server);
            }
            return false;
        }

        private void releaseTicket()
        {
            EndpointSettlementManager.releaseTicket(this);
        }
    }
}
