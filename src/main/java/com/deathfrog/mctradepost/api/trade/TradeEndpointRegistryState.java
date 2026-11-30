package com.deathfrog.mctradepost.api.trade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;

/** Mutable registry state kept separate from server-thread enforcement for focused testing. */
final class TradeEndpointRegistryState
{
    private static final int MAXIMUM_ADAPTER_ID = -2;
    private final Map<StationData, ITradeEndpoint> endpoints = new HashMap<StationData, ITradeEndpoint>();

    void register(ITradeEndpoint endpoint)
    {
        StationData identity = endpoint.getTradeEndpointIdentity();
        if (identity == null || identity.getColonyId() > MAXIMUM_ADAPTER_ID)
        {
            throw new IllegalArgumentException("Adapter endpoint IDs must be at or below -2.");
        }
        if (!identity.getDimension().equals(endpoint.getTradeEndpointDimension())
            || !identity.getBuildingPosition().equals(endpoint.getTradeEndpointPosition()))
        {
            throw new IllegalArgumentException("Endpoint identity must match its dimension and position.");
        }
        if (endpoints.putIfAbsent(identity, endpoint) != null)
        {
            throw new IllegalStateException("A trade endpoint is already registered for " + identity);
        }
    }

    boolean unregister(ITradeEndpoint endpoint)
    {
        return endpoint != null && endpoints.remove(endpoint.getTradeEndpointIdentity(), endpoint);
    }

    ITradeEndpoint resolve(StationData identity)
    {
        return endpoints.get(identity);
    }

    boolean owns(ITradeEndpoint endpoint)
    {
        return endpoint != null && endpoints.get(endpoint.getTradeEndpointIdentity()) == endpoint;
    }

    List<StationData> identities()
    {
        return new ArrayList<StationData>(endpoints.keySet());
    }

    void clear()
    {
        endpoints.clear();
    }
}
