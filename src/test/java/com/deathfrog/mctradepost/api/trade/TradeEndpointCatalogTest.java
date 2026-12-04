package com.deathfrog.mctradepost.api.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

class TradeEndpointCatalogTest
{
    @Test
    @SuppressWarnings("null")
    void savesLoadsAndRemovesDurableDescriptor()
    {
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "catalog"));
        GlobalPos identity = GlobalPos.of(dimension, new BlockPos(12, 70, -8));
        TradeEndpointDescriptor descriptor = new TradeEndpointDescriptor(identity, new BlockPos(13, 70, -8),
            "Test endpoint", ResourceLocation.fromNamespaceAndPath("test", "endpoint"));
        TradeEndpointCatalog original = new TradeEndpointCatalog();
        original.put(descriptor);

        CompoundTag saved = original.save(new CompoundTag(), null);
        TradeEndpointCatalog restored = TradeEndpointCatalog.load(saved, null);

        assertEquals(descriptor, restored.get(identity));
        restored.remove(identity);
        assertNull(restored.get(identity));
    }
}
