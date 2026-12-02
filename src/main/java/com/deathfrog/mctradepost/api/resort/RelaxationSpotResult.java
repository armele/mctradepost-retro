package com.deathfrog.mctradepost.api.resort;

import java.util.Optional;

import net.minecraft.core.BlockPos;

/**
 * Result of requesting an exclusive resort relaxation spot.
 *
 * @param status operation status
 * @param position assigned position when successful
 */
public record RelaxationSpotResult(ResortOperationResult status, Optional<BlockPos> position)
{
}
