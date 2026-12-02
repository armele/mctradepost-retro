package com.deathfrog.mctradepost.core.colony.buildings.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

import com.deathfrog.mctradepost.api.trade.TradeTransportMode;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DimPos;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TrackRoute;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

class ExportDataShipmentContextTest
{
    @SuppressWarnings("null")
    @Test
    void routeConversionSnapshotsDistinctModesAndNetherPortalPresence()
    {
        DimPos overworldPortal = new DimPos(Level.OVERWORLD, new BlockPos(5, 64, 5));
        DimPos netherPortal = new DimPos(Level.NETHER, new BlockPos(1, 64, 1));
        TrackRoute route = new TrackRoute(List.of(
            TrackRoute.Segment.rail(Level.OVERWORLD, List.of(new BlockPos(1, 64, 1), new BlockPos(5, 64, 5))),
            TrackRoute.Segment.transfer(overworldPortal, netherPortal),
            TrackRoute.Segment.rail(Level.NETHER, List.of(new BlockPos(1, 64, 1), new BlockPos(3, 64, 3))),
            TrackRoute.Segment.transfer(netherPortal, overworldPortal),
            TrackRoute.Segment.water(Level.OVERWORLD, List.of(new BlockPos(5, 64, 5), new BlockPos(20, 64, 20)))));

        assertEquals(List.of(TradeTransportMode.RAIL, TradeTransportMode.NETHER_PORTAL,
            TradeTransportMode.WATER), ExportData.transportModesForRoute(route));
    }

    @SuppressWarnings("null")
    @Test
    void resettingTransactionClearsPersistedSettlementWait()
    {
        ExportData shipment = new ExportData(null,
            new StationData(Level.OVERWORLD, -1, new BlockPos(8, 64, 8)),
            null, 0, false);

        shipment.setSettlementPending(true);

        assertTrue(shipment.isSettlementPending());
        shipment.resetTransactionState();
        assertFalse(shipment.isSettlementPending());
    }
}
