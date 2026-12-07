package com.deathfrog.mctradepost.api.resort;

import java.util.Optional;

import net.minecraft.core.BlockPos;

/**
 * Context supplied when a physical visitor is returned to {@link ResortVisitState#RESERVED} because its active check-in was lost.
 *
 * @param visit immutable visit context
 * @param reason reason the check-in was lost
 * @param previousRelaxationSpot spot released during the transition, when one was assigned
 */
public record CheckInLostContext(
    ResortVisitContext visit,
    CheckInLostReason reason,
    Optional<BlockPos> previousRelaxationSpot)
{
}
