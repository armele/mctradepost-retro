package com.deathfrog.mctradepost.api.trade;

import javax.annotation.Nullable;

/** Identifies how persisted endpoint data is resolved. */
public enum TradeEndpointKind
{
    /** A MineColonies building resolved from colony state. */
    NATIVE_COLONY("native_colony"),

    /** An external endpoint resolved from the live endpoint registry. */
    REGISTERED("registered");

    private final String serializedName;

    TradeEndpointKind(String serializedName)
    {
        this.serializedName = serializedName;
    }

    /**
     * Returns the stable value written to persistent data.
     *
     * @return stable serialized name
     */
    public String getSerializedName()
    {
        return serializedName;
    }

    /**
     * Resolves a persisted endpoint kind.
     *
     * @param serializedName persisted name
     * @return matching endpoint kind, or {@code null} for an unknown value
     */
    public static @Nullable TradeEndpointKind fromSerializedName(String serializedName)
    {
        for (TradeEndpointKind kind : values())
        {
            if (kind.serializedName.equals(serializedName))
            {
                return kind;
            }
        }
        return null;
    }
}
