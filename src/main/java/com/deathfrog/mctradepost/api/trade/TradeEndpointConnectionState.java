package com.deathfrog.mctradepost.api.trade;

/** Connection lifecycle notifications delivered to adapter endpoints. */
public enum TradeEndpointConnectionState
{
    CONNECTED,
    DISCONNECTED,
    INVALIDATED,
    REMOVED
}
