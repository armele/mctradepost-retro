package com.deathfrog.mctradepost.api.trade;

/**
 * A transport mode or significant route transition used by a dispatched trade shipment.
 */
public enum TradeTransportMode
{
    /** Rail vehicle travel. */
    RAIL,
    /** Tagged-road wagon travel. */
    ROAD,
    /** Navigable-water travel. */
    WATER,
    /** Visible or abstract airship travel. */
    AIR,
    /** One or more Overworld-Nether transfers through linked Nether portals. */
    NETHER_PORTAL
}
