package com.deathfrog.mctradepost.core.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.deathfrog.mctradepost.api.trade.TradeEndpointDescriptor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

class TradeRegistryListFormatterTest
{
    @Test
    void formatsOfflineUnloadedEndpointWithoutClaimingItIsOpen()
    {
        TradeRegistryEndpointSnapshot snapshot = new TradeRegistryEndpointSnapshot(descriptor(), false, true,
            false, null, false, null, false);

        List<String> lines = TradeRegistryListFormatter.format(1, snapshot);

        assertEquals("[1] Test endpoint [test:entrepot]", lines.getFirst());
        assertTrue(lines.contains("    live=no dimensionAvailable=yes chunkLoaded=no"));
        assertTrue(lines.contains("    implementation=none open=unknown"));
    }

    @Test
    void formatsLoadedLiveEndpointImplementationState()
    {
        TradeRegistryEndpointSnapshot snapshot = new TradeRegistryEndpointSnapshot(descriptor(), true, true,
            true, "test.EndpointBlockEntity", true, "test.EndpointBlockEntity", true);

        List<String> lines = TradeRegistryListFormatter.format(2, snapshot);

        assertTrue(lines.contains("    blockEntity=test.EndpointBlockEntity endpointBlock=yes"));
        assertTrue(lines.contains("    implementation=test.EndpointBlockEntity open=yes"));
    }

    @SuppressWarnings("null")
    private static TradeEndpointDescriptor descriptor()
    {
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "dimension"));
        return new TradeEndpointDescriptor(GlobalPos.of(dimension, new BlockPos(1, 64, 2)),
            new BlockPos(3, 64, 4), "Test endpoint", ResourceLocation.fromNamespaceAndPath("test", "entrepot"));
    }
}
