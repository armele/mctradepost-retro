package com.deathfrog.mctradepost.api.trade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.GlobalPos;

/** Mutable registry state kept separate from server-thread enforcement for focused testing. */
final class TradeEndpointRegistryState
{
    private final Map<GlobalPos, ITradeEndpoint> endpoints = new HashMap<GlobalPos, ITradeEndpoint>();

    TradeEndpointRegistrationResult register(ITradeEndpoint endpoint)
    {
        if (endpoint == null || endpoint.getTradeEndpointIdentity() == null)
        {
            throw new IllegalArgumentException("A registered endpoint must provide an identity.");
        }
        GlobalPos identity = endpoint.getTradeEndpointIdentity();
        ITradeEndpoint existing = endpoints.putIfAbsent(identity, endpoint);
        if (existing == null)
        {
            return TradeEndpointRegistrationResult.REGISTERED;
        }
        if (existing == endpoint)
        {
            return TradeEndpointRegistrationResult.ALREADY_REGISTERED;
        }
        return TradeEndpointRegistrationResult.REGISTERED_ENDPOINT_CONFLICT;
    }

    boolean unregister(ITradeEndpoint endpoint)
    {
        return endpoint != null && endpoints.remove(endpoint.getTradeEndpointIdentity(), endpoint);
    }

    void remove(GlobalPos identity)
    {
        endpoints.remove(identity);
    }

    ITradeEndpoint resolve(GlobalPos identity)
    {
        return endpoints.get(identity);
    }

    boolean owns(ITradeEndpoint endpoint)
    {
        return endpoint != null && endpoints.get(endpoint.getTradeEndpointIdentity()) == endpoint;
    }

    List<GlobalPos> identities()
    {
        return new ArrayList<GlobalPos>(endpoints.keySet());
    }

    void clear()
    {
        endpoints.clear();
    }
}
