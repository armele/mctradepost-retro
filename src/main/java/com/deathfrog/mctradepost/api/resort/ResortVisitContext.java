package com.deathfrog.mctradepost.api.resort;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/**
 * Read-only context supplied to resort provider callbacks.
 *
 * @param visitId stable ID of this particular vacation
 * @param level server level containing the resort
 * @param resortPosition resort hut block position
 * @param providerData defensive copy of the immutable provider payload
 */
public record ResortVisitContext(UUID visitId, ServerLevel level, BlockPos resortPosition, CompoundTag providerData)
{
    /**
     * Returns a defensive copy of provider data.
     *
     * @return copied provider data
     */
    @Override
    public CompoundTag providerData()
    {
        return providerData.copy();
    }
}
