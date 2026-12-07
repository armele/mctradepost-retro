package com.deathfrog.mctradepost.api.trade;

/** Result of attempting to register a live external trade endpoint. */
public enum TradeEndpointRegistrationResult
{
    /** The endpoint newly acquired its position. */
    REGISTERED,

    /** The same live endpoint already owns its position. */
    ALREADY_REGISTERED,

    /** A different registered endpoint already owns the position. */
    REGISTERED_ENDPOINT_CONFLICT,

    /** A native MineColonies trade building owns the position. */
    NATIVE_ENDPOINT_CONFLICT
}
