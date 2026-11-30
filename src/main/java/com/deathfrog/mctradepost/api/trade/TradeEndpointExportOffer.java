package com.deathfrog.mctradepost.api.trade;

import java.util.Objects;
import java.util.UUID;

import javax.annotation.Nullable;

import com.minecolonies.api.crafting.ItemStorage;

import net.minecraft.network.chat.Component;

/**
 * Immutable snapshot of stock offered for sale by an external trade endpoint.
 *
 * @param offerId stable identifier retained while the logical offer remains active
 * @param item offered item identity; its amount is not used as the available count
 * @param price total whole-Trade-Coin price for one automatically selected batch
 * @param availableItems total number of items currently available
 * @param revision value changed whenever material offer terms change
 * @param description optional display or diagnostic text
 */
public record TradeEndpointExportOffer(UUID offerId, ItemStorage item, int price, int availableItems, int revision,
    @Nullable Component description)
{
    /** Validates and defensively copies an endpoint offer. */
    public TradeEndpointExportOffer
    {
        offerId = Objects.requireNonNull(offerId, "offerId");
        item = copy(Objects.requireNonNull(item, "item"));
        if (price < 0)
        {
            throw new IllegalArgumentException("Trade endpoint offer price must not be negative.");
        }
        if (availableItems < 0)
        {
            throw new IllegalArgumentException("Trade endpoint available item count must not be negative.");
        }
        description = description == null ? null : description.copy();
    }

    /**
     * Returns a defensive copy of the offered item identity.
     *
     * @return copied item storage
     */
    @Override
    public ItemStorage item()
    {
        return copy(item);
    }

    /**
     * Returns the batch size Trade Post will attempt to purchase.
     *
     * @return the lesser of the item's maximum stack size and the available item count
     */
    public int batchSize()
    {
        return calculateBatchSize(item.getItemStack().getMaxStackSize(), availableItems);
    }

    /**
     * Calculates the bounded purchase batch without requiring access to mutable offer state.
     *
     * @param maximumStackSize item's maximum stack size
     * @param availableItems currently available item count
     * @return nonnegative purchase batch size
     */
    public static int calculateBatchSize(int maximumStackSize, int availableItems)
    {
        return Math.max(0, Math.min(maximumStackSize, availableItems));
    }

    /**
     * Returns a defensive copy of the optional description.
     *
     * @return copied description, or {@code null}
     */
    @Override
    public @Nullable Component description()
    {
        return description == null ? null : description.copy();
    }

    private static ItemStorage copy(ItemStorage source)
    {
        return new ItemStorage(source.getItemStack().copy(), source.getAmount());
    }
}
