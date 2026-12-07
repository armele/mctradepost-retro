package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.annotation.Nonnull;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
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
        assertEquals("native_colony", tag.getString("endpointKind"));
    }

    @Test
    void nativeIdentityLoadsWhenLegacyNbtHasNoEndpointKind()
    {
        @SuppressWarnings("null")
        @Nonnull ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "legacy_native"));
        StationData original = new StationData(dimension, 42, new BlockPos(3, 65, 4));
        CompoundTag legacyTag = original.toNBT();
        legacyTag.remove("endpointKind");

        StationData restored = StationData.fromNBT(legacyTag);

        assertEquals(original, restored);
        assertEquals(42, restored.getColonyId());
        assertEquals("native_colony", restored.toNBT().getString("endpointKind"));
    }

    @Test
    void registeredEndpointKindRoundTripsWithoutAColonyIdIdentity()
    {
        @SuppressWarnings("null")
        @Nonnull ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "adapter"));
        @SuppressWarnings("null")
        StationData original = StationData.forRegisteredEndpoint(
            GlobalPos.of(dimension, new BlockPos(7, 70, 9)));

        StationData restored = StationData.fromNBT(original.toNBT());

        assertEquals(original, restored);
        assertTrue(restored.isAdapterEndpoint());
        assertEquals("registered", restored.toNBT().getString("endpointKind"));
    }

    @Test
    void endpointIdentityEqualityUsesOnlyDimensionAndPosition()
    {
        @SuppressWarnings("null")
        @Nonnull ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "shared_identity"));
        BlockPos position = new BlockPos(8, 71, 10);
        StationData nativeData = new StationData(dimension, 17, position);
        @SuppressWarnings("null")
        StationData registeredData = StationData.forRegisteredEndpoint(GlobalPos.of(dimension, position));

        assertEquals(nativeData, registeredData);
        assertEquals(nativeData.hashCode(), registeredData.hashCode());
    }

}
