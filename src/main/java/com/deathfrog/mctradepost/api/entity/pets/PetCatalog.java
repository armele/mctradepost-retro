package com.deathfrog.mctradepost.api.entity.pets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

/** Keeps trainer order and saved identities independent of add-on setup order. */
final class PetCatalog
{
    private final Map<ResourceLocation, PetDefinition> types = new TreeMap<>();
    private final Map<ResourceLocation, ResourceLocation> triggers = new HashMap<>();
    private final Map<String, PetDefinition> legacy = new LinkedHashMap<>();

    void add(ResourceLocation id, ResourceLocation trigger, PetDefinition definition)
    {
        if (definition.trainingCount() <= 0 || definition.coinCost() < 0 || definition.exoticLevel() < 0)
        {
            throw new IllegalArgumentException("Expected positive count and nonnegative cost and research for " + id);
        }
        if (types.containsKey(id))
        {
            throw new IllegalArgumentException("Duplicate working pet " + id);
        }
        ResourceLocation owner = triggers.putIfAbsent(trigger, id);
        if (owner != null)
        {
            throw new IllegalArgumentException("Training item " + trigger + " for " + id + " already triggers " + owner);
        }
        types.put(id, definition);
    }

    void addLegacyName(String name, PetDefinition definition)
    {
        legacy.put(name, definition);
    }

    @Nullable
    String legacyName(PetDefinition definition)
    {
        for (Map.Entry<String, PetDefinition> entry : legacy.entrySet())
        {
            if (entry.getValue() == definition)
            {
                return entry.getKey();
            }
        }
        return null;
    }

    List<PetDefinition> definitions()
    {
        List<PetDefinition> result = new ArrayList<>(legacy.values());
        for (PetDefinition definition : types.values())
        {
            if (legacyName(definition) == null)
            {
                result.add(definition);
            }
        }
        return List.copyOf(result);
    }

    @Nullable
    PetDefinition get(ResourceLocation id)
    {
        return types.get(id);
    }

    @Nullable
    PetDefinition resolve(@Nonnull String savedType)
    {
        PetDefinition builtIn = legacy.get(savedType);
        if (builtIn != null)
        {
            return builtIn;
        }
        ResourceLocation id = ResourceLocation.tryParse(savedType);
        return id == null ? null : get(id);
    }
}
