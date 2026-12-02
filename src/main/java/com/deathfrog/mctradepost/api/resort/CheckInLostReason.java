package com.deathfrog.mctradepost.api.resort;

/** Reason that a physical visitor lost an active Resort check-in. */
public enum CheckInLostReason
{
    /** The provider could no longer resolve the loaded entity. */
    ENTITY_UNAVAILABLE,

    /** The provider resolved the entity outside the Resort's dimension. */
    WRONG_DIMENSION
}
