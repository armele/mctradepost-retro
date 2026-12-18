package com.deathfrog.mctradepost.api.wishingwell;

/** Reason a pending ritual was abandoned before its payment was refunded. */
public enum RitualCancellationReason
{
    /** The handler still requested another attempt at its configured limit. */
    TIMED_OUT,
    /** The definition disappeared or failed reload validation. */
    DEFINITION_REMOVED,
    /** The same definition ID now has different execution settings. */
    DEFINITION_CHANGED,
    /** The well was destroyed or unregistered. */
    WELL_INVALIDATED,
    /** A retry failed or threw an exception. */
    EXECUTION_FAILED
}
