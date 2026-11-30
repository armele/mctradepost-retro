package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.UUID;

import javax.annotation.Nullable;

import java.util.List;

import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointImportOffer;
import com.deathfrog.mctradepost.api.util.MCTPInventoryUtils;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ExportData;
import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationImportModule;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingMarketplace;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingOutpost;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TrackPathConnection.TrackConnectionResult;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MCTPBuildingModules;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.colony.buildings.IBuilding;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

public interface ITradeCapable extends IBuilding, ITradeEndpoint
{
    /** {@inheritDoc} */
    @Override
    default Component getTradeEndpointDisplayName()
    {
        return Component.literal(getColony().getName() + (this instanceof BuildingOutpost ? ": Outpost" : ""));
    }

    /** {@inheritDoc} */
    @Override
    default List<TradeEndpointImportOffer> getImportOffers()
    {
        BuildingStationImportModule imports = getModule(MCTPBuildingModules.IMPORTS);
        return imports == null ? List.of() : imports.getImportOffers();
    }
    /**
     * Applies native post-receipt request-system behavior.
     *
     * @param itemRecieved received shipment
     */
    public void onShipmentReceived(ExportData itemRecieved);

    /**
     * Applies native post-delivery request-system behavior.
     *
     * @param itemShipped delivered shipment
     */
    public void onShipmentDelivered(ExportData itemShipped);

    /**
     * Returns the persisted native transaction ledger, when this endpoint supports it.
     *
     * @return native ledger, or {@code null} for legacy third-party implementations
     */
    default NativeTradeTransactionLedger getTradeTransactionLedger()
    {
        return null;
    }

    /** {@inheritDoc} */
    @Override
    default StationData getTradeEndpointIdentity()
    {
        return new StationData(this);
    }

    /** {@inheritDoc} */
    @Override
    default net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> getTradeEndpointDimension()
    {
        return getColony().getDimension();
    }

    /** {@inheritDoc} */
    @Override
    default BlockPos getTradeEndpointPosition()
    {
        return getPosition();
    }

    /** {@inheritDoc} */
    @Override
    default boolean isOpenForTrade()
    {
        return !getAllAssignedCitizen().isEmpty();
    }

    /**
     * Looks up a cached connection to another endpoint.
     *
     * @param endpoint destination identity
     * @return cached result, or {@code null} when it has not been checked
     */
    @Nullable TrackConnectionResult getTrackConnectionResult(StationData endpoint);

    /** {@inheritDoc} */
    @Override
    default boolean acceptsImport(ItemStorage item, int price)
    {
        if (this instanceof BuildingOutpost)
        {
            return true;
        }
        BuildingStationImportModule imports = getModule(MCTPBuildingModules.IMPORTS);
        return imports != null && imports.hasTrade(item.getItemStack().copy(), price, item.getAmount());
    }

    /** {@inheritDoc} */
    @Override
    default boolean reservePayment(UUID transactionId, int price)
    {
        NativeTradeTransactionLedger ledger = getTradeTransactionLedger();
        if (ledger != null)
        {
            return ledger.reservePayment(this, transactionId, price);
        }
        return price <= 0 || MCTPInventoryUtils.combinedInventoryRemoval(this,
            new ItemStorage(BuildingMarketplace.tradeCurrency()), price);
    }

    /** {@inheritDoc} */
    @Override
    default boolean commitPayment(UUID transactionId, int price)
    {
        NativeTradeTransactionLedger ledger = getTradeTransactionLedger();
        if (ledger != null)
        {
            return ledger.commitPayment(this, transactionId, price);
        }
        return true;
    }

    /** {@inheritDoc} */
    @Override
    default void releasePayment(UUID transactionId, int price)
    {
        NativeTradeTransactionLedger ledger = getTradeTransactionLedger();
        if (ledger != null)
        {
            ledger.releasePayment(this, transactionId, price);
            return;
        }
        if (price > 0)
        {
            MCTPInventoryUtils.insertOrDropByQuantity(this,
                new ItemStorage(BuildingMarketplace.tradeCurrency(), price));
        }
    }

    /** {@inheritDoc} */
    @Override
    default boolean acceptShipment(UUID transactionId, ItemStorage item)
    {
        NativeTradeTransactionLedger ledger = getTradeTransactionLedger();
        if (ledger != null)
        {
            return ledger.acceptShipment(this, transactionId, item);
        }
        MCTPInventoryUtils.insertOrDropByQuantity(this, item);
        return true;
    }

    /** {@inheritDoc} */
    @Override
    default void onShipmentDelivered(UUID transactionId)
    {
        NativeTradeTransactionLedger ledger = getTradeTransactionLedger();
        if (ledger != null)
        {
            ledger.complete(this, transactionId);
        }
    }
}
