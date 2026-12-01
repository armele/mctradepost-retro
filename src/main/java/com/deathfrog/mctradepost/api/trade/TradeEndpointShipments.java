package com.deathfrog.mctradepost.api.trade;

import java.util.Objects;
import java.util.UUID;

import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationExportModule;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ExportData;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MCTPBuildingModules;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.ITradeCapable;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.minecolonies.api.crafting.ItemStorage;

import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

/** Supported server-thread entry point for external-source shipments. */
public final class TradeEndpointShipments
{
    private TradeEndpointShipments()
    {
    }

    /**
     * Persists an external-source shipment for an attached native destination station. Reservation and dispatch are performed by the
     * normal station shipment tick so an accepted submission is recoverable across restart.
     *
     * @param source registered endpoint submitting its own offer
     * @param destinationStation attached native destination identity
     * @param offer advisory offer snapshot whose terms will be authoritatively reserved
     * @param transactionId caller-provided stable transaction identifier
     * @return structured submission result
     * @throws IllegalStateException if called off the active server thread
     */
    public static TradeEndpointShipmentResult submitExternalSourceShipment(ITradeEndpoint source,
        StationData destinationStation, TradeEndpointExportOffer offer, UUID transactionId)
    {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(destinationStation, "destinationStation");
        Objects.requireNonNull(offer, "offer");
        Objects.requireNonNull(transactionId, "transactionId");

        GlobalPos sourceIdentity = source.getTradeEndpointIdentity();
        if (sourceIdentity == null || TradeEndpointRegistry.resolve(sourceIdentity) != source)
        {
            return rejected(transactionId, "The caller does not own the registered source identity.");
        }

        StationData sourceData = StationData.forRegisteredEndpoint(sourceIdentity);
        if (sourceData == null)
        {
            return rejected(transactionId, "Null source data for source identity.");
        }

        ITradeCapable resolvedDestination = destinationStation.getStation();
        if (!(resolvedDestination instanceof BuildingStation station))
        {
            return rejected(transactionId, "The destination is not a native Trade Station.");
        }
        if (!station.hasStationAt(sourceData) || !station.shouldAttemptConnection(sourceData))
        {
            return rejected(transactionId, "The source endpoint is not attached to the destination station.");
        }
        if (!source.isOpenForTrade() || !station.isOpenForTrade())
        {
            return new TradeEndpointShipmentResult(TradeEndpointShipmentResult.Status.TEMPORARILY_UNAVAILABLE,
                transactionId, "The source or destination is not currently open for trade.");
        }
        int batchSize = offer.batchSize();
        if (batchSize <= 0)
        {
            return rejected(transactionId, "The source offer has no available items.");
        }
        ItemStorage batch = new ItemStorage(offer.item().getItemStack().copy(), batchSize);
        if (!station.acceptsImport(batch, offer.price()))
        {
            return rejected(transactionId, "The destination station has no matching configured import.");
        }

        BuildingStationExportModule exports = station.getModule(MCTPBuildingModules.EXPORTS);
        ExportData existing = exports.findTransaction(transactionId);
        if (existing != null)
        {
            @SuppressWarnings("null")
            boolean identical = existing.isExternalSourcePurchase()
                && sourceData.equals(existing.getSourceStationData())
                && offer.offerId().equals(existing.getSourceOfferId())
                && offer.revision() == existing.getSourceOfferRevision()
                && offer.price() == existing.getCost()
                && batchSize == existing.getQuantity()
                && ItemStack.isSameItemSameComponents(batch.getItemStack(), existing.getTradeItem().getItemStack());
                
            return new TradeEndpointShipmentResult(identical
                ? TradeEndpointShipmentResult.Status.ALREADY_ACCEPTED
                : TradeEndpointShipmentResult.Status.PERMANENTLY_REJECTED,
                transactionId, identical ? null : "The transaction UUID is already bound to different terms.");
        }

        exports.addExternalSourceShipment(transactionId, sourceData, offer, batch);
        station.markTradesDirty();
        return new TradeEndpointShipmentResult(TradeEndpointShipmentResult.Status.ACCEPTED, transactionId, null);
    }

    private static TradeEndpointShipmentResult rejected(UUID transactionId, String reason)
    {
        return new TradeEndpointShipmentResult(TradeEndpointShipmentResult.Status.PERMANENTLY_REJECTED,
            transactionId, reason);
    }
}
