package com.deathfrog.mctradepost.api.resort;

import java.util.Optional;

/**
 * Result of querying an active visit.
 *
 * @param status query outcome
 * @param visit snapshot only when the status is {@link Status#FOUND}
 */
public record ResortVisitQueryResult(Status status, Optional<ResortVisitSnapshot> visit)
{
    /** Query outcomes that distinguish an invalid building from a missing visit. */
    public enum Status
    {
        FOUND,
        VISIT_NOT_FOUND,
        INVALID_RESORT
    }
}
