package com.deathfrog.mctradepost.api.entity.pets;

import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.minecolonies.api.blocks.ModBlocks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Working pet definitions registered on both sides during common setup. */
public final class PetTypeRegistry
{
    private static final PetCatalog CATALOG = new PetCatalog();

    private PetTypeRegistry()
    {
    }

    /**
     * Registers Trade Post pets in their original trainer order during common setup.
     *
     * @throws IllegalArgumentException if a type or trigger conflicts with another registration
     */
    public static void registerBuiltIns()
    {
        CATALOG.addLegacyName("Wolf", register(MCTradePostMod.PET_WOLF.get(), Items.BONE, 16, 3, 0));
        CATALOG.addLegacyName("Fox", register(MCTradePostMod.PET_FOX.get(), Items.SWEET_BERRIES, 16, 3, 0));
        CATALOG.addLegacyName("Cat", register(MCTradePostMod.PET_CAT.get(), Items.COD, 16, 3, 0));
        CATALOG.addLegacyName("Parrot", register(MCTradePostMod.PET_PARROT.get(), ModBlocks.blockCorn.asItem(), 16, 3, 0));
        CATALOG.addLegacyName("Axolotl", register(MCTradePostMod.PET_AXOLOTL.get(), Items.KELP, 16, 3, 1));
        CATALOG.addLegacyName("Panda", register(MCTradePostMod.PET_PANDA.get(), Items.BAMBOO, 16, 3, 1));
        CATALOG.addLegacyName("Dragon", register(MCTradePostMod.PET_DRAGON.get(), Items.CHORUS_FRUIT, 16, 5, 3));
    }

    /**
     * Registers a working pet once from enqueued common setup work on both physical sides.
     * Working pet triggers take precedence over livestock triggers.
     *
     * @param <P> animal implementing both working pet contracts
     * @param entityType registered entity factory
     * @param trainingItem unique registered acquisition item other than air or kibble
     * @param trainingCount positive quantity consumed
     * @param coinCost nonnegative price in trade coins
     * @param exoticLevel nonnegative minimum Exotic research strength
     * @return the registered definition
     * @throws IllegalArgumentException if the type or trigger is invalid or duplicated, or a requirement is out of range
     */
    public static <P extends Animal & ITradePostPet & IHerdingPet> PetDefinition register(
        EntityType<P> entityType, Item trainingItem, int trainingCount, int coinCost, int exoticLevel)
    {
        if (entityType == null || BuiltInRegistries.ENTITY_TYPE.getResourceKey(entityType).isEmpty())
        {
            throw new IllegalArgumentException("Expected a registered pet entity type");
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        if (trainingItem == null || trainingItem == Items.AIR || trainingItem == MCTradePostMod.KIBBLE.get()
            || BuiltInRegistries.ITEM.getResourceKey(trainingItem).isEmpty())
        {
            throw new IllegalArgumentException("Invalid training item for " + id + ": " + trainingItem);
        }
        PetDefinition definition = new PetDefinition(entityType, trainingItem, trainingCount, coinCost, exoticLevel);
        CATALOG.add(id, BuiltInRegistries.ITEM.getKey(trainingItem), definition);
        return definition;
    }

    /**
     * @return built-ins in original order followed by add-ons sorted by entity identifier
     */
    public static List<PetDefinition> definitions()
    {
        return CATALOG.definitions();
    }

    /**
     * Resolves an exact entity type independently of its Java superclass.
     *
     * @param type live animal type
     * @return its definition, or null for an unmanaged type
     */
    @Nullable
    public static PetDefinition get(@Nonnull EntityType<?> type)
    {
        return CATALOG.get(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    /**
     * @param savedType namespaced entity identifier or original built-in pet name
     * @return the matching definition, or null for missing or malformed identifiers
     */
    @Nullable
    public static PetDefinition resolve(String savedType)
    {
        if (savedType == null ) return null;
        
        return CATALOG.resolve(savedType);
    }

    static String displayName(PetDefinition definition)
    {
        String legacy = CATALOG.legacyName(definition);
        return legacy == null ? definition.entityType().getDescription().getString() : legacy;
    }
}
