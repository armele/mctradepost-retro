package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.items.datacomponent.DimensionalLinkageRecord;
import com.deathfrog.mctradepost.api.research.MCTPResearchConstants;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationConnectionModule;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MCTPBuildingModules;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.blocks.BlockMooringBay;
import com.deathfrog.mctradepost.item.DimensionalLinkageItem;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_TRACKPATH;

/**
 * Finds and validates multimodal station routes that may span multiple dimensions through installed dimensional linkages.
 * <p>
 * Same-dimension legs are delegated to {@link MultimodalRouteConnection}. This class selects usable linkage endpoints, composes local
 * legs with dimensional transfer segments, bounds repeated linkage-pair attempts, and validates cached segmented routes.
 */
public final class TradeRouteConnection
{
    private static final int MAX_LINKAGE_PAIR_ATTEMPTS = 64;
    private static final long ROUTE_SEARCH_LOG_NANOS = 50_000_000L;
    private static final AtomicLong ROUTE_SEARCH_SEQUENCE = new AtomicLong();

    private TradeRouteConnection()
    {}

    /**
     * Validates an existing cached route without doing a full BFS search.
     * <p>
     * Loaded traversal and handoff positions must still support their segment type. Unloaded traversal and transfer positions are
     * treated optimistically so validation does not force chunk loading.
     *
     * @param server active Minecraft server
     * @param result cached connection result to validate and update with any segment rejection
     * @return true when the cached route can still be considered connected
     */
    @SuppressWarnings("null")
    public static boolean validateExistingRoute(MinecraftServer server, RouteConnectionResult result)
    {
        if (server == null || result == null)
        {
            return false;
        }

        result.lastChecked = server.overworld().getGameTime();
        result.validationRejection = null;
        TradeRoute route = result.route;
        if (route == null)
        {
            return false;
        }

        for (TradeRoute.Segment segment : route.segments())
        {
            ServerLevel level = server.getLevel(segment.dimension());
            if (level == null)
            {
                return rejectSegment(result, segment, segment.type() == TradeRoute.SegmentType.TRANSFER
                    ? segment.transferFrom() : segmentPosition(segment));
            }

            if (segment.type() == TradeRoute.SegmentType.TRANSFER)
            {
                if (!validateTransferEndpoint(server, segment.transferFrom()))
                {
                    return rejectSegment(result, segment, segment.transferFrom());
                }
                if (!validateTransferEndpoint(server, segment.transferTo()))
                {
                    return rejectSegment(result, segment, segment.transferTo());
                }
                continue;
            }

            if (segment.type() == TradeRoute.SegmentType.DOCK || segment.type() == TradeRoute.SegmentType.INTERCHANGE)
            {
                if (segment.path().isEmpty())
                {
                    return rejectSegment(result, segment, null);
                }
                BlockPos handoff = segment.path().getFirst();
                if (level.isLoaded(handoff) && !level.getBlockState(handoff).is(segment.type() == TradeRoute.SegmentType.DOCK
                    ? MCTradePostMod.TRADE_DOCK.get() : MCTradePostMod.TRADE_INTERCHANGE.get()))
                {
                    return rejectSegment(result, segment, segmentPosition(segment));
                }
                continue;
            }

            if (segment.type() == TradeRoute.SegmentType.MOORING)
            {
                if (segment.path().isEmpty())
                {
                    return rejectSegment(result, segment, null);
                }
                BlockPos bay = segment.path().getFirst();
                if (!level.isLoaded(bay))
                {
                    continue;
                }
                if (!level.getBlockState(bay).is(MCTradePostMod.MOORING_BAY.get()) || !BlockMooringBay.isOpenToSky(level, bay))
                {
                    return rejectSegment(result, segment, segmentPosition(segment));
                }
                continue;
            }

            if (segment.type() == TradeRoute.SegmentType.AIR_TRANSIT || segment.type() == TradeRoute.SegmentType.AIR)
            {
                if (segment.path().isEmpty())
                {
                    return rejectSegment(result, segment, null);
                }
                continue;
            }

            if (segment.type() != TradeRoute.SegmentType.RAIL)
            {
                if (!ModalPathConnection.validate(level, segment, position -> rejectSegment(result, segment,
                    position == null ? null : new DimPos(segment.dimension(), position))))
                {
                    return false;
                }
                continue;
            }

            if (!validateRailSegment(level, segment.path(), position -> rejectSegment(result, segment,
                position == null ? null : new DimPos(segment.dimension(), position))))
            {
                return false;
            }
        }

        return true;
    }

    @SuppressWarnings("null")
    private static DimPos segmentPosition(TradeRoute.Segment segment)
    {
        return segment.path().isEmpty() ? null : new DimPos(segment.dimension(), segment.path().getFirst());
    }

    private static boolean rejectSegment(RouteConnectionResult result, TradeRoute.Segment segment, DimPos position)
    {
        result.validationRejection = "segment=" + segment.type() + " position=" +
            (position == null ? "missing" : position.shortDescription());
        return false;
    }

    /**
     * Finds a route from a source trade-capable building to a destination station.
     * <p>
     * A direct same-dimension multimodal path is attempted first. If no direct path exists, installed valid dimensional linkages on
     * both endpoint buildings are used to build one-transfer or Overworld-Nether-Overworld segmented routes.
     *
     * @param source source station or outpost
     * @param destination destination station data
     * @param loadChunks whether BFS searches may load chunks while exploring rails
     * @return connection result containing the route when one is found
     */
    @SuppressWarnings("null")
    public static RouteConnectionResult findRoute(ITradeCapable source,
        StationData destination,
        boolean loadChunks)
    {
        if (source == null || destination == null || source.getColony() == null || source.getColony().getWorld() == null)
        {
            return new RouteConnectionResult(false, null, null, 0L);
        }

        MinecraftServer server = source.getColony().getWorld().getServer();
        if (server == null)
        {
            return new RouteConnectionResult(false, null, null, source.getColony().getWorld().getGameTime());
        }

        ServerLevel sourceLevel = server.getLevel(source.getColony().getDimension());
        ServerLevel destinationLevel = server.getLevel(destination.getDimension());
        if (sourceLevel == null || destinationLevel == null)
        {
            return new RouteConnectionResult(false,
                source.getRouteStartPosition(),
                null,
                source.getColony().getWorld().getGameTime());
        }

        BlockPos sourceRoutePosition = source.getRouteStartPosition();
        BlockPos destinationRoutePosition = destination.getRouteStartPosition();
        boolean allowWater = source.getColony().getResearchManager().getResearchEffects()
            .getEffectStrength(MCTPResearchConstants.MARITIME_TRADE) > 0;
        RouteSearchContext context = new RouteSearchContext(loadChunks, allowWater);
        try (RouteChunkLoadContext ignored = context.chunkContext)
        {
            context.logRouteStart(source, destination, sourceLevel, destinationLevel);

            RouteConnectionResult air = null;
            if (sourceLevel.dimension().equals(destinationLevel.dimension()))
            {
                air = AirRouteConnection.findRoute(source, destination, allowWater, true, context.chunkContext);
                context.considerFailure(air, 0, destination.getRouteStartPosition());
            }

            RouteConnectionResult direct =
                new RouteConnectionResult(false, sourceRoutePosition, null, source.getColony().getWorld().getGameTime());
            if (sourceLevel.dimension().equals(destinationLevel.dimension()))
            {
                direct = context.tryModalSegment(sourceLevel, sourceRoutePosition, destinationRoutePosition);
            }

            if (air != null && air.isConnected() &&
                (!direct.isConnected() || estimatedTravelCost(air.getRoute()) <= estimatedTravelCost(direct.getRoute())))
            {
                return finishRouteSearch(context, air, source, destination);
            }
            if (direct.isConnected())
            {
                return finishRouteSearch(context, direct, source, destination);
            }
            context.considerFailure(direct, 0, destinationRoutePosition);

            ITradeCapable destinationBuilding = destination.getStation();
            List<DimensionalLinkageRecord> sourceLinkages = installedValidLinkages(source);
            List<DimensionalLinkageRecord> destinationLinkages = installedValidLinkages(destinationBuilding);
            List<DimensionalLinkageRecord> combinedLinkages = combineLinkages(sourceLinkages, destinationLinkages);
            context.logLinkages(sourceLinkages, destinationLinkages, combinedLinkages);
            RouteConnectionResult routed = findLinkedRoute(sourceLevel,
                sourceRoutePosition,
                destinationLevel,
                destinationRoutePosition,
                sourceLinkages,
                destinationLinkages,
                combinedLinkages,
                context);
            if (routed != null && routed.isConnected())
            {
                return finishRouteSearch(context, routed, source, destination);
            }

            return finishRouteSearch(context, direct, source, destination);
        }
    }

    /** Calculates the route-selection cost without changing physical shipment distance. */
    private static double estimatedTravelCost(TradeRoute route)
    {
        if (route == null)
        {
            return Double.POSITIVE_INFINITY;
        }
        double cost = 0.0D;
        boolean hasTraversableSegment = false;
        for (TradeRoute.Segment segment : route.segments())
        {
            if (segment.distance() > 0)
            {
                if (hasTraversableSegment)
                {
                    cost += 1.0D;
                }
                cost += segment.distance() / Math.max(1.0D, com.deathfrog.mctradepost.MCTPConfig.getTradeSpeedMultiplier(segment.type()));
                hasTraversableSegment = true;
            }
        }
        return cost;
    }

    /**
     * Selects the supported dimensional route shape and tries the available linkage candidates.
     *
     * @param sourceLevel level containing the source endpoint
     * @param sourceRoutePosition source route position
     * @param destinationLevel level containing the destination endpoint
     * @param destinationRoutePosition destination route position
     * @param sourceLinkages valid linkages installed at the source
     * @param destinationLinkages valid linkages installed at the destination
     * @param combinedLinkages unique linkage candidates from both endpoints
     * @param context per-search cache, limits, and diagnostics
     * @return a connected segmented result, or {@code null} when no supported linked route is found
     */
    private static RouteConnectionResult findLinkedRoute(ServerLevel sourceLevel,
        BlockPos sourceRoutePosition,
        ServerLevel destinationLevel,
        BlockPos destinationRoutePosition,
        List<DimensionalLinkageRecord> sourceLinkages,
        List<DimensionalLinkageRecord> destinationLinkages,
        List<DimensionalLinkageRecord> combinedLinkages,
        RouteSearchContext context)
    {
        if (combinedLinkages.isEmpty())
        {
            return null;
        }

        if (sourceLevel.dimension().equals(Level.OVERWORLD) && destinationLevel.dimension().equals(Level.OVERWORLD))
        {
            return findOverworldToOverworldRoute(sourceLevel,
                sourceRoutePosition,
                destinationRoutePosition,
                sourceLinkages,
                destinationLinkages,
                combinedLinkages,
                context);
        }

        for (DimensionalLinkageRecord linkage : combinedLinkages)
        {
            if (!context.tryBeginPairAttempt())
            {
                return null;
            }

            if (sourceLevel.dimension().equals(Level.OVERWORLD) && destinationLevel.dimension().equals(Level.NETHER))
            {
                RouteConnectionResult route = tryOneTransferRoute(sourceLevel,
                    sourceRoutePosition,
                    linkage.overworldEndpoint().get(),
                    linkage.netherEndpoint().get(),
                    destinationLevel,
                    destinationRoutePosition,
                    context);
                if (route != null && route.isConnected())
                {
                    return route;
                }
            }
            else if (sourceLevel.dimension().equals(Level.NETHER) && destinationLevel.dimension().equals(Level.OVERWORLD))
            {
                RouteConnectionResult route = tryOneTransferRoute(sourceLevel,
                    sourceRoutePosition,
                    linkage.netherEndpoint().get(),
                    linkage.overworldEndpoint().get(),
                    destinationLevel,
                    destinationRoutePosition,
                    context);
                if (route != null && route.isConnected())
                {
                    return route;
                }
            }
        }

        return null;
    }

    /**
     * Tries to connect two Overworld endpoints through distinct entry and exit linkages in the Nether.
     * <p>
     * Linkages installed at the respective endpoints are preferred. If those candidates fail, the combined linkage set is used as a
     * fallback unless it is identical to both preferred sets.
     *
     * @param overworld level containing both route endpoints
     * @param sourceRoutePosition source route position
     * @param destinationRoutePosition destination route position
     * @param sourceLinkages preferred entry linkages installed at the source
     * @param destinationLinkages preferred exit linkages installed at the destination
     * @param combinedLinkages unique fallback linkages from both endpoints
     * @param context per-search cache, limits, and diagnostics
     * @return a connected Overworld-Nether-Overworld result, or {@code null} when no linkage pair connects
     */
    private static RouteConnectionResult findOverworldToOverworldRoute(ServerLevel overworld,
        BlockPos sourceRoutePosition,
        BlockPos destinationRoutePosition,
        List<DimensionalLinkageRecord> sourceLinkages,
        List<DimensionalLinkageRecord> destinationLinkages,
        List<DimensionalLinkageRecord> combinedLinkages,
        RouteSearchContext context)
    {
        MinecraftServer server = overworld.getServer();
        ServerLevel nether = server.getLevel(NullnessBridge.assumeNonnull(Level.NETHER));
        if (nether == null)
        {
            return null;
        }

        RouteConnectionResult endpointOwnedRoute =
            tryOverworldToOverworldLinkagePairs(overworld, nether, sourceRoutePosition, destinationRoutePosition, sourceLinkages, destinationLinkages, context);
        if (endpointOwnedRoute != null && endpointOwnedRoute.isConnected())
        {
            return endpointOwnedRoute;
        }

        if (sameLinkageSet(sourceLinkages, combinedLinkages) && sameLinkageSet(destinationLinkages, combinedLinkages))
        {
            return null;
        }

        return tryOverworldToOverworldLinkagePairs(overworld, nether, sourceRoutePosition, destinationRoutePosition, combinedLinkages, combinedLinkages, context);
    }

    /**
     * Attempts to build an Overworld-Nether-Overworld route from one set of entry linkages and one set of exit linkages.
     *
     * @param overworld Overworld level
     * @param nether Nether level
     * @param sourceRoutePosition source rail start position
     * @param destinationRoutePosition destination rail start position
     * @param entryLinkages candidate linkages reachable from the source side
     * @param exitLinkages candidate linkages reachable from the destination side
     * @param context per-search cache and safety limits
     * @return connected route result, or null when no linkage pair connects both endpoints
     */
    private static RouteConnectionResult tryOverworldToOverworldLinkagePairs(ServerLevel overworld,
        ServerLevel nether,
        BlockPos sourceRoutePosition,
        BlockPos destinationRoutePosition,
        List<DimensionalLinkageRecord> entryLinkages,
        List<DimensionalLinkageRecord> exitLinkages,
        RouteSearchContext context)
    {
        if (sourceRoutePosition == null || destinationRoutePosition == null)
        {
            return null;
        }

        for (DimensionalLinkageRecord entry : entryLinkages)
        {
            for (DimensionalLinkageRecord exit : exitLinkages)
            {
                if (entry.id().equals(exit.id()))
                {
                    continue;
                }

                if (!context.tryBeginPairAttempt())
                {
                    return null;
                }

                RouteConnectionResult startToEntry =
                    context.tryModalSegment(overworld, sourceRoutePosition, entry.overworldEndpoint().get().pos());
                if (!startToEntry.isConnected())
                {
                    context.considerFailure(startToEntry, 0, entry.overworldEndpoint().get().pos());
                    continue;
                }

                RouteConnectionResult netherSegment =
                    context.tryModalSegment(nether, entry.netherEndpoint().get().pos(), exit.netherEndpoint().get().pos());
                if (!netherSegment.isConnected())
                {
                    context.considerFailure(netherSegment, 1, exit.netherEndpoint().get().pos());
                    continue;
                }

                RouteConnectionResult exitToDestination =
                    context.tryModalSegment(overworld, exit.overworldEndpoint().get().pos(), destinationRoutePosition);
                if (!exitToDestination.isConnected())
                {
                    context.considerFailure(exitToDestination, 2, destinationRoutePosition);
                    continue;
                }

                @SuppressWarnings("null")
                TradeRoute route = joinedRoute(startToEntry,
                    TradeRoute.Segment.transfer(entry.overworldEndpoint().get(), entry.netherEndpoint().get()),
                    netherSegment,
                    TradeRoute.Segment.transfer(exit.netherEndpoint().get(), exit.overworldEndpoint().get()),
                    exitToDestination);

                return new RouteConnectionResult(true, destinationRoutePosition, route, overworld.getGameTime());
            }
        }

        return null;
    }

    /**
     * Checks whether two linkage lists contain the same linkage ids, ignoring order.
     *
     * @param first first linkage list to compare
     * @param second second linkage list to compare
     * @return true when both lists describe the same set of linkages
     */
    private static boolean sameLinkageSet(List<DimensionalLinkageRecord> first, List<DimensionalLinkageRecord> second)
    {
        if (first.size() != second.size())
        {
            return false;
        }

        Set<UUID> firstIds = new HashSet<>();
        for (DimensionalLinkageRecord linkage : first)
        {
            firstIds.add(linkage.id());
        }

        for (DimensionalLinkageRecord linkage : second)
        {
            if (!firstIds.contains(linkage.id()))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Combines source and destination linkage records while preserving order and removing duplicate linkage ids.
     *
     * @param sourceLinkages valid linkages installed on the source endpoint
     * @param destinationLinkages valid linkages installed on the destination endpoint
     * @return ordered combined linkage records
     */
    private static List<DimensionalLinkageRecord> combineLinkages(List<DimensionalLinkageRecord> sourceLinkages,
        List<DimensionalLinkageRecord> destinationLinkages)
    {
        Map<UUID, DimensionalLinkageRecord> combined = new LinkedHashMap<>();
        for (DimensionalLinkageRecord linkage : sourceLinkages)
        {
            combined.put(linkage.id(), linkage);
        }
        for (DimensionalLinkageRecord linkage : destinationLinkages)
        {
            combined.putIfAbsent(linkage.id(), linkage);
        }
        return List.copyOf(combined.values());
    }

    /**
     * Builds a route containing one dimensional transfer and a multimodal leg on each side.
     *
     * @param sourceLevel level containing the source and transfer origin
     * @param sourceRoutePosition source route position
     * @param transferFrom transfer endpoint in the source dimension
     * @param transferTo paired transfer endpoint in the destination dimension
     * @param destinationLevel level containing the transfer destination and final endpoint
     * @param destinationRoutePosition final route position
     * @param context per-search cache, limits, and diagnostics
     * @return a connected composed result, or {@code null} when either local leg does not connect
     */
    private static RouteConnectionResult tryOneTransferRoute(ServerLevel sourceLevel,
        BlockPos sourceRoutePosition,
        DimPos transferFrom,
        DimPos transferTo,
        ServerLevel destinationLevel,
        BlockPos destinationRoutePosition,
        RouteSearchContext context)
    {
        if (sourceRoutePosition == null || destinationRoutePosition == null)
        {
            return null;
        }

        RouteConnectionResult startToTransfer =
            context.tryModalSegment(sourceLevel, sourceRoutePosition, transferFrom.pos());
        if (!startToTransfer.isConnected())
        {
            context.considerFailure(startToTransfer, 0, transferFrom.pos());
            return null;
        }

        RouteConnectionResult transferToDestination =
            context.tryModalSegment(destinationLevel, transferTo.pos(), destinationRoutePosition);
        if (!transferToDestination.isConnected())
        {
            context.considerFailure(transferToDestination, 1, destinationRoutePosition);
            return null;
        }

        TradeRoute route = joinedRoute(startToTransfer, TradeRoute.Segment.transfer(transferFrom, transferTo), transferToDestination);

        return new RouteConnectionResult(true, destinationRoutePosition, route, sourceLevel.getGameTime());
    }

    /**
     * Joins two local route results around one dimensional transfer.
     *
     * @param first local route before the transfer
     * @param transfer dimensional transfer segment
     * @param second local route after the transfer
     * @return combined segmented route
     */
    private static TradeRoute joinedRoute(RouteConnectionResult first, TradeRoute.Segment transfer,
        RouteConnectionResult second)
    {
        List<TradeRoute.Segment> segments = new ArrayList<>(routeSegments(first));
        segments.add(transfer);
        segments.addAll(routeSegments(second));
        return new TradeRoute(segments);
    }

    /**
     * Joins three local route results around an outbound and return dimensional transfer.
     *
     * @param first local route before entering the intermediate dimension
     * @param firstTransfer transfer into the intermediate dimension
     * @param middle route across the intermediate dimension
     * @param secondTransfer transfer back from the intermediate dimension
     * @param last local route to the final endpoint
     * @return combined segmented route
     */
    private static TradeRoute joinedRoute(RouteConnectionResult first, TradeRoute.Segment firstTransfer,
        RouteConnectionResult middle, TradeRoute.Segment secondTransfer,
        RouteConnectionResult last)
    {
        List<TradeRoute.Segment> segments = new ArrayList<>(routeSegments(first));
        segments.add(firstTransfer);
        segments.addAll(routeSegments(middle));
        segments.add(secondTransfer);
        segments.addAll(routeSegments(last));
        return new TradeRoute(segments);
    }

    /**
     * Extracts the canonical segment list from a local connection result.
     *
     * @param result local connection result
     * @return result route segments, or an empty list when the result has no segmented route
     */
    private static List<TradeRoute.Segment> routeSegments(RouteConnectionResult result)
    {
        return result != null && result.route != null ? result.route.segments() : List.of();
    }

    /**
     * Logs route-search diagnostics when a search was unusually expensive or hit a safety limit.
     *
     * @param context per-search counters and elapsed time
     * @param result result selected for the route search
     * @param source source trade-capable building
     * @param destination destination station data
     * @return the supplied result
     */
    private static RouteConnectionResult finishRouteSearch(RouteSearchContext context,
        RouteConnectionResult result,
        ITradeCapable source,
        StationData destination)
    {
        long elapsedNanos = System.nanoTime() - context.startNanos;
        if (elapsedNanos >= ROUTE_SEARCH_LOG_NANOS || context.pairLimitReached)
        {
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route search {} -> {} connected={} loadChunks={} segmentSearches={} cacheHits={} pairAttempts={} pairLimitReached={} elapsedMs={}",
                source.getRouteStartPosition(),
                destination.getRouteStartPosition(),
                result != null && result.isConnected(),
                context.loadChunks,
                context.segmentSearchCount,
                context.cacheHitCount,
                context.pairAttempts,
                context.pairLimitReached,
                elapsedNanos / 1_000_000L));
        }
        if (result != null && !result.isConnected() && context.bestFailure != null)
        {
            result.failureDiagnostic = context.bestFailure;
            result.closestPoint = context.bestFailure.position().pos();
        }
        context.logRouteFinished(result, elapsedNanos);
        return result;
    }

    /**
     * Identifies a same-dimension multimodal segment request within one route search.
     *
     * @param dimension dimension containing the rail segment
     * @param start segment start position
     * @param end segment end position
     */
    private record ModalSegmentKey(ResourceKey<Level> dimension, BlockPos start, BlockPos end) { }

    /**
     * Stores per-route-search counters and caches repeated same-dimension multimodal searches.
     */
    private static class RouteSearchContext
    {
        private final long routeSearchId = ROUTE_SEARCH_SEQUENCE.incrementAndGet();
        private final boolean loadChunks;
        private final boolean allowWater;
        private final RouteChunkLoadContext chunkContext;
        private final long startNanos = System.nanoTime();
        private final Map<ModalSegmentKey, RouteConnectionResult> segmentCache = new LinkedHashMap<>();
        private int segmentSearchCount = 0;
        private int cacheHitCount = 0;
        private int pairAttempts = 0;
        private boolean pairLimitReached = false;
        private RouteConnectionResult.RouteFailureDiagnostic bestFailure;
        private int bestFailureStage = -1;
        private double bestFailureDistance = Double.POSITIVE_INFINITY;

        /**
         * Creates a route search context for one call to {@link #findRoute(ITradeCapable, StationData, boolean)}.
         *
         * @param loadChunks whether rail searches within new modal searches may chunk-load while exploring
         */
        private RouteSearchContext(boolean loadChunks, boolean allowWater)
        {
            this.loadChunks = loadChunks;
            this.allowWater = allowWater;
            this.chunkContext = new RouteChunkLoadContext(loadChunks);
        }

        /**
         * Logs the beginning of a dimension-aware route search.
         *
         * @param source source building for the route search
         * @param destination destination station data for the route search
         * @param sourceLevel level containing the source rail
         * @param destinationLevel level containing the destination rail
         */
        private void logRouteStart(ITradeCapable source, StationData destination, ServerLevel sourceLevel, ServerLevel destinationLevel)
        {
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route #{} START source={} sourceDim={} destination={} destinationDim={} loadChunks={} allowWater={}",
                routeSearchId,
                source.getRouteStartPosition(),
                sourceLevel.dimension().location(),
                destination.getRouteStartPosition(),
                destinationLevel.dimension().location(),
                loadChunks,
                allowWater));
        }

        /**
         * Logs the linkage candidates available to a route search, including their identities.
         *
         * @param sourceLinkages source-owned linkages
         * @param destinationLinkages destination-owned linkages
         * @param combinedLinkages unique linkages after combining endpoint records
         */
        @SuppressWarnings("null")
        private void logLinkages(List<DimensionalLinkageRecord> sourceLinkages,
            List<DimensionalLinkageRecord> destinationLinkages,
            List<DimensionalLinkageRecord> combinedLinkages)
        {
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route #{} LINKAGES source={} sourceIds={} destination={} destinationIds={} combined={} combinedIds={}",
                routeSearchId,
                sourceLinkages.size(),
                sourceLinkages.stream().map(DimensionalLinkageRecord::id).toList(),
                destinationLinkages.size(),
                destinationLinkages.stream().map(DimensionalLinkageRecord::id).toList(),
                combinedLinkages.size(),
                combinedLinkages.stream().map(DimensionalLinkageRecord::id).toList()));
        }

        /**
         * Logs the final result for a route search.
         *
         * @param result route search result
         * @param elapsedNanos elapsed wall-clock nanoseconds
         */
        private void logRouteFinished(RouteConnectionResult result, long elapsedNanos)
        {
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route #{} END connected={} loadChunks={} segmentSearches={} cacheHits={} pairAttempts={} pairLimitReached={} elapsedMs={}",
                routeSearchId,
                result != null && result.isConnected(),
                loadChunks,
                segmentSearchCount,
                cacheHitCount,
                pairAttempts,
                pairLimitReached,
                elapsedNanos / 1_000_000L));
        }

        /**
         * Records an attempted linkage pair and enforces the route-search pair limit.
         *
         * @return true if the route search may continue with this pair
         */
        private boolean tryBeginPairAttempt()
        {
            if (pairAttempts >= MAX_LINKAGE_PAIR_ATTEMPTS)
            {
                pairLimitReached = true;
                TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route #{} PAIR_LIMIT pairAttempts={} max={}",
                    routeSearchId,
                    pairAttempts,
                    MAX_LINKAGE_PAIR_ATTEMPTS));
                return false;
            }
            pairAttempts++;
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route #{} PAIR_ATTEMPT {}/{}",
                routeSearchId,
                pairAttempts,
                MAX_LINKAGE_PAIR_ATTEMPTS));
            return true;
        }

        /** Retains a failed frontier from the furthest completed dimensional leg. */
        private void considerFailure(RouteConnectionResult result, int stage, BlockPos target)
        {
            
            if (result == null || result.failureDiagnostic == null || stage < bestFailureStage)
            {
                return;
            }

            @SuppressWarnings("null")
            double distance = target == null ? Double.POSITIVE_INFINITY : result.failureDiagnostic.position().pos().distSqr(target);
            if (stage > bestFailureStage || bestFailure == null || distance < bestFailureDistance)
            {
                bestFailure = result.failureDiagnostic;
                bestFailureStage = stage;
                bestFailureDistance = distance;
            }
        }

        /**
         * Finds or reuses a same-dimension multimodal connection for the current route search.
         *
         * @param level level containing the segment
         * @param start segment start position
         * @param end segment end position
         * @return route connection result for this segment
         */
        @SuppressWarnings("null")
        private RouteConnectionResult tryModalSegment(ServerLevel level, @Nonnull BlockPos start, @Nonnull BlockPos end)
        {
            ModalSegmentKey key = new ModalSegmentKey(level.dimension(), start, end);
            RouteConnectionResult cached = segmentCache.get(key);
            if (cached != null)
            {
                cacheHitCount++;
                TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route #{} SEGMENT_CACHE dim={} start={} end={} connected={}",
                    routeSearchId,
                    level.dimension().location(),
                    start,
                    end,
                    cached.isConnected()));
                return cached;
            }

            segmentSearchCount++;
            int segmentIndex = segmentSearchCount;
            long segmentStartNanos = System.nanoTime();
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route #{} SEGMENT_BEGIN index={} dim={} start={} end={} loadChunks={}",
                routeSearchId,
                segmentIndex,
                level.dimension().location(),
                start,
                end,
                loadChunks));
            RouteConnectionResult result =
                MultimodalRouteConnection.findRoute(level, start, end, allowWater, chunkContext);
            TraceUtils.dynamicTrace(TRACE_TRACKPATH, () -> MCTradePostMod.LOGGER.warn("Trade route #{} SEGMENT_END index={} dim={} start={} end={} connected={} pathSize={} elapsedMs={}",
                routeSearchId,
                segmentIndex,
                level.dimension().location(),
                start,
                end,
                result != null && result.isConnected(),
                result == null || result.getRoute() == null ? 0 : result.getRoute().firstPath().size(),
                (System.nanoTime() - segmentStartNanos) / 1_000_000L));
            segmentCache.put(key, result);
            return result;
        }
    }

    /**
     * Validates the loaded interior positions of a cached rail segment.
     * <p>
     * Endpoint positions are excluded because they may be modal handoff or building connection blocks. Unloaded positions are
     * accepted optimistically to avoid forcing chunk loads during cache validation.
     *
     * @param level level containing the segment
     * @param path ordered endpoint-inclusive rail path
     * @return {@code true} when the path is non-empty and every loaded interior position remains a track block
     */
    private static boolean validateRailSegment(ServerLevel level, List<BlockPos> path,
        java.util.function.Consumer<BlockPos> onRejection)
    {
        if (path == null || path.isEmpty())
        {
            onRejection.accept(null);
            return false;
        }

        for (int i = 1; i < path.size() - 1; i++)
        {
            BlockPos step = path.get(i);
            if (step == null)
            {
                onRejection.accept(null);
                return false;
            }
            if (!level.isLoaded(step))
            {
                continue;
            }
            if (!DimensionalLinkageItem.isTrackBlock(level, step))
            {
                onRejection.accept(step);
                return false;
            }
        }
        return true;
    }

    /**
     * Validates one endpoint of a cached dimensional transfer.
     *
     * @param server active Minecraft server
     * @param endpoint dimensional endpoint to validate
     * @return {@code true} when the endpoint is unloaded or remains a valid transport anchor beside an active portal
     */
    private static boolean validateTransferEndpoint(MinecraftServer server, DimPos endpoint)
    {
        if (endpoint == null)
        {
            return false;
        }
        ServerLevel level = server.getLevel(endpoint.dimension());
        if (level == null)
        {
            return false;
        }
        if (!level.isLoaded(endpoint.pos()))
        {
            return true;
        }
        return DimensionalLinkageItem.isValidTransportAnchor(level, endpoint.pos()) &&
            DimensionalLinkageItem.isAdjacentToActivePortal(level, endpoint.pos());
    }

    /**
     * Gets all complete and currently valid dimensional linkages installed on the supplied source station.
     * <p>
     * Route discovery treats unloaded linkage endpoints optimistically, matching cached rail validation. The station module's GUI
     * validation may report those same endpoints as unloaded so players can see that the status is not fully confirmed.
     *
     * @param source trade-capable source building
     * @return linkage records that can participate in route discovery
     */
    public static List<DimensionalLinkageRecord> installedValidLinkages(ITradeCapable source)
    {
        if (!(source instanceof BuildingStation station))
        {
            return List.of();
        }

        BuildingStationConnectionModule module = station.getModule(MCTPBuildingModules.STATION_CONNECTION);
        if (module == null)
        {
            return List.of();
        }

        List<DimensionalLinkageRecord> linkages = new ArrayList<>();
        for (ItemStack stack : module.getDimensionalLinkages())
        {
            DimensionalLinkageRecord record = DimensionalLinkageItem.linkageRecord(stack);
            if (isRouteUsableLinkage(station, stack, record))
            {
                linkages.add(record);
            }
        }
        return linkages;
    }

    /**
     * Tests whether an installed linkage can be considered during route discovery.
     *
     * @param station station that owns the installed linkage
     * @param stack installed linkage item stack
     * @param record linkage record read from the stack
     * @return true when the linkage is complete, dimensionally valid, and has no loaded invalid endpoints
     */
    private static boolean isRouteUsableLinkage(BuildingStation station, ItemStack stack, DimensionalLinkageRecord record)
    {
        if (station == null || stack == null || stack.isEmpty() || !stack.is(NullnessBridge.assumeNonnull(MCTradePostMod.DIMENSIONAL_LINKAGE.get())) || record == null || !record.isComplete())
        {
            return false;
        }

        DimPos overworld = record.overworldEndpoint().orElse(null);
        DimPos nether = record.netherEndpoint().orElse(null);
        if (overworld == null || nether == null || !overworld.isOverworld() || !nether.isNether())
        {
            return false;
        }

        MinecraftServer server = station.getColony() == null || station.getColony().getWorld() == null
            ? null
            : station.getColony().getWorld().getServer();
        if (server == null)
        {
            return false;
        }

        return isRouteUsableEndpoint(server, overworld) && isRouteUsableEndpoint(server, nether);
    }

    /**
     * Tests a linkage endpoint for route discovery, treating unloaded chunks as provisionally valid.
     *
     * @param server active Minecraft server
     * @param endpoint endpoint to test
     * @return true when the endpoint is either unloaded or currently confirms as portal-adjacent track
     */
    private static boolean isRouteUsableEndpoint(MinecraftServer server, DimPos endpoint)
    {
        if (endpoint == null)
        {
            return false;
        }

        ServerLevel level = server.getLevel(endpoint.dimension());
        if (level == null)
        {
            return false;
        }

        if (!level.isLoaded(endpoint.pos()))
        {
            return true;
        }

        return DimensionalLinkageItem.isValidTransportAnchor(level, endpoint.pos()) &&
            DimensionalLinkageItem.isAdjacentToActivePortal(level, endpoint.pos());
    }
}
