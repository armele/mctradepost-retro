package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

class RegisteredEndpointReconcilerTest
{
    @SuppressWarnings("null")
    @Test
    void addsOnlySameDimensionEndpointsAndIsIdempotent()
    {
        ResourceKey<Level> stationDimension = dimension("station");
        ResourceKey<Level> otherDimension = dimension("other");
        GlobalPos eligible = GlobalPos.of(stationDimension, new BlockPos(10, 64, 10));
        GlobalPos wrongDimension = GlobalPos.of(otherDimension, new BlockPos(20, 64, 20));
        Map<DimPos, StationData> knownStations = new HashMap<>();

        int firstAdded = RegisteredEndpointReconciler.reconcile(knownStations, stationDimension,
            List.of(eligible, wrongDimension));
        int secondAdded = RegisteredEndpointReconciler.reconcile(knownStations, stationDimension,
            List.of(eligible, wrongDimension));

        assertEquals(1, firstAdded);
        assertEquals(0, secondAdded);
        assertTrue(knownStations.containsKey(new DimPos(stationDimension, eligible.pos())));
        assertFalse(knownStations.containsKey(new DimPos(otherDimension, wrongDimension.pos())));
        assertTrue(knownStations.get(new DimPos(stationDimension, eligible.pos())).isAdapterEndpoint());
    }

    @SuppressWarnings("null")
    @Test
    void ignoresInvalidZeroPositionEndpoint()
    {
        ResourceKey<Level> stationDimension = dimension("station");
        Map<DimPos, StationData> knownStations = new HashMap<>();

        int added = RegisteredEndpointReconciler.reconcile(knownStations, stationDimension,
            List.of(GlobalPos.of(stationDimension, BlockPos.ZERO)));

        assertEquals(0, added);
        assertTrue(knownStations.isEmpty());
    }

    @SuppressWarnings("null")
    private static ResourceKey<Level> dimension(String path)
    {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("test", path));
    }
}
