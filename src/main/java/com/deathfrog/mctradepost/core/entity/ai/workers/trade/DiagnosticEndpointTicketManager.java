package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.api.util.ChunkUtil;
import com.deathfrog.mctradepost.api.util.NullnessBridge;

import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Manages bounded diagnostic chunk tickets for durable external endpoint identities. */
public final class DiagnosticEndpointTicketManager
{
    /** One Minecraft day measured in monotonically advancing server ticks. */
    public static final long TICKET_DURATION_TICKS = 24000L;
    private static final int TICKET_RADIUS = 1;
    @SuppressWarnings("null")
    private static final @Nonnull TicketType<ChunkPos> TICKET_TYPE = TicketType.create(
        "mctradepost_endpoint_diagnostic", Comparator.comparingLong(ChunkPos::toLong));
    private static final Map<GlobalPos, Long> EXPIRATIONS = new HashMap<>();

    private DiagnosticEndpointTicketManager()
    {
    }

    /**
     * Adds or refreshes a one-day diagnostic ticket for a durable endpoint.
     *
     * @param server active server
     * @param identity durable endpoint identity
     * @return ticket result including load state and expiration, or {@code null} when the identity is unknown or unavailable
     */
    @SuppressWarnings("null")
    public static DiagnosticTicketResult load(MinecraftServer server, GlobalPos identity)
    {
        if (TradeEndpointRegistry.getDescriptor(identity) == null)
        {
            return null;
        }
        ServerLevel level = server.getLevel(identity.dimension());
        if (level == null)
        {
            return null;
        }
        boolean previouslyLoaded = level.isLoaded(identity.pos());
        if (!EXPIRATIONS.containsKey(identity))
        {
            ChunkUtil.ensureChunkTicketed(level, identity.pos(), TICKET_RADIUS, TICKET_TYPE);
        }
        else if (!previouslyLoaded)
        {
            ChunkPos chunkPos = new ChunkPos(identity.pos());
            level.getChunk(chunkPos.x, chunkPos.z);
        }
        long expiresAt = server.overworld().getGameTime() + TICKET_DURATION_TICKS;
        EXPIRATIONS.put(identity, Long.valueOf(expiresAt));
        return new DiagnosticTicketResult(previouslyLoaded, level.isLoaded(identity.pos()), expiresAt);
    }

    /**
     * Releases an active diagnostic ticket immediately.
     *
     * @param server active server
     * @param identity endpoint identity
     * @return {@code true} when a diagnostic ticket was active
     */
    public static boolean unload(MinecraftServer server, GlobalPos identity)
    {
        if (EXPIRATIONS.remove(identity) == null)
        {
            return false;
        }
        release(server, identity);
        return true;
    }

    /**
     * Releases diagnostic tickets whose one-day lifetime has elapsed.
     *
     * @param server active server
     */
    public static void tick(MinecraftServer server)
    {
        long now = server.overworld().getGameTime();
        Iterator<Map.Entry<GlobalPos, Long>> iterator = EXPIRATIONS.entrySet().iterator();
        while (iterator.hasNext())
        {
            Map.Entry<GlobalPos, Long> entry = iterator.next();
            if (isExpired(now, entry.getValue().longValue()))
            {
                release(server, entry.getKey());
                iterator.remove();
            }
        }
    }

    /**
     * Releases every diagnostic ticket during server shutdown.
     *
     * @param server stopping server
     */
    public static void clear(MinecraftServer server)
    {
        for (GlobalPos identity : EXPIRATIONS.keySet())
        {
            release(server, identity);
        }
        EXPIRATIONS.clear();
    }

    static boolean isExpired(long currentTick, long expirationTick)
    {
        return currentTick >= expirationTick;
    }

    @SuppressWarnings("null")
    private static void release(MinecraftServer server, GlobalPos identity)
    {
        ServerLevel level = server.getLevel(identity.dimension());
        if (level != null)
        {
            ChunkUtil.releaseChunkTicket(level, identity.pos(), TICKET_RADIUS,
                NullnessBridge.assumeNonnull(TICKET_TYPE));
        }
    }

    /**
     * Result of adding or refreshing a diagnostic endpoint ticket.
     *
     * @param previouslyLoaded whether the endpoint position was already loaded
     * @param loaded whether the endpoint position is loaded after the operation
     * @param expiresAt server game time at which the ticket will be released
     */
    public record DiagnosticTicketResult(boolean previouslyLoaded, boolean loaded, long expiresAt)
    {
    }
}
