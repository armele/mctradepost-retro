package com.deathfrog.mctradepost.core.event.wishingwell.ritual;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.wishingwell.IRitualHandler;
import com.deathfrog.mctradepost.api.wishingwell.RitualHandlerRegistry;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import com.google.gson.JsonElement;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nonnull;

public class RitualManager extends SimpleJsonResourceReloadListener
{
    private static final String RITUAL_FOLDER = "rituals";
    private static final Map<ResourceLocation, RitualDefinitionHelper> rituals = new HashMap<>();

    public static final String RITUAL_EFFECT_SLAY = "slay";
    public static final String RITUAL_EFFECT_WEATHER = "weather";
    public static final String RITUAL_EFFECT_SUMMON = "summon";
    public static final String RITUAL_EFFECT_TRANSFORM = "transform";
    public static final String RITUAL_EFFECT_COMMUNITY = "community";
    public static final String RITUAL_EFFECT_OUTPOST    = "outpost";
    public static final String RITUAL_EFFECT_KNOWLEDGE  = "knowledge";
    public static final String RITUAL_EFFECT_RESURRECTION = "resurrection";
    public static final String RITUAL_EFFECT_SOWING = "sowing";
    public static final String RITUAL_EFFECT_UNDERSTANDING = "understanding";

    public RitualManager()
    {
        super(MCTradePostMod.GSON, RITUAL_FOLDER);
    }

    /**
     * Called when the resource manager is reloading resources. This method is responsible for loading all rituals from the given
     * jsonMap and registering them in the rituals map.
     *
     * @param objectMap         a map from resource location to the json element representing the ritual.
     * @param resourceManager the resource manager that is reloading resources.
     * @param profiler        the profiler to use when loading the rituals.
     */
    @SuppressWarnings("null")
    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> objectMap,
        @Nonnull ResourceManager resourceManager,
        @Nonnull ProfilerFiller profiler)
    {
        rituals.clear();

        MCTradePostMod.LOGGER.info("Ritual map size: {}", objectMap.size());

        Map<ResourceLocation, ResourceLocation> companions = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : objectMap.entrySet())
        {
            ResourceLocation id = entry.getKey();
            try
            {
                RitualDefinition definition = RitualDefinition.CODEC.parse(JsonOps.INSTANCE, entry.getValue()).getOrThrow();
                IRitualHandler handler = RitualHandlerRegistry.find(definition.effect()).orElse(null);
                if (handler != null)
                {
                    handler.validate(id, definition);
                }
                else if (!isBuiltIn(definition.effect()))
                {
                    MCTradePostMod.LOGGER.warn("Ritual {} has no handler for {}", id, definition.effect());
                }

                RitualDefinitionHelper helper = new RitualDefinitionHelper(id, definition);
                if (ResourceLocation.tryParse(definition.coinType()) == null || helper.getCoinAsItem() == null)
                {
                    throw new IllegalArgumentException("Unknown coin " + definition.coinType());
                }
                ResourceLocation previous = companions.putIfAbsent(definition.companionItem(), id);
                if (previous != null)
                {
                    rituals.remove(previous);
                    MCTradePostMod.LOGGER.error("Disabling conflicting rituals {} and {} for {}", previous, id, definition.companionItem());
                    continue;
                }
                rituals.put(id, helper);
            }
            catch (RuntimeException exception)
            {
                MCTradePostMod.LOGGER.error("Rejected ritual {}", id, exception);
            }
        }

        MCTradePostMod.LOGGER.info("Loaded {} ritual definitions", rituals.size());
    }

    private static boolean isBuiltIn(String effect)
    {
        return switch (effect)
        {
            case RITUAL_EFFECT_SLAY, RITUAL_EFFECT_WEATHER, RITUAL_EFFECT_SUMMON, RITUAL_EFFECT_TRANSFORM,
                RITUAL_EFFECT_COMMUNITY, RITUAL_EFFECT_OUTPOST, RITUAL_EFFECT_KNOWLEDGE, RITUAL_EFFECT_RESURRECTION,
                RITUAL_EFFECT_SOWING, RITUAL_EFFECT_UNDERSTANDING -> true;
            default -> false;
        };
    }

    /**
     * Retrieves a ritual definition helper for the specified resource location.
     *
     * @param id the resource location of the ritual.
     * @return the ritual definition helper associated with the given resource location, or null if no such ritual exists.
     */
    public static RitualDefinitionHelper getRitual(ResourceLocation id)
    {
        return rituals.get(id);
    }

    /**
     * Puts a ritual definition helper into the map of rituals.
     *
     * @param id     the resource location of the ritual.
     * @param helper the ritual definition helper to store in the map.
     */
    public static void putRitual(ResourceLocation id, RitualDefinitionHelper helper)
    {
        rituals.put(id, helper);
    }

    /**
     * Replaces the complete ritual set with an authoritative synchronized copy.
     *
     * @param definitions ritual definitions keyed by their resource location
     */
    public static void replaceRituals(Map<ResourceLocation, RitualDefinition> definitions)
    {
        rituals.clear();
        definitions.forEach((id, definition) -> {
            if (definition != null)
            {
                rituals.put(id, new RitualDefinitionHelper(id, definition));
            }
        });
    }

    /**
     * Retrieves all the ritual definitions that have been loaded.
     *
     * @return a map of resource locations to their corresponding ritual definition helpers.
     */
    public static Map<ResourceLocation, RitualDefinitionHelper> getAllRituals()
    {
        return rituals;
    }

    /**
     * Retrieves all the ritual definitions that have been loaded, but without the helper objects that wrap them. This is useful for
     * serializing the rituals to the client, for example.
     *
     * @return a map of resource locations to their corresponding ritual definitions.
     */
    public static Map<ResourceLocation, RitualDefinition> getUnwrappedRituals()
    {
        Map<ResourceLocation, RitualDefinition> unwrappedRituals = new HashMap<>();

        rituals.forEach((id, helper) -> unwrappedRituals.put(id, helper.getDefinition()));

        return unwrappedRituals;
    }
}
