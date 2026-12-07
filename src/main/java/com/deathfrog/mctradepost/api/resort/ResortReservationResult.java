package com.deathfrog.mctradepost.api.resort;

import java.util.Optional;
import java.util.UUID;

/**
 * Result of attempting to reserve a resort visit.
 *
 * @param status reservation outcome
 * @param visitId newly allocated visit ID when accepted
 */
public record ResortReservationResult(Status status, Optional<UUID> visitId)
{
    /** Possible reservation outcomes. */
    public enum Status
    {
        ACCEPTED,
        FULL,
        DUPLICATE_VISITOR,
        UNKNOWN_PROVIDER,
        INVALID_REQUEST
    }
}
