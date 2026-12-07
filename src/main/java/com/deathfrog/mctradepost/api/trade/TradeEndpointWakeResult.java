package com.deathfrog.mctradepost.api.trade;

/** Immediate disposition of a wake request reported by its provider. */
public enum TradeEndpointWakeResult
{
    /** The endpoint was added to an activation attempt and may become ready later. */
    REQUESTED,
    /** The endpoint is already covered by an activation attempt that is still pending. */
    ALREADY_PENDING,
    /** The endpoint is already open for trade. */
    ALREADY_OPEN,
    /** The provider is waiting for a cooldown to elapse before accepting another request. */
    COOLDOWN,
    /** The provider has reached its limit for concurrent activations. */
    CAPACITY_EXHAUSTED,
    /** The provider declined the request for another reason. */
    REFUSED
}
