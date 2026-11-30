package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import javax.annotation.Nonnull;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

class StationDataEndpointIdentityTest
{
    @Test
    void nativeIdentityRoundTripsThroughExistingNbtShape()
    {
        @SuppressWarnings("null")
        @Nonnull ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "native"));
            
        StationData original = new StationData(dimension, 42, new BlockPos(1, 64, 2));

        CompoundTag tag = original.toNBT();
        StationData restored = StationData.fromNBT(tag);

        assertEquals(original, restored);
        assertEquals(original.hashCode(), restored.hashCode());
        assertFalse(tag.contains("endpointType"));
    }

    @Test
    void negativeAdapterIdentityUsesTheSamePersistedFields()
    {
        @SuppressWarnings("null")
        @Nonnull ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "adapter"));
        StationData original = new StationData(dimension, -2, new BlockPos(7, 70, 9));

        StationData restored = StationData.fromNBT(original.toNBT());

        assertEquals(original, restored);
        assertEquals(-2, restored.getColonyId());
    }
}
