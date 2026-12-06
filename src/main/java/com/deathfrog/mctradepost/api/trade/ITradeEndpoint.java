package com.deathfrog.mctradepost.api.trade;

import java.util.List;
import java.util.UUID;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.minecolonies.api.crafting.ItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * A live destination that participates in the Trade Post station shipment pipeline.
 * <p>
 * Implementations own and persist their inventory, currency, reservation, and accepted-shipment state. All transaction methods must
 * be idempotent for a given transaction identifier.
 */
public interface ITradeEndpoint
{
    /**
     * Returns durable metadata used to discover this block-backed endpoint while its chunk is unloaded.
     *
     * @return immutable persistent endpoint descriptor
     */
    default TradeEndpointDescriptor getTradeEndpointDescriptor()
    {
        return new TradeEndpointDescriptor(getTradeEndpointIdentity(), getRouteStartPosition(),
            getTradeEndpointDisplayName().getString(), getTradeEndpointType());
    }

    /**
     * Returns a stable endpoint implementation type for persistence and diagnostics.
     *
     * @return endpoint type identifier
     */
    default ResourceLocation getTradeEndpointType()
    {
        return TradeEndpointDescriptor.GENERIC_TYPE;
    }

    /**
     * Returns the client-visible endpoint name. This method is called on the server thread.
     *
     * @return endpoint display name
     */
    default Component getTradeEndpointDisplayName()
    {
        GlobalPos identity = getTradeEndpointIdentity();
        return Component.literal("Trade endpoint at " + identity.dimension().location() + " "
            + identity.pos().toShortString());
    }

    /**
     * Returns an immutable snapshot of currently published import offers. This method is called on the server thread, and returned
     * values must not expose mutable endpoint-owned state. Enumeration is advisory; {@link #acceptsImport(ItemStorage, int)} remains
     * authoritative immediately before dispatch.
     *
     * @return immutable import-offer snapshot
     */
    default List<TradeEndpointImportOffer> getImportOffers()
    {
        return List.of();
    }

    /**
     * Returns an immutable advisory snapshot of stock this endpoint offers for export.
     *
     * @return immutable export-offer snapshot
     */
    default List<TradeEndpointExportOffer> getExportOffers()
    {
        return List.of();
    }

    /**
     * Authoritatively validates current source-offer terms immediately before reservation.
     *
     * @param offerId stable source offer identifier
     * @param revision expected offer revision
     * @param item exact requested item and batch quantity
     * @param price exact whole-Trade-Coin price
     * @return structured validation result
     */
    default TradeEndpointSourceResult validateExportOffer(UUID offerId, int revision, ItemStorage item, int price)
    {
        return TradeEndpointSourceResult.UNSUPPORTED;
    }

    /**
     * Authoritatively validates and reserves exact source cargo for a transaction. Implementations must persist the transaction UUID
     * and all supplied terms before returning success. An identical retry returns {@link TradeEndpointSourceResult#ALREADY_APPLIED};
     * reuse of the UUID with different terms returns {@link TradeEndpointSourceResult#INCOMPATIBLE_TRANSACTION}.
     *
     * @param transactionId stable transaction identifier
     * @param offerId stable source offer identifier
     * @param revision expected offer revision
     * @param item exact item and batch quantity
     * @param price exact whole-Trade-Coin price
     * @return structured reservation result
     */
    default TradeEndpointSourceResult reserveExportCargo(UUID transactionId, UUID offerId, int revision, ItemStorage item,
        int price)
    {
        return TradeEndpointSourceResult.UNSUPPORTED;
    }

    /**
     * Irreversibly extracts previously reserved cargo into Trade Post's persisted shipment escrow.
     *
     * @param transactionId stable transaction identifier
     * @param offerId stable source offer identifier
     * @param revision reserved offer revision
     * @param item exact reserved cargo
     * @param price exact whole-Trade-Coin price
     * @return structured commit result
     */
    default TradeEndpointSourceResult commitExportCargo(UUID transactionId, UUID offerId, int revision, ItemStorage item,
        int price)
    {
        return TradeEndpointSourceResult.UNSUPPORTED;
    }

    /**
     * Releases source cargo that has been reserved but not irreversibly extracted.
     *
     * @param transactionId stable transaction identifier
     * @param offerId stable source offer identifier
     * @param revision reserved offer revision
     * @param item exact reserved cargo
     * @param price exact whole-Trade-Coin price
     * @return structured release result
     */
    default TradeEndpointSourceResult releaseExportCargo(UUID transactionId, UUID offerId, int revision, ItemStorage item,
        int price)
    {
        return TradeEndpointSourceResult.UNSUPPORTED;
    }

    /**
     * Idempotently records that the external seller earned the settled whole-Trade-Coin value.
     *
     * @param transactionId stable transaction identifier
     * @param wholeTradeCoins settled whole-Trade-Coin value
     * @return structured settlement result
     */
    default TradeEndpointSourceResult settleExportPayment(UUID transactionId, int wholeTradeCoins)
    {
        return TradeEndpointSourceResult.UNSUPPORTED;
    }

    /**
     * Tests whether this endpoint admits a prospective native Trade Station connection. Called on the server thread before the native
     * station persists a newly discovered adapter attachment.
     *
     * @param station prospective native Trade Station identity
     * @return {@code true} to admit the connection
     */
    default boolean mayConnect(@Nonnull StationData station)
    {
        return true;
    }

    /**
     * Reports a connection lifecycle change on the server thread. Implementations must tolerate repeated notifications. Temporary
     * endpoint unload does not produce a notification.
     *
     * @param station native Trade Station identity
     * @param state connection state
     */
    default void onConnectionUpdated(@Nonnull StationData station, TradeEndpointConnectionState state)
    {
    }
    /**
     * Returns the stable persisted identity of this endpoint.
     *
     * @return immutable dimension-qualified endpoint position
     */
    @Nonnull GlobalPos getTradeEndpointIdentity();

    /**
     * Returns the physical route-search starting position.
     *
     * @return multimodal route start position
     */
    BlockPos getRouteStartPosition();

    /**
     * Reports whether this endpoint is staffed or otherwise open for trade.
     *
     * @return {@code true} when new shipments may be dispatched
     */
    boolean isOpenForTrade();

    /**
     * Tests whether the endpoint still offers an import.
     *
     * @param item offered item and quantity
     * @param price whole Trade Coin price
     * @return {@code true} when the offer remains valid
     */
    boolean acceptsImport(ItemStorage item, int price);

    /**
     * Reserves buyer funds before cargo leaves the seller. Repeated calls with the same ID must return the existing result without
     * charging twice.
     *
     * @param transactionId stable shipment transaction ID
     * @param price whole Trade Coin price
     * @return {@code true} when funds are reserved
     */
    boolean reservePayment(UUID transactionId, int price);

    /**
     * Commits a previously reserved payment. Repeated calls must have no additional effect.
     *
     * @param transactionId stable shipment transaction ID
     * @param price whole Trade Coin price
     * @return {@code true} when the reservation is committed or was already committed
     */
    boolean commitPayment(UUID transactionId, int price);

    /**
     * Releases a previously reserved payment. Repeated calls must have no additional effect.
     *
     * @param transactionId stable shipment transaction ID
     * @param price whole Trade Coin price
     */
    void releasePayment(UUID transactionId, int price);

    /**
     * Accepts delivered cargo. Repeated calls with the same ID must not insert cargo twice.
     *
     * @param shipment immutable shipment context
     * @return {@code true} when the shipment is accepted or was accepted previously
     */
    boolean acceptShipment(TradeEndpointShipment shipment);

    /**
     * Notifies the endpoint that an accepted shipment completed settlement.
     *
     * @param shipment immutable shipment context, equivalent to the context supplied during acceptance
     */
    void onShipmentDelivered(TradeEndpointShipment shipment);

    /**
     * Marks endpoint-owned state dirty after a pipeline change and refreshes attached native station views. Adapters should also call
     * this after creating, changing, closing, reserving, accepting, or settling an offer.
     */
    default void markTradesDirty()
    {
        TradeEndpointRegistry.markOffersDirty(this);
    }
}
