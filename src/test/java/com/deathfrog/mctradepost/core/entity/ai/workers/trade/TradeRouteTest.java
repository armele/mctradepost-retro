package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

class TradeRouteTest
{
    @SuppressWarnings("null")
    @Test
    void computesUniformDistanceAndZeroCostDockHandoffs()
    {
        TradeRoute route = new TradeRoute(List.of(
            TradeRoute.Segment.road(Level.OVERWORLD, List.of(BlockPos.ZERO, BlockPos.ZERO.east(), BlockPos.ZERO.east(2))),
            TradeRoute.Segment.interchange(Level.OVERWORLD, BlockPos.ZERO.east(2)),
            TradeRoute.Segment.dock(Level.OVERWORLD, BlockPos.ZERO.east(3)),
            TradeRoute.Segment.water(Level.OVERWORLD, List.of(BlockPos.ZERO.east(4), BlockPos.ZERO.east(5)))));

        assertEquals(3, route.totalDistance());
        assertEquals(TradeRoute.SegmentType.ROAD, route.firstPath().isEmpty() ? null : route.segments().getFirst().type());
    }

    @SuppressWarnings("null")
    @Test
    void reversalPreservesModesAndReversesTheirPaths()
    {
        BlockPos first = new BlockPos(1, 2, 3);
        BlockPos second = first.east();
        TradeRoute reversed = new TradeRoute(List.of(
            TradeRoute.Segment.road(Level.OVERWORLD, List.of(first, second)),
            TradeRoute.Segment.dock(Level.OVERWORLD, second),
            TradeRoute.Segment.water(Level.OVERWORLD, List.of(second, second.east())))).reversed();

        assertEquals(TradeRoute.SegmentType.WATER, reversed.segments().getFirst().type());
        assertEquals(second.east(), reversed.segments().getFirst().path().getFirst());
        assertEquals(TradeRoute.SegmentType.DOCK, reversed.segments().get(1).type());
        assertEquals(TradeRoute.SegmentType.ROAD, reversed.segments().getLast().type());
    }

    @SuppressWarnings("null")
    @Test
    void airTransitUsesHorizontalEuclideanDistanceAndReversesEndpoints()
    {
        BlockPos origin = new BlockPos(10, 90, 20);
        BlockPos destination = new BlockPos(13, 120, 24);
        TradeRoute route = new TradeRoute(List.of(
            TradeRoute.Segment.mooring(Level.OVERWORLD, origin),
            TradeRoute.Segment.airTransit(Level.OVERWORLD, origin, destination),
            TradeRoute.Segment.mooring(Level.OVERWORLD, destination)));

        assertEquals(5, route.totalDistance());
        TradeRoute reversed = route.reversed();
        assertEquals(destination, reversed.segments().get(1).path().getFirst());
        assertEquals(origin, reversed.segments().get(1).path().getLast());
    }

    @SuppressWarnings("null")
    @Test
    void identifiesOnlyRoutesContainingAirTravelAsAirRoutes()
    {
        TradeRoute terrestrial = new TradeRoute(List.of(
            TradeRoute.Segment.rail(Level.OVERWORLD, positions(0, 2)),
            TradeRoute.Segment.interchange(Level.OVERWORLD, BlockPos.ZERO.east(2)),
            TradeRoute.Segment.road(Level.OVERWORLD, positions(2, 4))));
        TradeRoute air = new TradeRoute(List.of(
            TradeRoute.Segment.mooring(Level.OVERWORLD, BlockPos.ZERO),
            TradeRoute.Segment.airTransit(Level.OVERWORLD, BlockPos.ZERO, BlockPos.ZERO.east(10)),
            TradeRoute.Segment.mooring(Level.OVERWORLD, BlockPos.ZERO.east(10))));

        assertFalse(AirRouteConnection.isAirRoute(null));
        assertFalse(AirRouteConnection.isAirRoute(terrestrial));
        assertTrue(AirRouteConnection.isAirRoute(air));
    }

    @SuppressWarnings("null")
    @Test
    void transportModesAreDistinctOrderedAndNormalizeAirTransit()
    {
        TradeRoute route = new TradeRoute(List.of(
            TradeRoute.Segment.rail(Level.OVERWORLD, positions(0, 2)),
            TradeRoute.Segment.interchange(Level.OVERWORLD, BlockPos.ZERO.east(2)),
            TradeRoute.Segment.airTransit(Level.OVERWORLD, BlockPos.ZERO.east(2), BlockPos.ZERO.east(20)),
            TradeRoute.Segment.mooring(Level.OVERWORLD, BlockPos.ZERO.east(20)),
            TradeRoute.Segment.air(Level.OVERWORLD, positions(20, 22)),
            TradeRoute.Segment.rail(Level.OVERWORLD, positions(22, 24))));

        assertEquals(List.of(TradeRoute.SegmentType.RAIL, TradeRoute.SegmentType.AIR), route.transportModes());
    }

    @SuppressWarnings("null")
    @Test
    void traversedDimensionsExcludeOriginAndRemainDistinctAndOrdered()
    {
        DimPos overworldEndpoint = new DimPos(Level.OVERWORLD, BlockPos.ZERO.east(2));
        DimPos netherEndpoint = new DimPos(Level.NETHER, BlockPos.ZERO);
        TradeRoute route = new TradeRoute(List.of(
            TradeRoute.Segment.rail(Level.OVERWORLD, positions(0, 2)),
            TradeRoute.Segment.transfer(overworldEndpoint, netherEndpoint),
            TradeRoute.Segment.rail(Level.NETHER, positions(0, 4)),
            TradeRoute.Segment.transfer(netherEndpoint, overworldEndpoint),
            TradeRoute.Segment.rail(Level.OVERWORLD, positions(2, 5))));

        assertEquals(List.of(Level.NETHER), route.traversedDimensions(Level.OVERWORLD));
    }

    @SuppressWarnings("null")
    @Test
    void segmentSpeedFactorsApplyAcrossModeBoundariesWithoutChangingRouteDistance()
    {
        TradeRoute route = new TradeRoute(List.of(
            TradeRoute.Segment.road(Level.OVERWORLD, positions(0, 5)),
            TradeRoute.Segment.interchange(Level.OVERWORLD, BlockPos.ZERO.east(5)),
            TradeRoute.Segment.air(Level.OVERWORLD, positions(5, 25)),
            TradeRoute.Segment.airTransit(Level.OVERWORLD, BlockPos.ZERO.east(25), BlockPos.ZERO.east(125)),
            TradeRoute.Segment.mooring(Level.OVERWORLD, BlockPos.ZERO.east(125)),
            TradeRoute.Segment.rail(Level.OVERWORLD, positions(125, 130))));

        assertEquals(130, route.totalDistance());
        assertEquals(65, route.advanceDistance(0, 14, type -> switch (type)
        {
            case AIR -> 4.0D;
            case AIR_TRANSIT -> 10.0D;
            default -> 1.0D;
        }));
        assertEquals(130, route.advanceDistance(65, 12, type -> switch (type)
        {
            case AIR -> 4.0D;
            case AIR_TRANSIT -> 10.0D;
            default -> 1.0D;
        }));
    }

    private static List<BlockPos> positions(int startX, int endX)
    {
        return java.util.stream.IntStream.rangeClosed(startX, endX)
            .mapToObj(x -> new BlockPos(x, 0, 0))
            .toList();
    }

    @Test
    void endpointFlightPathRisesBeforeMovingTowardBorder()
    {
        BlockPos bay = new BlockPos(0, 64, 0);
        List<BlockPos> path = AirRouteConnection.endpointFlightPath(bay, new BlockPos(3, 66, 0));

        assertEquals(List.of(
            new BlockPos(0, 64, 0),
            new BlockPos(0, 65, 0),
            new BlockPos(0, 66, 0),
            new BlockPos(1, 66, 0),
            new BlockPos(2, 66, 0),
            new BlockPos(3, 66, 0)), path);
    }
}
