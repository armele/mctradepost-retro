package com.deathfrog.mctradepost.core.livestock;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.entity.pets.PetDefinition;
import com.deathfrog.mctradepost.api.entity.pets.PetTypeRegistry;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * An immutable offer shared by the trainer and the Pet Shop display.
 *
 * @param entityType factory for the animal
 * @param item exact trigger item
 * @param count number of items required
 * @param coinCost price in trade coins
 * @param exoticLevel minimum Exotic research strength
 * @param pet whether this offer trains a working pet
 */
public record TrainingOffer(EntityType<?> entityType, @Nonnull Item item, int count, int coinCost, int exoticLevel, boolean pet)
{
    /**
     * Builds working pet offers in trainer order, with built-ins first.
     *
     * @return a fresh mutable list so the trainer can append livestock offers
     */
    @SuppressWarnings("null")
    public static List<TrainingOffer> pets()
    {
        List<TrainingOffer> result = new ArrayList<>();
        for (PetDefinition type : PetTypeRegistry.definitions())
        {
            result.add(new TrainingOffer(type.entityType(), type.trainingItem(), type.trainingCount(),
                type.coinCost(), type.exoticLevel(), true));
        }
        return result;
    }

    /**
     * @return a fresh stack for inventory checks or display
     */
    public ItemStack trainingStack()
    {
        return new ItemStack(item, count);
    }
}
