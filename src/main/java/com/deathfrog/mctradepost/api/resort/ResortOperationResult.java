package com.deathfrog.mctradepost.api.resort;

/** Result of an operation on an existing resort visit. */
public enum ResortOperationResult
{
    SUCCESS,
    VISIT_NOT_FOUND,
    INVALID_STATE,
    ENTITY_UNAVAILABLE,
    WRONG_DIMENSION,
    TOO_FAR_AWAY,
    NO_RELAXATION_SPOT,
    NOT_PHYSICAL,
    PROVIDER_UNAVAILABLE,
    FAILED
}
