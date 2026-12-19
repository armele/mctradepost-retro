package com.deathfrog.mctradepost.api.entity.pets;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;

/**
 * Acquisition requirements for a working pet. Feeding always uses kibble.
 *
 * @param entityType registered working animal
 * @param trainingItem unique item that triggers acquisition
 * @param trainingCount number of items consumed
 * @param coinCost price in trade coins
 * @param exoticLevel minimum Exotic research strength
 */
public record PetDefinition(EntityType<? extends Animal> entityType, Item trainingItem, int trainingCount, int coinCost, int exoticLevel)
{
}
