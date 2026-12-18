package com.deathfrog.mctradepost.api.wishingwell;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/**
 * Process-wide registry independent of datapack reloads. Register during common setup
 * using enqueueWork. Built-in effects use reserved unqualified names and always run first.
 */
public final class RitualHandlerRegistry
{
    private static final Map<ResourceLocation, IRitualHandler> HANDLERS = new ConcurrentHashMap<>();

    private RitualHandlerRegistry()
    {
    }

    /**
     * Associates an effect with a shared instance. One instance can serve several IDs.
     *
     * @param id namespaced effect ID owned by the registering mod
     * @param handler implementation for matching definitions
     * @throws NullPointerException if either argument is null
     * @throws IllegalStateException if this ID was already registered
     */
    public static void register(ResourceLocation id, IRitualHandler handler)
    {
        IRitualHandler previous = HANDLERS.putIfAbsent(id, Objects.requireNonNull(handler));
        if (previous != null)
        {
            throw new IllegalStateException("Duplicate ritual effect " + id + " registered by "
                + previous.getClass().getName() + " and " + handler.getClass().getName());
        }
    }

    /**
     * Resolves only explicitly namespaced add-on effects.
     *
     * @param effect raw effect_type from the datapack
     * @return matching handler, empty for malformed, built-in or unregistered names
     */
    public static Optional<IRitualHandler> find(String effect)
    {
        ResourceLocation id = effect.indexOf(':') > 0 ? ResourceLocation.tryParse(effect) : null;
        return id == null ? Optional.empty() : Optional.ofNullable(HANDLERS.get(id));
    }
}
