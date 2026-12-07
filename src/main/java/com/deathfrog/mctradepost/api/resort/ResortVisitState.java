package com.deathfrog.mctradepost.api.resort;

/**
 * Lifecycle states exposed for an external resort visit.
 */
public enum ResortVisitState
{
    RESERVED,
    CHECKED_IN,
    PENDING,
    SATISFYING,
    PROVIDER_ERROR,
    COMPLETED,
    CANCELLED
}
