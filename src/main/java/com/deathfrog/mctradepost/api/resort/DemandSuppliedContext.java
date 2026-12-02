package com.deathfrog.mctradepost.api.resort;

import net.minecraft.world.item.ItemStack;

/**
 * Context for an item delivery. Ownership of {@code suppliedStack} transfers to the provider only when its callback returns normally.
 *
 * @param visit visit context
 * @param demandIndex stable index in the immutable demand list
 * @param suppliedStack actual extracted stack
 */
public record DemandSuppliedContext(ResortVisitContext visit, int demandIndex, ItemStack suppliedStack)
{
}
