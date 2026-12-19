package com.deathfrog.mctradepost.api.entity.pets;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.minecolonies.api.util.InventoryUtils;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Shared kibble supply and cargo rules for all working pets. */
public final class PetFeeding
{
    public static final int RESERVE = 8;

    private PetFeeding()
    {
    }

    /**
     * Counts the kibble needed to fill a pet's reserve.
     *
     * @param pet pet whose inventory to check
     * @return missing quantity, or zero if the pet cannot carry more kibble
     */
    public static int missingKibble(ITradePostPet pet)
    {
        ItemStackHandler inventory = pet.getInventory();
        return inventory == null ? 0 : Math.max(0, RESERVE - InventoryUtils.getItemCountInItemHandler(inventory, MCTradePostMod.KIBBLE.get()));
    }

    /**
     * Moves up to the missing quantity of kibble, including partial stacks.
     *
     * @param source inventory supplying kibble
     * @param target inventory receiving kibble
     * @param missing upper bound on the transfer
     * @return whether any kibble was transferred
     */
    @SuppressWarnings("null")
    public static boolean transferKibble(IItemHandler source, IItemHandler target, int missing)
    {
        int remaining = missing;
        for (int slot = 0; slot < source.getSlots() && remaining > 0; slot++)
        {
            ItemStack stack = source.getStackInSlot(slot);
            if (!stack.is(MCTradePostMod.KIBBLE.get()))
            {
                continue;
            }

            int amount = Math.min(stack.getCount(), remaining);
            ItemStack offered = source.extractItem(slot, amount, true);
            int accepted = offered.getCount() - ItemHandlerHelper.insertItemStacked(target, offered, true).getCount();
            if (accepted <= 0)
            {
                continue;
            }

            ItemStack extracted = source.extractItem(slot, accepted, false);
            ItemStack rejected = ItemHandlerHelper.insertItemStacked(target, extracted, false);
            remaining -= extracted.getCount() - rejected.getCount();
            if (!rejected.isEmpty())
            {
                source.insertItem(slot, rejected, false);
            }
        }
        return remaining < missing;
    }

    /**
     * Computes how much of a stack to keep while scanning slots in order.
     *
     * @param stack current inventory stack
     * @param remaining reserve still needed after earlier slots
     * @return number of items protected in this slot
     */
    @SuppressWarnings("null")
    public static int protectedCount(ItemStack stack, int remaining)
    {
        return stack.is(MCTradePostMod.KIBBLE.get()) ? Math.min(remaining, stack.getCount()) : 0;
    }

    /**
     * Deposits cargo, retaining the shared kibble reserve and any items rejected by the destination.
     *
     * @param inventory pet inventory to unload
     * @param destination work location or delivery inventory
     * @return whether any items were delivered
     */
    @SuppressWarnings("null")
    public static boolean unloadCargo(ItemStackHandler inventory, @Nonnull IItemHandler destination)
    {
        int remaining = RESERVE;
        boolean changed = false;
        for (int slot = 0; slot < inventory.getSlots(); slot++)
        {
            ItemStack stack = inventory.getStackInSlot(slot);
            int keep = protectedCount(stack, remaining);
            remaining -= keep;
            int cargo = stack.getCount() - keep;
            if (cargo <= 0)
            {
                continue;
            }

            ItemStack rejected = ItemHandlerHelper.insertItemStacked(destination, stack.copyWithCount(cargo), false);
            if (rejected.getCount() < cargo)
            {
                int left = keep + rejected.getCount();
                inventory.setStackInSlot(slot, left == 0 ? ItemStack.EMPTY : stack.copyWithCount(left));
                changed = true;
            }
        }
        return changed;
    }
}
