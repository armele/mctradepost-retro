package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.util.ChunkUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Owns temporary chunk tickets shared by every edge search in one route-discovery attempt. */
public final class RouteChunkLoadContext implements AutoCloseable
{
    public static final int TICKET_RADIUS = 2;

    private final boolean loadChunks;
    private final Map<ServerLevel, Set<ChunkPos>> tickets = new HashMap<>();

    /**
     * Creates a route-scoped chunk-loading context.
     *
     * @param loadChunks whether discovery may synchronously load chunks
     */
    public RouteChunkLoadContext(boolean loadChunks)
    {
        this.loadChunks = loadChunks;
    }

    /** @return whether discovery may synchronously load chunks */
    public boolean mayLoadChunks()
    {
        return loadChunks;
    }

    /**
     * Ensures that a candidate position is available to a terrestrial search.
     *
     * @param level level containing the position
     * @param position candidate position
     * @return whether the position's chunk is loaded
     */
    public boolean ensureLoaded(@Nonnull ServerLevel level, @Nonnull BlockPos position)
    {
        if (level.isLoaded(position))
        {
            return true;
        }
        if (!loadChunks)
        {
            return false;
        }
        Set<ChunkPos> levelTickets = tickets.computeIfAbsent(level, ignored -> new HashSet<>());
        return ChunkUtil.ensureChunkLoadedByTicket(level,
            position,
            TICKET_RADIUS,
            ChunkUtil.ROUTE_SEARCH_TICKET,
            levelTickets);
    }

    /** Releases every temporary ticket acquired by this route search. */
    @SuppressWarnings("null")
    @Override
    public void close()
    {
        for (Map.Entry<ServerLevel, Set<ChunkPos>> entry : tickets.entrySet())
        {
            ChunkUtil.releaseChunkTickets(entry.getKey(),
                entry.getValue(),
                TICKET_RADIUS,
                ChunkUtil.ROUTE_SEARCH_TICKET);
        }
        tickets.clear();
    }
}
