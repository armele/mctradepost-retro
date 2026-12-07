package com.deathfrog.mctradepost.api.trade;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.ResourceLocation;

/** Process-wide registry for optional endpoint wake providers. */
public final class TradeEndpointWakeProviders
{
    private static final Map<ResourceLocation, TradeEndpointWakeProvider> PROVIDERS = new ConcurrentHashMap<>();

    private TradeEndpointWakeProviders()
    {
    }

    /**
     * Registers one provider per endpoint type during mod initialization.
     *
     * @param endpointType type published in the endpoint descriptor
     * @param provider provider whose runtime state must be scoped to the active server
     * @throws NullPointerException if either argument is null
     * @throws IllegalStateException if a different provider already owns the type
     */
    public static void register(ResourceLocation endpointType, TradeEndpointWakeProvider provider)
    {
        TradeEndpointWakeProvider existing = PROVIDERS.putIfAbsent(Objects.requireNonNull(endpointType),
            Objects.requireNonNull(provider));
        if (existing != null && existing != provider)
        {
            throw new IllegalStateException("A trade endpoint wake provider already owns " + endpointType);
        }
    }

    /**
     * Finds the provider advertised by a durable endpoint descriptor.
     *
     * @param endpoint known descriptor, or null for an unknown endpoint
     * @return provider, or null when unsupported or unknown
     */
    public static TradeEndpointWakeProvider find(TradeEndpointDescriptor endpoint)
    {
        return endpoint == null ? null : PROVIDERS.get(endpoint.endpointType());
    }
}
