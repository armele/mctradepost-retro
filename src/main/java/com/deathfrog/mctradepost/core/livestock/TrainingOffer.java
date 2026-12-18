package com.deathfrog.mctradepost.core.livestock;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.entity.pets.PetTypes;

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
     * Builds the fixed working pet offers in their original order.
     *
     * @return working pet offers
     */
    public static List<TrainingOffer> pets()
    {
        List<TrainingOffer> result = new ArrayList<>();
        for (PetTypes type : PetTypes.values())
        {
            ItemStack stack = type.getTrainingItem();
            Item item = stack.getItem();

            if (item == null) continue;

            result.add(new TrainingOffer(type.getEntityType(), item, stack.getCount(),
                type.getCoinCost(), type.getExoticLevel(), true));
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
