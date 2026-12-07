package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.ModTags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_TRACKPATH;

public final class RailPathfinder
{
    private static final int MAX_DEPTH = ModalPathConnection.MAX_VISITED;
    private static final int BFS_PROGRESS_LOG_INTERVAL = 1000;
    private static final long SLOW_BFS_LOG_NANOS = 50_000_000L;
    private static final AtomicLong RAIL_SEARCH_SEQUENCE = new AtomicLong();

    private RailPathfinder()
    {}

    /**
     * Checks if two points are connected by a path of track blocks in the given level. The path is traversed in a breadth-first
     * manner, first exploring all blocks at the same Y-height as the start point, then exploring all blocks one block higher or lower
     * than that, and so on. This is done to minimize the number of blocks that need to be checked for being part of a track. If the
     * points are connected, a RouteConnectionResult is returned with the connected flag set to true and the closest point set to the
     * end point. If the points are not connected, a RouteConnectionResult is returned with the connected flag set to false and the
     * closest point set to the closest point on the path that was reached during the traversal.
     *
     * @param level the level in which to traverse the track path
     * @param start the start point of the track path
     * @param end   the end point of the track path
     * @param loadChunks whether unloaded chunks may be loaded during discovery
     * @return a RouteConnectionResult describing the result of the traversal
     */
    public static RouteConnectionResult findPath(ServerLevel level, BlockPos start, BlockPos end, boolean loadChunks)
    {
        try (RouteChunkLoadContext chunkContext = new RouteChunkLoadContext(loadChunks))
        {
            return findPath(level, start, end, chunkContext);
        }
    }

    /**
     * Checks whether two points are connected by rail while sharing route-scoped chunk tickets.
     *
     * @param level level containing the route
     * @param start route start
     * @param end route destination
     * @param chunkContext route-scoped chunk-loading context
     * @return connection result for the rail path
     */
    @SuppressWarnings("null")
    public static RouteConnectionResult findPath(ServerLevel level,
        BlockPos start,
        BlockPos end,
        RouteChunkLoadContext chunkContext)
    {
        ServerLevel localLevel = level;

        if (localLevel == null || start == null || end == null)
        {
            return new RouteConnectionResult(false, null, null, localLevel == null ? 0L : localLevel.getGameTime());
        }

        RailSearchDiagnostics diagnostics = new RailSearchDiagnostics(localLevel, start, end, chunkContext.mayLoadChunks());
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> toVisit = new ArrayDeque<>();
        Map<BlockPos, BlockPos> parent = new HashMap<>();  // <child , parent>

        toVisit.add(start.immutable());

        BlockPos closestSoFar = start;
        double closestDist = distance(start, end);

        diagnostics.logStart();
        while (!toVisit.isEmpty() && visited.size() < MAX_DEPTH)
        {
            BlockPos current = toVisit.poll();

            // reached or touched the goal?
            if (current.equals(end) || isAdjacent(current, end))
            {
                List<BlockPos> path = rebuildPath(parent, current, start, end);
                diagnostics.logFinished("connected", visited.size(), toVisit.size(), 0, closestSoFar);
                return new RouteConnectionResult(true,
                    end,
                    TradeRoute.singleDimension(localLevel.dimension(), path),
                    localLevel.getGameTime());
            }

            if (!visited.add(current))
            {
                continue;
            }
            diagnostics.logProgressIfNeeded(visited.size(), toVisit.size(), current, closestSoFar, 0);

            double dist = distance(current, end);
            if (dist < closestDist)
            {
                closestDist = dist;
                closestSoFar = current.immutable();
            }

            /* cardinal moves – same Y */
            for (Direction dir : Direction.Plane.HORIZONTAL)
            {
                if (dir == null)
                {
                    continue;
                }
                tryMove(localLevel, current, dir, 0, toVisit, visited, parent, chunkContext, diagnostics);
            }

            /* upward / downward slopes */
            for (Direction dir : Direction.Plane.HORIZONTAL)
            {
                if (dir == null)
                {
                    continue;
                }
                tryMove(localLevel, current, dir, +1, toVisit, visited, parent, chunkContext, diagnostics);
                tryMove(localLevel, current, dir, -1, toVisit, visited, parent, chunkContext, diagnostics);
            }
        }

        // not connected
        boolean searchLimitReached = visited.size() >= MAX_DEPTH;
        diagnostics.logFinished(searchLimitReached ? "max-depth" : "disconnected", visited.size(), toVisit.size(), 0, closestSoFar);
        RouteConnectionResult.RouteFailureDiagnostic failure = new RouteConnectionResult.RouteFailureDiagnostic(
            new DimPos(localLevel.dimension(), closestSoFar),
            TradeRoute.SegmentType.RAIL,
            searchLimitReached ? RouteConnectionResult.FailureKind.SEARCH_LIMIT_REACHED : RouteConnectionResult.FailureKind.PATH_ENDED);
        return new RouteConnectionResult(false, closestSoFar, null, localLevel.getGameTime(), failure);
    }

    /**
     * Carries identifying information and counters for one rail BFS diagnostic log stream.
     */
    private static class RailSearchDiagnostics
    {
        private final long searchId = RAIL_SEARCH_SEQUENCE.incrementAndGet();
        private final ServerLevel level;
        private final BlockPos start;
        private final BlockPos end;
        private final boolean loadChunks;
        private final long startNanos = System.nanoTime();
        private int chunkLoadAttempts = 0;

        /**
         * Creates diagnostics for one rail path search.
         *
         * @param level level being searched
         * @param start rail search start position
         * @param end rail search end position
         * @param loadChunks whether this search may synchronously load chunks
         */
        private RailSearchDiagnostics(ServerLevel level, BlockPos start, BlockPos end, boolean loadChunks)
        {
            this.level = level;
            this.start = start;
            this.end = end;
            this.loadChunks = loadChunks;
        }

        /**
         * Logs the start of the rail search.
         */
        private void logStart()
        {
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Rail BFS #{} START dim={} start={} end={} loadChunks={}",
                searchId,
                level.dimension().location(),
                start,
                end,
                loadChunks));
        }

        /**
         * Logs periodic search progress so a long-running expansion can be located.
         *
         * @param visited number of visited rail positions
         * @param queued number of queued rail positions
         * @param current current position being expanded
         * @param closest current closest reached position to the destination
         * @param ticketCount number of chunk tickets added by the search
         */
        private void logProgressIfNeeded(int visited, int queued, BlockPos current, BlockPos closest, int ticketCount)
        {
            if (visited % BFS_PROGRESS_LOG_INTERVAL != 0)
            {
                return;
            }

            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Rail BFS #{} PROGRESS dim={} visited={} queued={} current={} closest={} chunkLoads={} tickets={} elapsedMs={}",
                searchId,
                level.dimension().location(),
                visited,
                queued,
                current,
                closest,
                chunkLoadAttempts,
                ticketCount,
                elapsedMillis()));
        }

        /**
         * Logs immediately before a synchronous chunk load is requested.
         *
         * @param pos block position whose chunk is about to be loaded
         */
        private void logBeforeChunkLoad(@Nonnull BlockPos pos)
        {
            chunkLoadAttempts++;
            ChunkPos chunk = new ChunkPos(pos);
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Rail BFS #{} CHUNK_LOAD_BEGIN dim={} chunk={} pos={} attempt={} elapsedMs={}",
                searchId,
                level.dimension().location(),
                chunk,
                pos,
                chunkLoadAttempts,
                elapsedMillis()));
        }

        /**
         * Logs after a synchronous chunk load request returns.
         *
         * @param pos block position whose chunk was requested
         * @param loaded whether the block position is loaded after the request
         * @param ticketCount number of chunk tickets added by the search
         */
        private void logAfterChunkLoad(@Nonnull BlockPos pos, boolean loaded, int ticketCount)
        {
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Rail BFS #{} CHUNK_LOAD_END dim={} chunk={} pos={} loaded={} tickets={} elapsedMs={}",
                searchId,
                level.dimension().location(),
                new ChunkPos(pos),
                pos,
                loaded,
                ticketCount,
                elapsedMillis()));
        }

        /**
         * Logs the end state of the rail search.
         *
         * @param outcome connected, disconnected, or max-depth
         * @param visited number of visited rail positions
         * @param queued number of queued rail positions
         * @param ticketCount number of chunk tickets added by the search
         * @param closest current closest reached position to the destination
         */
        private void logFinished(String outcome, int visited, int queued, int ticketCount, BlockPos closest)
        {
            long elapsedNanos = System.nanoTime() - startNanos;
            if (loadChunks || elapsedNanos >= SLOW_BFS_LOG_NANOS || "max-depth".equals(outcome))
            {
                TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Rail BFS #{} END outcome={} dim={} start={} end={} visited={} queued={} closest={} chunkLoads={} tickets={} elapsedMs={}",
                    searchId,
                    outcome,
                    level.dimension().location(),
                    start,
                    end,
                    visited,
                    queued,
                    closest,
                    chunkLoadAttempts,
                    ticketCount,
                    elapsedNanos / 1_000_000L));
            }
        }

        /**
         * Gets elapsed milliseconds for this search.
         *
         * @return elapsed wall-clock milliseconds
         */
        private long elapsedMillis()
        {
            return (System.nanoTime() - startNanos) / 1_000_000L;
        }
    }

    /**
     * Tries to move in the given direction from the given BlockPos to find the next block on the track path. If the next block is a
     * track block and has not been visited before, it is added to the queue to be visited and the parent map is updated to remember
     * where we came from.
     *
     * @param level   the level in which to traverse the track path
     * @param from    the BlockPos from which to move
     * @param dir     the direction in which to move
     * @param dy      the vertical offset to apply to the BlockPos
     * @param q       the queue of BlockPos to visit
     * @param visited the set of BlockPos that have already been visited
     * @param parent  the map of BlockPos to BlockPos that tracks the parent of each BlockPos in the path
     * @param loadChunks whether unloaded chunks may be synchronously loaded
     * @param addedRailTickets chunks that received tickets during this search
     * @param diagnostics logging state for this search
     */
    private static void tryMove(ServerLevel level,
        BlockPos from,
        @Nonnull Direction dir,
        int dy,
        Queue<BlockPos> q,
        Set<BlockPos> visited,
        Map<BlockPos, BlockPos> parent,
        RouteChunkLoadContext chunkContext,
        RailSearchDiagnostics diagnostics)
    {
        BlockPos nxt = from.relative(dir).offset(0, dy, 0);

        if (nxt == null)
        {
            return;
        }

        if (!level.isLoaded(nxt))
        {
            if (chunkContext.mayLoadChunks())
            {
                diagnostics.logBeforeChunkLoad(nxt);
                chunkContext.ensureLoaded(level, nxt);
                diagnostics.logAfterChunkLoad(nxt, level.isLoaded(nxt), 0);
            }
        }

        if (!visited.contains(nxt) && isTrackBlock(level, nxt))
        {
            q.add(nxt.immutable());
            parent.put(nxt.immutable(), from);   // remember where we came from
        }
    }

    /**
     * Rebuilds the path from the given current BlockPos to the start BlockPos, inclusive of both, using the parent map to traverse
     * backwards from current to start. If the current BlockPos is adjacent to the end BlockPos, the end BlockPos is appended to the
     * returned list so that the caller can see the full span of the path from start to end.
     *
     * @param parent  a map of BlockPos to BlockPos, where each key has the value of its parent BlockPos on the path from current to
     *                start
     * @param current the BlockPos at which to start the path reconstruction
     * @param start   the BlockPos at which the path reconstruction should terminate
     * @param end     the BlockPos adjacent to which the path reconstruction may terminate
     * @return a List of BlockPos representing the path from start to current, inclusive of both, and possibly including the end
     *         BlockPos if it was adjacent to the current BlockPos
     */
    private static List<BlockPos> rebuildPath(Map<BlockPos, BlockPos> parent, BlockPos current, BlockPos start, BlockPos end)
    {
        List<BlockPos> rev = new ArrayList<>();
        BlockPos iter = current;
        while (iter != null && !iter.equals(start))
        {
            rev.add(iter);
            iter = parent.get(iter);
        }
        rev.add(start);                // include the origin
        Collections.reverse(rev);      // now in start → goal order

        if (!rev.get(rev.size() - 1).equals(end))
        {
            // we stopped adjacent to a non-track “end”; append it so caller sees full span
            rev.add(end);
        }
        return Collections.unmodifiableList(rev);
    }

    /**
     * Determines if the block at the specified position is a track block. This method checks if the block is an instance of
     * BaseRailBlock, which represents a standard rail block in Minecraft.
     * 
     * @param level the ServerLevel to check the block in
     * @param pos   the BlockPos of the block to check
     * @return true if the block is a track block, false otherwise
     */
    private static boolean isTrackBlock(@Nonnull ServerLevel level, @Nonnull BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();

        if (block instanceof BaseRailBlock || state.is(NullnessBridge.assumeNonnull(ModTags.BLOCKS.TRACK_TAG)))
        {
            return true;
        }

        return false;
    }

    /**
     * Calculates the Euclidean distance between two BlockPos objects. This is used to determine the closest point on the track path to
     * the end point.
     * 
     * @param a the first BlockPos
     * @param b the second BlockPos
     * @return the Euclidean distance between the two BlockPos objects
     */
    private static double distance(BlockPos a, BlockPos b)
    {
        int dx = a.getX() - b.getX();
        int dy = a.getY() - b.getY();
        int dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Determines if two BlockPos objects are adjacent to each other. This is used during the track path traversal to determine if a
     * block is directly adjacent to another block. Two BlockPos objects are considered adjacent if the absolute difference in each
     * dimension (x, y, z) is less than or equal to 1.
     * 
     * @param a the first BlockPos
     * @param b the second BlockPos
     * @return true if the two BlockPos objects are adjacent, false otherwise
     */
    private static boolean isAdjacent(BlockPos a, BlockPos b)
    {
        return Math.abs(a.getX() - b.getX()) <= 1 && Math.abs(a.getY() - b.getY()) <= 1 && Math.abs(a.getZ() - b.getZ()) <= 1;
    }
}
