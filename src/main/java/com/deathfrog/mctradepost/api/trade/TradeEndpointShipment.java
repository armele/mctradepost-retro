package com.deathfrog.mctradepost.api.trade;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.minecolonies.api.crafting.ItemStorage;

/**
 * Immutable contextual snapshot supplied to a trade endpoint during shipment acceptance and settlement.
 * <p>
 * The source station's dimension, position, and colony identifier describe the shipment origin. Resolving a live building or colony
 * from that identity is best-effort and is the caller's responsibility. Transport modes are ordered by first use and contain no
 * duplicates; {@link TradeTransportMode#NETHER_PORTAL} records presence rather than the number of portal crossings.
 *
 * @param transactionId stable shipment transaction identifier
 * @param sourceStation persisted originating endpoint identity
 * @param cargo delivered item and quantity
 * @param price agreed whole-Trade-Coin price
 * @param transportModes immutable transport modes and route transitions ordered by first use
 */
public record TradeEndpointShipment(UUID transactionId, @Nonnull StationData sourceStation, ItemStorage cargo, int price,
    List<TradeTransportMode> transportModes)
{
    /**
     * Creates a defensive shipment snapshot.
     *
     * @param transactionId stable shipment transaction identifier
     * @param sourceStation persisted originating endpoint identity
     * @param cargo delivered item and quantity
     * @param price agreed whole-Trade-Coin price
     * @param transportModes transport modes and route transitions ordered by first use
     * @throws NullPointerException when any reference or mode is null
     * @throws IllegalArgumentException when {@code price} is negative
     */
    public TradeEndpointShipment
    {
        Objects.requireNonNull(transactionId, "transactionId");
        Objects.requireNonNull(sourceStation, "sourceStation");
        Objects.requireNonNull(cargo, "cargo");
        Objects.requireNonNull(transportModes, "modes");
        if (price < 0)
        {
            throw new IllegalArgumentException("Shipment price cannot be negative.");
        }
        cargo = new ItemStorage(cargo.getItemStack().copy(), cargo.getAmount());
        transportModes = List.copyOf(transportModes);
    }

    /**
     * Returns a defensive copy of the delivered cargo.
     *
     * @return copied delivered item and quantity
     */
    @Override
    public ItemStorage cargo()
    {
        return new ItemStorage(cargo.getItemStack().copy(), cargo.getAmount());
    }
}
