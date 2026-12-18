package com.deathfrog.mctradepost.core.event.wishingwell.ritual;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.item.CoinItem;
import com.minecolonies.api.crafting.ItemStorage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class RitualState
{
    public enum RitualResult 
    {
        UNRECOGNIZED,
        NEEDS_INGREDIENTS,
        PENDING,
        FAILED,
        COMPLETED
    }

    private ResourceLocation pendingRitualId;
    private long pendingStartedGameTime;
    private int pendingAttempts;
    private final List<ItemStack> escrowedItems = new ArrayList<>();

    public List<ItemEntity> baseCoins = null;
    public List<ItemEntity> goldCoins = null;
    public List<ItemEntity> diamondCoins = null;
    public List<ItemEntity> companionItems = null;
    public long lastUsed = 0L;
    public RitualDefinition originalDefinition;
    public UUID offeringPlayerId;
    public CompoundTag handlerData = new CompoundTag();
    public int attemptLimit = 6;
    public int intervalTicks;
    public long nextAttempt;

    /**
     * Captures ownership of exactly the companion stacks selected for payment, in consumption order.
     * Unknown or mixed ownership leaves the ID unset. Coins never determine the player.
     *
     * @param definition configuration of the newly selected ritual
     */
    public void prepare(RitualDefinition definition)
    {
        originalDefinition = definition;
        handlerData = new CompoundTag();
        offeringPlayerId = null;
        int remaining = definition.companionItemCount();
        for (ItemEntity entity : companionItems)
        {
            if (!(entity.getOwner() instanceof ServerPlayer player)
                || (offeringPlayerId != null && !offeringPlayerId.equals(player.getUUID())))
            {
                offeringPlayerId = null;
                return;
            }
            offeringPlayerId = player.getUUID();
            remaining -= entity.getItem().getCount();
            if (remaining <= 0)
            {
                return;
            }
        }
    }

    /**
     * Starts a pending ritual and records the items held in escrow.
     *
     * @param ritualId the stable identifier of the ritual definition
     * @param gameTime the server game time at which the ritual became pending
     * @param items the exact item stacks removed from the world as payment
     */
    public void beginPending(ResourceLocation ritualId, long gameTime, List<ItemStack> items)
    {
        this.pendingRitualId = ritualId;
        this.pendingStartedGameTime = gameTime;
        this.pendingAttempts = 1;
        this.escrowedItems.clear();
        for (ItemStack stack : items)
        {
            this.escrowedItems.add(stack.copy());
        }
    }

    /**
     * Returns whether this state represents a ritual awaiting later work.
     *
     * @return true when a pending ritual identifier is present
     */
    public boolean isPending()
    {
        return this.pendingRitualId != null;
    }

    /**
     * Gets the identifier of the ritual awaiting later work.
     *
     * @return the ritual identifier, or null when no ritual is pending
     */
    public ResourceLocation getPendingRitualId()
    {
        return this.pendingRitualId;
    }

    /**
     * Gets the game time at which the pending ritual started.
     *
     * @return the starting game time
     */
    public long getPendingStartedGameTime()
    {
        return this.pendingStartedGameTime;
    }

    /**
     * Gets the number of times the pending ritual has been attempted.
     *
     * @return the attempt count, including the initial attempt
     */
    public int getPendingAttempts()
    {
        return this.pendingAttempts;
    }

    /** Increments the number of attempts made by the pending ritual. */
    public void incrementPendingAttempts()
    {
        this.pendingAttempts++;
    }

    /**
     * Gets copies of the item stacks held as payment for the pending ritual.
     *
     * @return copied escrowed item stacks
     */
    public List<ItemStack> getEscrowedItems()
    {
        List<ItemStack> copies = new ArrayList<>();
        for (ItemStack stack : this.escrowedItems)
        {
            copies.add(stack.copy());
        }
        return copies;
    }

    /** Clears pending metadata and its escrow after completion or refund. */
    public void clearPending()
    {
        this.pendingRitualId = null;
        this.pendingStartedGameTime = 0L;
        this.pendingAttempts = 0;
        this.escrowedItems.clear();
        originalDefinition = null;
        offeringPlayerId = null;
        handlerData = new CompoundTag();
        nextAttempt = 0L;
        intervalTicks = 0;
        attemptLimit = 6;
    }

    /**
     * Returns the total number of items in the given list of ItemEntities
     * 
     * @param list the list of ItemEntities to count, or null when the world entities have not been rebuilt
     * @return the total number of items
     */
    public int entityCount(List<ItemEntity> list)
    {
        if (list == null)
        {
            return 0;
        }
        int count = 0;
        for (ItemEntity entity : list)
        {
            count += entity.getItem().getCount();
        }
        return count;
    }

    /**
     * Returns true if the given requirementStack can be fulfilled by the contents of the wishing well's inventory.
     * 
     * @param requirementStack the stack of items required by the ritual
     * @return whether the well has enough items to fulfill the requirement
     */
    public boolean meetsRequirements(ItemStorage requirementStack)
    {
        // For rituals the Trade Post Coin is used, always (even if trade is configured to use another coin).
        CoinItem coinItem = MCTradePostMod.MCTP_COIN_ITEM.get();
        CoinItem goldCoin = MCTradePostMod.MCTP_COIN_GOLD.get();
        CoinItem diamondCoin = MCTradePostMod.MCTP_COIN_DIAMOND.get();

        if (coinItem == null || goldCoin == null || diamondCoin == null) 
        {
            throw new IllegalStateException("Trade Post Coin items not initialized. This should never happen. Please report.");
        }

        if (requirementStack.getItemStack().is(coinItem))
        {
            return entityCount(baseCoins) >= requirementStack.getAmount();
        }
        else if (requirementStack.getItemStack().is(goldCoin))
        {
            return entityCount(goldCoins) >= requirementStack.getAmount();
        }
        else if (requirementStack.getItemStack().is(diamondCoin))
        {
            return entityCount(diamondCoins) >= requirementStack.getAmount();
        }
        else
        {
            return false;
        }
    }

    /**
     * Removes the given number of coins from the wishing well's inventory.
     * 
     * @param requirementStack the stack of items to remove from the well
     */
    public void burnCoins(ItemStorage requirementStack)
    {
        int toBurn = requirementStack.getAmount();
        if (toBurn <= 0) return;

        // Select the correct coin pool based on item type
        final Item reqItem = requirementStack.getItemStack().getItem();
        List<ItemEntity> pool = null;

        // For rituals the Trade Post Coin is used, always (even if trade is configured to use another coin).
        if (reqItem == MCTradePostMod.MCTP_COIN_ITEM.get())
        {
            pool = this.baseCoins;
        }
        else if (reqItem == MCTradePostMod.MCTP_COIN_GOLD.get())
        {
            pool = this.goldCoins;
        }
        else if (reqItem == MCTradePostMod.MCTP_COIN_DIAMOND.get())
        {
            pool = this.diamondCoins;
        }
        if (pool == null || pool.isEmpty()) return;

        // Consume from only the selected pool
        for (Iterator<ItemEntity> it = pool.iterator(); it.hasNext() && toBurn > 0;)
        {
            ItemEntity entity = it.next();
            ItemStack stack = entity.getItem();
            int inStack = stack.getCount();

            if (inStack > toBurn)
            {
                // Burn part of the stack
                stack.shrink(toBurn);
                toBurn = 0;
                // entity remains with reduced count
            }
            else
            {
                // Burn the whole stack
                toBurn -= inStack;
                entity.discard();   // remove from world
                it.remove();        // keep cached list in sync
            }
        }
    }

    /**
     * Removes the requested number of companion items while preserving any excess items in their original entities.
     *
     * @param amount number of companion items to consume
     */
    public void burnCompanionItems(int amount)
    {
        int toBurn = amount;
        if (toBurn <= 0 || this.companionItems == null)
        {
            return;
        }

        for (ItemEntity entity : this.companionItems)
        {
            if (toBurn <= 0)
            {
                break;
            }

            ItemStack stack = entity.getItem();
            int inStack = stack.getCount();

            if (inStack > toBurn)
            {
                stack.shrink(toBurn);
                toBurn = 0;
            }
            else
            {
                toBurn -= inStack;
                entity.discard();
            }
        }
    }

    /**
     * Returns the total number of items in the companion items list.
     * @return the total number of companion items
     */
    public int getCompanionCount()
    {
        if (this.companionItems == null || this.companionItems.isEmpty()) return 0;

        int totalCompanionCount = this.companionItems.stream()
                .mapToInt(e -> e.getItem().getCount())
                .sum();

        return totalCompanionCount;
    }
}
