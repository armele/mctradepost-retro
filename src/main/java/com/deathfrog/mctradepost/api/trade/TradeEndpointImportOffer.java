package com.deathfrog.mctradepost.api.trade;

import java.util.Objects;
import java.util.UUID;

import javax.annotation.Nullable;

import com.minecolonies.api.crafting.ItemStorage;

import net.minecraft.network.chat.Component;

/**
 * Immutable snapshot of one import batch offered by a trade endpoint.
 *
 * @param offerId stable identifier retained while the logical offer remains active
 * @param item accepted item, components, and batch amount
 * @param price total whole-Trade-Coin price for the batch
 * @param quantity requested batch quantity
 * @param revision value changed whenever material offer terms change
 * @param description optional display or diagnostic text
 */
public record TradeEndpointImportOffer(UUID offerId, ItemStorage item, int price, int quantity, int revision,
    @Nullable Component description)
{
    /** Validates and defensively copies an endpoint offer. */
    public TradeEndpointImportOffer
    {
        offerId = Objects.requireNonNull(offerId, "offerId");
        item = copy(Objects.requireNonNull(item, "item"), quantity);
        if (price < 0)
        {
            throw new IllegalArgumentException("Trade endpoint offer price must not be negative.");
        }
        if (quantity <= 0)
        {
            throw new IllegalArgumentException("Trade endpoint offer quantity must be positive.");
        }
        description = description == null ? null : description.copy();
    }

    /**
     * Returns a defensive copy of the accepted item.
     *
     * @return copied item storage
     */
    @Override
    public ItemStorage item()
    {
        return copy(item, quantity);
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

    private static ItemStorage copy(ItemStorage source, int quantity)
    {
        return new ItemStorage(source.getItemStack().copy(), quantity);
    }
}
