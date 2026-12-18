package com.deathfrog.mctradepost.api.wishingwell;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

/**
 * Read-only datapack configuration. JEI looks up ritual.&lt;namespace&gt;.&lt;path&gt;.description
 * using the definition ID, replacing path slashes with dots. Multiple definitions can share one handler.
 */
public interface IRitualDefinition
{
    /**
     * Computes the JEI translation key for a definition, including nested datapack paths.
     *
     * @param id definition resource ID
     * @return the language key for the localized description
     */
    static String descriptionKey(ResourceLocation id)
    {
        return id.toLanguageKey("ritual", "description").replace('/', '.');
    }

    /** @return item ID in companion_item, unique among loaded rituals */
    ResourceLocation companionItem();

    /** @return number of matching items consumed on success (companion_item_count) */
    int companionItemCount();

    /** @return effect_type, a namespaced handler ID for external effects */
    String effect();

    /** @return handler-defined target string */
    String target();

    /** @return configured radius in blocks */
    int radius();

    /** @return coin_cost in units of the specified coin */
    int requiredCoins();

    /** @return registry ID of the payment item (coin_type) */
    String coinType();

    /** @return a detached copy of the optional parameters object, empty when omitted */
    JsonObject parameters();
}
