package com.deathfrog.mctradepost.api.resort;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.NotNull;

import net.minecraft.resources.ResourceLocation;

/** Registry of Java resort integrations. */
public final class ResortVisitorRegistry
{
    private static final Map<ResourceLocation, IResortVisitorProvider> PROVIDERS = new ConcurrentHashMap<>();

    private ResortVisitorRegistry()
    {
    }

    /**
     * Registers a provider. Provider IDs must be globally unique.
     *
     * @param id provider ID owned by the registering mod
     * @param provider provider implementation
     * @throws IllegalStateException when the ID is already registered
     */
    public static void register(@NotNull final ResourceLocation id, @NotNull final IResortVisitorProvider provider)
    {
        IResortVisitorProvider previous = PROVIDERS.putIfAbsent(id, provider);
        if (previous != null)
        {
            throw new IllegalStateException("A resort visitor provider is already registered for " + id);
        }
    }

    /**
     * Finds a registered provider.
     *
     * @param id provider ID
     * @return provider when registered
     */
    public static Optional<IResortVisitorProvider> get(@NotNull final ResourceLocation id)
    {
        return Optional.ofNullable(PROVIDERS.get(id));
    }
}
