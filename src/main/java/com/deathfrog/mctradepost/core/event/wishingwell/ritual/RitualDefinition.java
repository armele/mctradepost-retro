package com.deathfrog.mctradepost.core.event.wishingwell.ritual;

import com.deathfrog.mctradepost.api.wishingwell.IRitualDefinition;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

/** Immutable configuration shared by server processing and JEI. */
public record RitualDefinition(ResourceLocation companionItem, int companionItemCount, String effect,
    String target, int radius, int requiredCoins, String coinType, JsonObject parameters) implements IRitualDefinition
{
    private static final Codec<JsonObject> PARAMETERS = ExtraCodecs.JSON.comapFlatMap(
        json -> json.isJsonObject() ? DataResult.success(json.getAsJsonObject())
            : DataResult.error(() -> "Ritual parameters must be an object"), object -> object);

    public static final Codec<RitualDefinition> CODEC = codec(PARAMETERS);

    // NBT cannot represent heterogeneous JSON arrays or distinguish booleans from bytes.
    @SuppressWarnings("null")
    static final Codec<RitualDefinition> NETWORK_CODEC = codec(Codec.STRING.xmap(
        value -> JsonParser.parseString(value).getAsJsonObject(), JsonObject::toString));

    /**
     * Copies the parameters so callers cannot change the loaded definition.
     *
     * @param companionItem required offering ID
     * @param companionItemCount number of items consumed
     * @param effect effect name or namespaced handler ID
     * @param target effect-specific target
     * @param radius effect radius in blocks
     * @param requiredCoins payment amount
     * @param coinType payment item ID
     * @param parameters handler-specific configuration
     */
    public RitualDefinition
    {
        parameters = parameters.deepCopy();
    }

    /** {@inheritDoc} */
    @Override
    public JsonObject parameters()
    {
        return parameters.deepCopy();
    }

    @SuppressWarnings("null")
    private static Codec<RitualDefinition> codec(Codec<JsonObject> parametersCodec)
    {
        return RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("companion_item").forGetter(RitualDefinition::companionItem),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("companion_item_count").forGetter(RitualDefinition::companionItemCount),
            Codec.STRING.fieldOf("effect_type").forGetter(RitualDefinition::effect),
            Codec.STRING.fieldOf("target").forGetter(RitualDefinition::target),
            Codec.INT.fieldOf("radius").forGetter(RitualDefinition::radius),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("coin_cost").forGetter(RitualDefinition::requiredCoins),
            Codec.STRING.fieldOf("coin_type").forGetter(RitualDefinition::coinType),
            parametersCodec.optionalFieldOf("parameters", new JsonObject()).forGetter(RitualDefinition::parameters)
        ).apply(instance, RitualDefinition::new));
    }
}
