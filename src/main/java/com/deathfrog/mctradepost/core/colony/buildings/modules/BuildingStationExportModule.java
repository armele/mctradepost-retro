package com.deathfrog.mctradepost.core.colony.buildings.modules;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import javax.annotation.Nonnull;

import org.apache.logging.log4j.util.TriConsumer;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import com.deathfrog.mctradepost.MCTPConfig;
import com.deathfrog.mctradepost.api.entity.GhostCartEntity;
import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointExportOffer;
import com.deathfrog.mctradepost.api.trade.TradeEndpointSourceResult;
import com.deathfrog.mctradepost.api.trade.TradeTransportMode;
import com.deathfrog.mctradepost.core.blocks.blockentity.MooringBayBlockEntity;
import com.deathfrog.mctradepost.api.research.MCTPResearchConstants;
import com.deathfrog.mctradepost.api.util.MCTPInventoryUtils;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.ITradeCapable;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.AirRouteConnection;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.EntityAIWorkStationMaster;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TradeRouteConnection;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IAltersRequiredItems;
import com.minecolonies.api.colony.buildings.modules.IPersistentModule;
import com.minecolonies.api.colony.buildings.modules.ITickingModule;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Utils;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_STATION;

public class BuildingStationExportModule extends AbstractBuildingModule implements IPersistentModule, ITickingModule, IAltersRequiredItems
{
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final int BASE_TICK_MOVEMENT = 10;
    private static final int RETURN_ROUTE_RETRY_DELAY = 20;

    /**
     * The import tag name.
     */
    private static final String TAG_EXPORTS = "exports";

    /**
     * The cost tag name.
     */
    private static final String TAG_COST = "cost";

    /**
     * The ship distance tag name.
     */
    private static final String TAG_SHIP_DISTANCE = "shipDistance";

    /**
     * The track distance tag name.
     */
    private static final String TAG_TRACK_DISTANCE = "trackDistance";

    /**
     * The shipment countdown tag name.
     */
    private static final String TAG_SHIPMENT_COUNTDOWN = "shipCountdown";

    private static final String TAG_REVERSE = "reverse";
    private static final String TAG_SHIPMENT_ID = "shipmentId";
    private static final String TAG_PAYMENT_RESERVED = "paymentReserved";
    private static final String TAG_SHIPMENT_ACCEPTED = "shipmentAccepted";
    private static final String TAG_PAYMENT_SETTLED = "paymentSettled";
    private static final String TAG_SETTLEMENT_PENDING = "settlementPending";
    private static final String TAG_SETTLEMENT_BLOCKED = "settlementBlocked";
    private static final String TAG_TRANSACTION_ID = "transactionId";
    private static final String TAG_CANCELLATION_PENDING = "cancellationPending";
    private static final String TAG_LEGACY_PAYMENT_DEBITED = "legacyPaymentDebited";
    private static final String TAG_SOURCE_STATION = "sourceStation";
    private static final String TAG_RETURN_STATE = "returnState";
    private static final String TAG_LAUNCH_DELAY = "launchDelay";
    private static final String TAG_GAS_CHARGED = "gasCharged";
    private static final String TAG_RETURN_WAIT_REASON = "returnWaitReason";
    private static final String TAG_SHIPMENT_KIND = "shipmentKind";
    private static final String TAG_SOURCE_OFFER_ID = "sourceOfferId";
    private static final String TAG_SOURCE_OFFER_REVISION = "sourceOfferRevision";
    private static final String TAG_SOURCE_CARGO_RESERVED = "sourceCargoReserved";
    private static final String TAG_SOURCE_CARGO_COMMITTED = "sourceCargoCommitted";
    private static final String TAG_SELLER_PAYMENT_NOTIFIED = "sellerPaymentNotified";
    private static final String TAG_TRANSPORT_MODES = "transportModes";

    /**
     * Tag for the last day this export was shipped.
     */
    private static final String TAG_LAST_SHIP_DAY = "lastShipDay";

    /**
     * Tag for the request token
     */
    private static final String TAG_REQUEST_TOKEN = "requestToken";

    /**
     * Tag for the flag of insufficient funds
     */
    private static final String TAG_NSF = "nsf";

    /**
     * The list of exports configured.
     */
    // protected final List<ExportData> exportList = new ArrayList<>();
    protected final Set<ExportData> exportList = ConcurrentHashMap.newKeySet();

    /**
     * Deserializes the NBT data for the trade list, restoring its state from the
     * provided CompoundTag.
     *
     * @param provider The holder lookup provider for item and block references.
     * @param compound The CompoundTag containing the serialized state of the
     *                 trade list.
     */
    @SuppressWarnings("null")
    @Override
    public void deserializeNBT(@NotNull final HolderLookup.Provider provider, final CompoundTag compound)
    {
        exportList.clear();
        final ListTag exportListTag = compound.getList(TAG_EXPORTS, Tag.TAG_COMPOUND);
        for (int i = 0; i < exportListTag.size(); i++)
        {
            final CompoundTag compoundNBT = exportListTag.getCompound(i);
            StationData station = null;
            if (compoundNBT.contains("exportStation")) 
            {
                station = StationData.fromNBT(compoundNBT.getCompound("exportStation"));
            }

            CompoundTag storedItem = compoundNBT.getCompound(NbtTagConstants.STACK);

            ItemStack itemStack = ItemStack.parseOptional(NullnessBridge.assumeNonnull(provider), NullnessBridge.assumeNonnull(storedItem));
            int quantity = compoundNBT.contains(ExportData.TAG_QUANTITY)
                ? compoundNBT.getInt(ExportData.TAG_QUANTITY)
                : itemStack.getCount();
            ItemStorage itemStorage = new ItemStorage(itemStack, quantity);
            int cost = compoundNBT.getInt(TAG_COST);
            int shipDistance = compoundNBT.getInt(TAG_SHIP_DISTANCE);
            int routeDistance = compoundNBT.getInt(TAG_TRACK_DISTANCE);
            int lastShipDay = compoundNBT.getInt(TAG_LAST_SHIP_DAY);
            int shipmentCountdown = compoundNBT.getInt(TAG_SHIPMENT_COUNTDOWN);
            boolean nsf = compoundNBT.getBoolean(TAG_NSF);
            boolean reverse = compoundNBT.getBoolean(TAG_REVERSE);
            IToken<?> requestToken = null;
            UUID shipmentId = compoundNBT.hasUUID(TAG_SHIPMENT_ID) ? compoundNBT.getUUID(TAG_SHIPMENT_ID) : UUID.randomUUID();
            StationData sourceStation = compoundNBT.contains(TAG_SOURCE_STATION)
                ? StationData.fromNBT(compoundNBT.getCompound(TAG_SOURCE_STATION)) : null;
            if (sourceStation == null && !reverse)
            {
                // Older ordinary exports always originated at their queue-owning station. Preserve that behavior across migration.
                sourceStation = new StationData((ITradeCapable) building);
            }

            if (compoundNBT.contains(TAG_REQUEST_TOKEN))
            {
                requestToken = StandardFactoryController.getInstance().deserializeTag(provider,
                    compoundNBT.getCompound(TAG_REQUEST_TOKEN));
            }
            else if (exportListTag.size() == 1 && compound.contains(TAG_REQUEST_TOKEN))
            {
                requestToken = StandardFactoryController.getInstance().deserializeTag(provider,
                    compound.getCompound(TAG_REQUEST_TOKEN));
            }


            if (station != null)
            {
                ExportData exportData = new ExportData(shipmentId, sourceStation, station, itemStorage, cost, reverse);
                exportData.setRouteDistance(routeDistance);
                exportData.setLastShipDay(lastShipDay);
                exportData.setShipDistance(shipDistance);
                exportData.setInsufficientFunds(nsf);
                exportData.setShipmentCountdown(shipmentCountdown);
                exportData.setRequestToken(requestToken);
                exportData.setTransactionId(compoundNBT.hasUUID(TAG_TRANSACTION_ID)
                    ? compoundNBT.getUUID(TAG_TRANSACTION_ID) : shipmentId);
                exportData.setPaymentReserved(compoundNBT.getBoolean(TAG_PAYMENT_RESERVED));
                exportData.setShipmentAccepted(compoundNBT.getBoolean(TAG_SHIPMENT_ACCEPTED));
                exportData.setPaymentSettled(compoundNBT.getBoolean(TAG_PAYMENT_SETTLED));
                exportData.setSettlementPending(compoundNBT.getBoolean(TAG_SETTLEMENT_PENDING));
                exportData.setSettlementBlocked(compoundNBT.getBoolean(TAG_SETTLEMENT_BLOCKED));
                exportData.setCancellationPending(compoundNBT.getBoolean(TAG_CANCELLATION_PENDING));
                exportData.setLegacyPaymentDebited(compoundNBT.getBoolean(TAG_LEGACY_PAYMENT_DEBITED)
                    || (!compoundNBT.contains(TAG_TRANSACTION_ID) && shipDistance >= 0 && !reverse));
                ExportData.ShipmentKind defaultKind = reverse ? ExportData.ShipmentKind.OUTPOST_RETURN
                    : ExportData.ShipmentKind.NATIVE_EXPORT;
                if (compoundNBT.contains(TAG_SHIPMENT_KIND))
                {
                    try
                    {
                        exportData.setShipmentKind(ExportData.ShipmentKind.valueOf(compoundNBT.getString(TAG_SHIPMENT_KIND)));
                    }
                    catch (IllegalArgumentException ignored)
                    {
                        exportData.setShipmentKind(defaultKind);
                    }
                }
                else
                {
                    exportData.setShipmentKind(defaultKind);
                }
                exportData.setSourceOfferId(compoundNBT.hasUUID(TAG_SOURCE_OFFER_ID)
                    ? compoundNBT.getUUID(TAG_SOURCE_OFFER_ID) : null);
                exportData.setSourceOfferRevision(compoundNBT.getInt(TAG_SOURCE_OFFER_REVISION));
                exportData.setSourceCargoReserved(compoundNBT.getBoolean(TAG_SOURCE_CARGO_RESERVED));
                exportData.setSourceCargoCommitted(compoundNBT.getBoolean(TAG_SOURCE_CARGO_COMMITTED));
                exportData.setSellerPaymentNotified(compoundNBT.getBoolean(TAG_SELLER_PAYMENT_NOTIFIED));
                List<TradeTransportMode> transportModes = new ArrayList<>();
                ListTag transportModeTags = compoundNBT.getList(TAG_TRANSPORT_MODES, Tag.TAG_STRING);
                for (int modeIndex = 0; modeIndex < transportModeTags.size(); modeIndex++)
                {
                    try
                    {
                        TradeTransportMode mode = TradeTransportMode.valueOf(transportModeTags.getString(modeIndex));
                        if (!transportModes.contains(mode))
                        {
                            transportModes.add(mode);
                        }
                    }
                    catch (IllegalArgumentException exception)
                    {
                        LOGGER.warn("Unknown transport mode '{}' for shipment {}; ignoring it.",
                            transportModeTags.getString(modeIndex), shipmentId);
                    }
                }
                exportData.setTransportModes(transportModes);
                if (reverse || exportData.isExternalSourcePurchase())
                {
                    exportData.setGasCharged(compoundNBT.getBoolean(TAG_GAS_CHARGED));
                }
                if (reverse)
                {
                    ExportData.ReturnShipmentState state = shipDistance >= 0
                        ? ExportData.ReturnShipmentState.IN_TRANSIT : ExportData.ReturnShipmentState.READY;
                    if (compoundNBT.contains(TAG_RETURN_STATE))
                    {
                        try
                        {
                            state = ExportData.ReturnShipmentState.valueOf(compoundNBT.getString(TAG_RETURN_STATE));
                        }
                        catch (IllegalArgumentException exception)
                        {
                            LOGGER.warn("Unknown return shipment state '{}' for shipment {}; using {}.",
                                compoundNBT.getString(TAG_RETURN_STATE), shipmentId, state);
                        }
                    }
                    exportData.setReturnShipmentState(state);
                    exportData.setLaunchDelay(compoundNBT.getInt(TAG_LAUNCH_DELAY));
                    if (compoundNBT.contains(TAG_RETURN_WAIT_REASON))
                    {
                        try
                        {
                            exportData.setReturnWaitReason(ExportData.ReturnWaitReason.valueOf(
                                compoundNBT.getString(TAG_RETURN_WAIT_REASON)));
                        }
                        catch (IllegalArgumentException exception)
                        {
                            LOGGER.warn("Unknown return wait reason '{}' for shipment {}; clearing it.",
                                compoundNBT.getString(TAG_RETURN_WAIT_REASON), shipmentId);
                        }
                    }
                }
                exportList.add(exportData);
            }
        }
    }

    /**
     * Serializes the NBT data for the trade list, storing its state in the
     * provided CompoundTag.
     *
     * @param provider The holder lookup provider for item and block references.
     * @param compound The CompoundTag containing the serialized state of the
     *                 trade list.
     */
    @SuppressWarnings("null")
    @Override
    public void serializeNBT(@NotNull final HolderLookup.Provider provider, CompoundTag compound)
    {
        // Remove the pre-per-export token location so stale saves cannot re-associate it with a later single export.
        compound.remove(TAG_REQUEST_TOKEN);
        @NotNull final ListTag exportListTag = new ListTag();
        for (ExportData exportData : exportList)
        {
            final CompoundTag compoundNBT = new CompoundTag();

            if (exportData.getDestinationStationData().getBuildingPosition() == null || BlockPos.ZERO.equals(exportData.getDestinationStationData().getBuildingPosition()))
            {
                continue;
            }

            compoundNBT.put("exportStation", exportData.getDestinationStationData().toNBT());
            Tag storedItem = exportData.getTradeItem().getItemStack().saveOptional(NullnessBridge.assumeNonnull(provider));

            if (storedItem != null)
            {
                compoundNBT.put(NbtTagConstants.STACK, storedItem);
            }

            compoundNBT.putInt(TAG_COST, exportData.getCost());
            compoundNBT.putInt(ExportData.TAG_QUANTITY, exportData.getQuantity());
            compoundNBT.putInt(TAG_SHIP_DISTANCE, exportData.getShipDistance());
            compoundNBT.putInt(TAG_TRACK_DISTANCE, exportData.getRouteDistance());
            compoundNBT.putInt(TAG_LAST_SHIP_DAY, exportData.getLastShipDay());
            compoundNBT.putBoolean(TAG_NSF, exportData.isInsufficientFunds());
            compoundNBT.putInt(TAG_SHIPMENT_COUNTDOWN, exportData.getShipmentCountdown());
            compoundNBT.putBoolean(TAG_REVERSE, exportData.isReverse());
            compoundNBT.putUUID(TAG_SHIPMENT_ID, exportData.getShipmentId());
            compoundNBT.putUUID(TAG_TRANSACTION_ID, exportData.getTransactionId());
            compoundNBT.putBoolean(TAG_PAYMENT_RESERVED, exportData.isPaymentReserved());
            compoundNBT.putBoolean(TAG_SHIPMENT_ACCEPTED, exportData.isShipmentAccepted());
            compoundNBT.putBoolean(TAG_PAYMENT_SETTLED, exportData.isPaymentSettled());
            compoundNBT.putBoolean(TAG_SETTLEMENT_PENDING, exportData.isSettlementPending());
            compoundNBT.putBoolean(TAG_SETTLEMENT_BLOCKED, exportData.isSettlementBlocked());
            compoundNBT.putBoolean(TAG_CANCELLATION_PENDING, exportData.isCancellationPending());
            compoundNBT.putBoolean(TAG_LEGACY_PAYMENT_DEBITED, exportData.isLegacyPaymentDebited());
            compoundNBT.putString(TAG_SHIPMENT_KIND, exportData.getShipmentKind().name());
            if (exportData.getSourceOfferId() != null)
            {
                compoundNBT.putUUID(TAG_SOURCE_OFFER_ID, exportData.getSourceOfferId());
            }
            compoundNBT.putInt(TAG_SOURCE_OFFER_REVISION, exportData.getSourceOfferRevision());
            compoundNBT.putBoolean(TAG_SOURCE_CARGO_RESERVED, exportData.isSourceCargoReserved());
            compoundNBT.putBoolean(TAG_SOURCE_CARGO_COMMITTED, exportData.isSourceCargoCommitted());
            compoundNBT.putBoolean(TAG_SELLER_PAYMENT_NOTIFIED, exportData.isSellerPaymentNotified());
            ListTag transportModes = new ListTag();
            for (TradeTransportMode mode : exportData.getTransportModes())
            {
                transportModes.add(StringTag.valueOf(mode.name()));
            }
            compoundNBT.put(TAG_TRANSPORT_MODES, transportModes);

            if (exportData.getSourceStationData() != null)
            {
                compoundNBT.put(TAG_SOURCE_STATION, exportData.getSourceStationData().toNBT());
            }
            if (exportData.isExternalSourcePurchase())
            {
                compoundNBT.putBoolean(TAG_GAS_CHARGED, exportData.isGasCharged());
            }
            if (exportData.isReverse() && exportData.getReturnShipmentState() != null)
            {
                compoundNBT.putString(TAG_RETURN_STATE, exportData.getReturnShipmentState().name());
                compoundNBT.putInt(TAG_LAUNCH_DELAY, exportData.getLaunchDelay());
                compoundNBT.putBoolean(TAG_GAS_CHARGED, exportData.isGasCharged());
                compoundNBT.putString(TAG_RETURN_WAIT_REASON, exportData.getReturnWaitReason().name());
            }

            if (exportData.getRequestToken() != null)
            {
                CompoundTag outpostToken = StandardFactoryController.getInstance().serializeTag(provider, exportData.getRequestToken());

                if (outpostToken != null)
                {
                    compoundNBT.put(TAG_REQUEST_TOKEN, outpostToken);
                }
            }

            exportListTag.add(compoundNBT);
        }
        compound.put(TAG_EXPORTS, exportListTag);
    }

    /**
     * Serializes the trade list to the given RegistryFriendlyByteBuf for
     * transmission to the client. 
     *
     * @param buf the buffer to serialize the trade list to.
     */
    @Override
    public void serializeToView(@NotNull final RegistryFriendlyByteBuf buf)
    {
        buf.writeInt(exportCount());
        for (ExportData exportData : exportList)
        {
            if (exportData.isCancellationPending() || exportData.isExternalSourcePurchase())
            {
                continue;
            }
            buf.writeNbt(exportData.getDestinationStationData().toNBT());
            Utils.serializeCodecMess(buf, exportData.getTradeItem().getItemStack());
            buf.writeInt(exportData.getCost());
            buf.writeInt(exportData.getQuantity());
            buf.writeInt(exportData.getShipDistance());
            buf.writeInt(exportData.getRouteDistance());
            buf.writeInt(exportData.getLastShipDay());
            buf.writeBoolean(exportData.isInsufficientFunds());
            buf.writeInt(exportData.getShipmentCountdown());
            buf.writeBoolean(exportData.isReverse());
        }
    }


    /**
     * Adds a new export to the list of configured exports for this station.
     * This will add the export to the list and mark the module as dirty.
     * 
     * @param destinationStation The station to export to.
     * @param itemStack The item to export.
     * @param cost The cost of exporting one unit of the item.
     * @param quantity The quantity of the item to export.
     * @return The newly added export data.
     */
    public ExportData addExport(@Nonnull StationData destinationStation, final ItemStorage itemToDeliver, final int cost)
    {
        return addExport((ITradeCapable) building, destinationStation, itemToDeliver, cost);
    }

    public ExportData addExport(ITradeCapable source, @Nonnull StationData destinationStation, final ItemStorage itemToDeliver, final int cost)
    {
        ExportData addedExport = new ExportData(source, destinationStation, itemToDeliver, cost);
        exportList.add(addedExport);

        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Added export {} to {}. Post-addition size: {}", 
            itemToDeliver, destinationStation.getBuildingPosition(), exportList.size()));

        markDirty();

        return addedExport;
    }

    /**
     * Adds or resolves a persisted shipment whose seller is an external endpoint.
     *
     * @param transactionId stable transaction identifier
     * @param sourceEndpoint registered external source identity
     * @param offer source offer snapshot used to establish exact terms
     * @param item exact batch cargo
     * @return the existing or newly persisted shipment
     */
    @SuppressWarnings("null")
    public ExportData addExternalSourceShipment(@Nonnull UUID transactionId, @Nonnull StationData sourceEndpoint,
        @Nonnull TradeEndpointExportOffer offer, @Nonnull ItemStorage item)
    {
        for (ExportData exportData : exportList)
        {
            if (exportData.getTransactionId().equals(transactionId))
            {
                return exportData;
            }
        }
        ExportData shipment = ExportData.externalSourcePurchase(transactionId, sourceEndpoint,
            new StationData((ITradeCapable) building), offer.offerId(), offer.revision(), item, offer.price());
        exportList.add(shipment);
        markDirty();
        return shipment;
    }

    /**
     * Finds a shipment by its stable transaction identifier.
     *
     * @param transactionId transaction identifier
     * @return matching shipment, or null
     */
    public ExportData findTransaction(UUID transactionId)
    {
        for (ExportData exportData : exportList)
        {
            if (exportData.getTransactionId().equals(transactionId))
            {
                return exportData;
            }
        }
        return null;
    }

    /**
     * Adds a new export to the list of configured exports for this station.
     * The export is set to be a 'return' export, which means it will be treated as a return shipment
     * from the "fromBuilding" to the train station.
     * 
     * This will add the export to the list and mark the module as dirty.
     * 
     * @param fromBuilding The station that the items are being returned from.
     * @param itemToDeliver The item to return.
     * @return The newly added export data.
     */
    public ExportData addReturn(ITradeCapable fromBuilding, final ItemStorage itemToDeliver)
    {
        IBuilding localBuilding = building;

        if (localBuilding == null)
        {
            throw new IllegalAccessError("Null building while attempting to add returned ExportData.");
        }

        ExportData addedExport = new ExportData(fromBuilding, new StationData((ITradeCapable)localBuilding), itemToDeliver, 0, true);
        exportList.add(addedExport);

        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Added 'return' export {} from {}. Post-addition size: {}", 
            itemToDeliver, fromBuilding.getPosition(), exportList.size()));

        markDirty();

        return addedExport;
    }

    /**
     * Recovers an escrowed return shipment to the main station and removes its queue entry.
     *
     * @param exportData return shipment to recover
     * @return true when the shipment was present and recovered
     */
    public boolean recoverReturnToMain(ExportData exportData)
    {
        if (exportData == null || !exportData.isReverse() || !exportList.contains(exportData))
        {
            return false;
        }

        MCTPInventoryUtils.insertOrDropByQuantity(building, exportData.getTradeItem());
        exportData.setReturnShipmentState(ExportData.ReturnShipmentState.DELIVERED);
        return removeExport(exportData);
    }

    /**
     * Removes a return record whose creation did not commit. The caller still owns the cargo, so this operation performs no recovery.
     *
     * @param exportData uncommitted return record
     */
    public void discardUncommittedReturn(ExportData exportData)
    {
        if (exportData != null && exportList.remove(exportData))
        {
            exportData.discardCart();
            markDirty();
        }
    }

    /**
     * Tests whether this queue contains a ready return from an endpoint waiting for the specified reason.
     *
     * @param source source outpost identity
     * @param reason wait reason to match
     * @return true when a matching return is waiting
     */
    public boolean hasWaitingReturnFrom(StationData source, ExportData.ReturnWaitReason reason)
    {
        for (ExportData exportData : exportList)
        {
            if (exportData.isReverse()
                && exportData.getReturnShipmentState() == ExportData.ReturnShipmentState.READY
                && source.equals(exportData.getSourceStationData())
                && exportData.getReturnWaitReason() == reason)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Removes the given export data from the list of configured exports for this station.
     * If the export data is found in the list, it is removed and the module is marked as dirty.
     * 
     * Escrowed return cargo is recovered to the queue-owning main station before removal unless it was already delivered.
     *
     * @param exportData the export data to remove.
     * @return true if the export data was found and removed, false otherwise.
     */
    public boolean removeExport(ExportData exportData)
    {
        if (exportData == null)
        {
            return false;
        }

        EndpointSettlementManager.cancel(exportData);

        if (exportData.isExternalSourcePurchase())
        {
            if (exportData.isSourceCargoCommitted() || exportData.isShipmentAccepted()
                || exportData.isPaymentSettled())
            {
                if (!exportData.isSellerPaymentNotified() || !exportList.remove(exportData))
                {
                    return false;
                }
                exportData.discardCart();
                markDirty();
                return true;
            }
            StationData sourceData = exportData.getSourceStationData();
            ITradeEndpoint source = sourceData == null ? null : sourceData.getEndpoint();
            if (source == null)
            {
                exportData.setCancellationPending(true);
                markDirty();
                return true;
            }
            cancelExternalSourceShipment(exportData, source);
            return !exportList.contains(exportData);
        }

        if (exportData.isShipmentAccepted() && !exportData.isPaymentSettled())
        {
            return false;
        }

        if (exportData.isPaymentReserved())
        {
            ITradeEndpoint endpoint = exportData.getDestinationStationData().getEndpoint();
            if (endpoint == null)
            {
                if (exportData.getDestinationStationData().isAdapterEndpoint())
                {
                    preparePendingCancellation(exportData);
                    return true;
                }
                recoverUndeliveredCargo(exportData);
                exportData.setPaymentReserved(false);
            }
            else
            {
                endpoint.releasePayment(exportData.getTransactionId(), exportData.getCost());
                exportData.setPaymentReserved(false);
            }
        }

        recoverUndeliveredCargo(exportData);

        if (exportData.isReverse()
            && exportData.getReturnShipmentState() != ExportData.ReturnShipmentState.DELIVERED
            && exportList.contains(exportData))
        {
            MCTPInventoryUtils.insertOrDropByQuantity(building, exportData.getTradeItem());
            exportData.setReturnShipmentState(ExportData.ReturnShipmentState.DELIVERED);
        }

        boolean removed = exportList.remove(exportData);

        if (removed)
        {
            GhostCartEntity cart = exportData.getCart();
            if (cart != null) 
            {
                cart.discard();
            }
        }

        markDirty();
        
        return removed;
    }

    /**
     * Tests whether every export targeting an endpoint can be removed without abandoning accepted cargo.
     *
     * @param endpoint destination identity
     * @return {@code true} when withdrawal is currently safe
     */
    public boolean canRemoveEndpoint(StationData endpoint)
    {
        for (ExportData exportData : exportList)
        {
            boolean targetsEndpoint = exportData.getDestinationStationData().equals(endpoint);
            boolean originatesAtEndpoint = exportData.isExternalSourcePurchase()
                && endpoint.equals(exportData.getSourceStationData());
            if (targetsEndpoint && exportData.isShipmentAccepted() && !exportData.isPaymentSettled())
            {
                return false;
            }
            if (originatesAtEndpoint && (exportData.isSourceCargoCommitted()
                || exportData.isShipmentAccepted() || exportData.isPaymentSettled())
                && !exportData.isSellerPaymentNotified())
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Removes every export targeting a permanently withdrawn endpoint using the normal cancellation path.
     *
     * @param endpoint destination identity
     * @return {@code true} when all matching exports were removed
     */
    public boolean removeEndpoint(StationData endpoint)
    {
        if (!canRemoveEndpoint(endpoint))
        {
            return false;
        }
        Set<ExportData> matching = ConcurrentHashMap.newKeySet();
        for (ExportData exportData : exportList)
        {
            if (exportData.getDestinationStationData().equals(endpoint)
                || (exportData.isExternalSourcePurchase() && endpoint.equals(exportData.getSourceStationData())))
            {
                matching.add(exportData);
            }
        }
        boolean removed = true;
        for (ExportData exportData : matching)
        {
            removed = removeExport(exportData) && removed;
        }
        return removed;
    }

    /**
     * Converts an offline adapter export into a hidden cancellation tombstone.
     *
     * @param exportData export awaiting adapter payment release
     */
    private void preparePendingCancellation(ExportData exportData)
    {
        recoverUndeliveredCargo(exportData);
        exportData.setCancellationPending(true);
        exportData.setShipDistance(-1);
        exportData.discardCart();
        markDirty();
    }

    /**
     * Converts an unresolved reserved export into a hidden cancellation tombstone.
     *
     * @param exportData export awaiting endpoint recovery and payment release
     */
    public void deferCancellation(ExportData exportData)
    {
        if (exportData != null && exportList.contains(exportData))
        {
            preparePendingCancellation(exportData);
        }
    }

    /**
     * Returns cargo that left the seller but was never accepted by its destination.
     *
     * @param exportData export being cancelled
     */
    private void recoverUndeliveredCargo(ExportData exportData)
    {
        if (!exportData.isReverse() && exportData.getShipDistance() >= 0 && !exportData.isShipmentAccepted())
        {
            MCTPInventoryUtils.insertOrDropByQuantity(building, exportData.getTradeItem());
            exportData.setShipDistance(-1);
        }
    }


    /**
     * Removes a trade associated with the given ItemStack from the trade list.
     *
     * @param itemStack The ItemStack representing the trade to be removed.
     */
    public boolean removeExport(StationData station, final ItemStack itemStack)
    {
        int removalCount = 0;

        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Removing export {} from {}. Pre-removal size: {}", itemStack, station.getBuildingPosition(), exportList.size()));

        // exportList.removeIf(exportData -> exportData.getDestinationStationData().equals(station) && exportData.getTradeItem().getItemStack().is(itemStack.getItem()));

        for (ExportData exportData : exportList) 
        {
            Item item = itemStack.getItem();

            if (item == null) continue;

            if (exportData.getDestinationStationData().equals(station) && exportData.getTradeItem().getItemStack().is(item)) 
            {
                boolean removed = removeExport(exportData);

                if (removed) 
                {
                    removalCount += 1;
                }
            }
        }

        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Removing export {} from {}. Post-removal size: {}", itemStack, station.getBuildingPosition(), exportList.size()));

        markDirty();

        return removalCount > 0;
    }

    /**
     * Retrieves the number of configured exports in this module.
     * 
     * @return the count of configured exports.
     */
    public int exportCount() 
    {
        int count = 0;
        for (ExportData exportData : exportList)
        {
            if (!exportData.isCancellationPending() && !exportData.isExternalSourcePurchase())
            {
                count++;
            }
        }
        return count;
    }

    /**
     * Retrieves the list of configured exports in this module.
     * 
     * @return the list of configured exports.
     */
    public Set<ExportData> getExports() 
    {
        Set<ExportData> activeExports = ConcurrentHashMap.newKeySet();
        for (ExportData exportData : exportList)
        {
            if (!exportData.isCancellationPending() && !exportData.isExternalSourcePurchase())
            {
                activeExports.add(exportData);
            }
        }
        return activeExports;
    }

    /**
     * Clears the list of configured exports in this module.
     * This method also marks the module as dirty, which will cause the module to be saved to disk
     * and will also cause the module to be re-loaded from disk next time it is accessed.
     */
    public void clearExports() 
    {
        Set<ExportData> exportsToRemove = ConcurrentHashMap.newKeySet();
        exportsToRemove.addAll(exportList);
        for (ExportData exportData : exportsToRemove)
        {
            removeExport(exportData);
        }
        markDirty();
    }

    /**
     * Called every tick that the colony updates. This method iterates through the list of
     * exports, incrementing the ship distance for each export that has a non-negative ship distance.
     *
     * @param colony the colony that this building module is a part of
     */
    @Override
    public void onColonyTick(@NotNull IColony colony) 
    { 
        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {} - examining {} exports.", colony.getID(), exportList.size()));

        matchExternalSourceOffers(colony.getDay());

        for (ExportData exportData : exportList) 
        {
            if (exportData.isCancellationPending())
            {
                completePendingCancellation(exportData);
                continue;
            }
            if (exportData.isExternalSourcePurchase() && exportData.getShipDistance() < 0)
            {
                processExternalSourceShipment(exportData);
                if (exportData.getShipDistance() < 0)
                {
                    continue;
                }
            }
            if (exportData.isReverse() && exportData.getReturnShipmentState() == ExportData.ReturnShipmentState.READY)
            {
                dispatchReturnShipment(exportData);
                continue;
            }

            int shipDistance = exportData.getShipDistance();
            if (shipDistance >= 0)
            { 
                // Check for completion before the next move.
                if (shipDistance >= exportData.getRouteDistance())
                {
                    BuildingStation station = (BuildingStation) building;

                    if (station == null) continue;

                    StationData endpointData = exportData.isExternalSourcePurchase()
                        ? exportData.getSourceStationData() : exportData.getDestinationStationData();
                    if (endpointData != null && endpointData.isAdapterEndpoint())
                    {
                        if (!exportData.isSettlementPending())
                        {
                            exportData.setSettlementPending(true);
                            exportData.discardCart();
                            markDirty();
                        }
                        EndpointSettlementManager.waitFor(station, exportData, endpointData);
                    }
                    else
                    {
                        station.completeExport(exportData);
                    }
                    continue;
                }

                exportData.spawnCartForTrade();

                markDirty();

                double tradeSpeedBonus = building.getColony().getResearchManager().getResearchEffects().getEffectStrength(MCTPResearchConstants.TRADESPEED);  
                int nextDistance = (building.getBuildingLevel() * MCTPConfig.baseTradeSpeed.get()) + BASE_TICK_MOVEMENT;

                if (tradeSpeedBonus > 0)
                {
                    nextDistance = (int)(nextDistance * tradeSpeedBonus);
                }

                shipDistance = exportData.advanceShipDistance(nextDistance);

                exportData.setShipDistance(shipDistance);

                TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {} - Shipment in transit of {} {} for {} at {} of {}", colony.getID(), exportData.getQuantity(),  exportData.getTradeItem().getItem(), exportData.getCost(), exportData.getShipDistance(), exportData.getRouteDistance()));
            }
            else
            {
                TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {} - Export of {} {} for {} not shipping.", colony.getID(), exportData.getQuantity(), exportData.getTradeItem().getItemStack().getHoverName(), exportData.getCost()));
            }
        }
    }

    @SuppressWarnings("null")
    private void matchExternalSourceOffers(int currentDay)
    {
        BuildingStation station = (BuildingStation) building;
        BuildingStationImportModule imports = station.getModule(MCTPBuildingModules.IMPORTS);
        if (imports == null)
        {
            return;
        }
        for (StationData sourceData : station.getStations().values())
        {
            if (!sourceData.isAdapterEndpoint() || !station.shouldAttemptConnection(sourceData))
            {
                continue;
            }

            ITradeEndpoint endpoint = sourceData.getEndpoint();
            if (endpoint == null || !endpoint.isOpenForTrade())
            {
                continue;
            }
            
            for (TradeEndpointExportOffer offer : endpoint.getExportOffers())
            {
                if (hasActiveExternalSourceShipment(sourceData, offer.offerId(), currentDay))
                {
                    continue;
                }
                int batchSize = offer.batchSize();
                if (batchSize <= 0)
                {
                    continue;
                }
                ItemStorage batch = new ItemStorage(offer.item().getItemStack().copy(), batchSize);
                if (imports.hasTrade(batch.getItemStack().copy(), offer.price(), batchSize))
                {
                    addExternalSourceShipment(automaticTransactionId(station, sourceData, offer.offerId(), currentDay),
                        sourceData, offer, batch);
                }
            }
        }
    }

    private static UUID automaticTransactionId(BuildingStation station, StationData source, UUID offerId, int currentDay)
    {
        String key = station.getColony().getDimension().location() + ":" + station.getColony().getID() + ":"
            + station.getPosition().asLong() + ":" + source.getDimension().location() + ":" + source.getColonyId() + ":"
            + source.getBuildingPosition().asLong() + ":" + offerId + ":" + currentDay;
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private boolean hasActiveExternalSourceShipment(StationData source, UUID offerId, int currentDay)
    {
        for (ExportData exportData : exportList)
        {
            if (exportData.isExternalSourcePurchase() && source.equals(exportData.getSourceStationData())
                && offerId.equals(exportData.getSourceOfferId())
                && (!exportData.isPaymentSettled() || exportData.getLastShipDay() == currentDay))
            {
                return true;
            }
        }
        return false;
    }

    private void processExternalSourceShipment(ExportData shipment)
    {
        if (shipment.isPaymentSettled() || shipment.getShipDistance() >= 0)
        {
            return;
        }
        StationData sourceData = shipment.getSourceStationData();
        UUID offerId = shipment.getSourceOfferId();
        if (sourceData == null || offerId == null)
        {
            exportList.remove(shipment);
            markDirty();
            return;
        }
        ITradeEndpoint source = sourceData.getEndpoint();
        BuildingStation station = (BuildingStation) building;
        RouteConnectionResult connection = station.getRouteConnectionResult(sourceData);
        if (source == null || !source.isOpenForTrade() || connection == null || !connection.isConnected())
        {
            return;
        }

        if (!AirRouteConnection.canLaunchExternal(station, connection.getRoute(), true))
        {
            return;
        }

        net.minecraft.server.level.ServerLevel serverLevel =
            (net.minecraft.server.level.ServerLevel) station.getColony().getWorld();
        int gasCost = roundTripGasCost(AirRouteConnection.liftingGasCost(connection.getRoute()));
        MooringBayBlockEntity fundingBay = AirRouteConnection.departureBay(serverLevel, connection.getRoute());
        if (!shipment.isGasCharged() && gasCost > 0
            && (fundingBay == null || fundingBay.drainGas(gasCost, true) < gasCost))
        {
            return;
        }

        if (!shipment.isSourceCargoReserved())
        {
            TradeEndpointSourceResult validation = source.validateExportOffer(offerId,
                shipment.getSourceOfferRevision(), shipment.getTradeItem(), shipment.getCost());
            if (!validation.isSuccessful())
            {
                if (!validation.isRetryable())
                {
                    exportList.remove(shipment);
                    markDirty();
                }
                return;
            }
            TradeEndpointSourceResult result = source.reserveExportCargo(shipment.getTransactionId(), offerId,
                shipment.getSourceOfferRevision(), shipment.getTradeItem(), shipment.getCost());
            if (!result.isSuccessful())
            {
                if (!result.isRetryable())
                {
                    exportList.remove(shipment);
                    markDirty();
                }
                return;
            }
            shipment.setSourceCargoReserved(true);
            markDirty();
        }

        if (!shipment.isPaymentReserved())
        {
            if (!station.reservePayment(shipment.getTransactionId(), shipment.getCost()))
            {
                if (!shipment.isInsufficientFunds())
                {
                    station.addPaymentRequest(shipment.getCost());
                }
                shipment.setInsufficientFunds(true);
                markDirty();
                return;
            }
            shipment.setInsufficientFunds(false);
            shipment.setPaymentReserved(true);
            markDirty();
        }

        if (!shipment.isSourceCargoCommitted())
        {
            TradeEndpointSourceResult result = source.commitExportCargo(shipment.getTransactionId(), offerId,
                shipment.getSourceOfferRevision(), shipment.getTradeItem(), shipment.getCost());
            if (!result.isSuccessful())
            {
                if (!result.isRetryable())
                {
                    cancelExternalSourceShipment(shipment, source);
                }
                return;
            }
            shipment.setSourceCargoCommitted(true);
            markDirty();
        }

        if (!shipment.isGasCharged() && gasCost > 0)
        {
            int gasDebited = fundingBay == null ? 0 : fundingBay.drainGas(gasCost, false);
            if (gasDebited < gasCost)
            {
                return;
            }
            station.getModule(BuildingModules.STATS_MODULE)
                .incrementBy(EntityAIWorkStationMaster.LIFTING_GAS_USED, gasDebited);
            shipment.setGasCharged(true);
            markDirty();
        }

        shipment.snapshotTransportModes(connection.getRoute());
        shipment.setRouteDistance(connection.getRouteDistance());
        shipment.setShipDistance(0);
        shipment.setLastShipDay(station.getColony().getDay());
        shipment.spawnCartForTrade(connection.getRoute());
        markDirty();
    }

    private void cancelExternalSourceShipment(ExportData shipment, ITradeEndpoint source)
    {
        if (shipment.isSourceCargoReserved() && !shipment.isSourceCargoCommitted())
        {
            TradeEndpointSourceResult release = source.releaseExportCargo(shipment.getTransactionId(),
                shipment.getSourceOfferId(), shipment.getSourceOfferRevision(), shipment.getTradeItem(), shipment.getCost());
            if (!release.isSuccessful())
            {
                shipment.setCancellationPending(true);
                markDirty();
                return;
            }
            shipment.setSourceCargoReserved(false);
        }
        if (shipment.isPaymentReserved())
        {
            ((BuildingStation) building).releasePayment(shipment.getTransactionId(), shipment.getCost());
            shipment.setPaymentReserved(false);
        }
        exportList.remove(shipment);
        markDirty();
    }

    /**
     * Releases an offline adapter reservation after the endpoint registers again.
     *
     * @param exportData hidden cancellation tombstone
     */
    private void completePendingCancellation(ExportData exportData)
    {
        if (exportData.isExternalSourcePurchase())
        {
            StationData sourceData = exportData.getSourceStationData();
            ITradeEndpoint source = sourceData == null ? null : sourceData.getEndpoint();
            if (source == null)
            {
                return;
            }
            cancelExternalSourceShipment(exportData, source);
            return;
        }
        ITradeEndpoint endpoint = exportData.getDestinationStationData().getEndpoint();
        if (endpoint == null)
        {
            return;
        }
        if (exportData.isLegacyPaymentDebited() && endpoint instanceof ITradeCapable nativeEndpoint
            && nativeEndpoint.getTradeTransactionLedger() != null)
        {
            nativeEndpoint.getTradeTransactionLedger().adoptLegacyReservation(nativeEndpoint,
                exportData.getTransactionId(), exportData.getCost());
            exportData.setPaymentReserved(true);
            exportData.setLegacyPaymentDebited(false);
        }
        if (exportData.isPaymentReserved())
        {
            endpoint.releasePayment(exportData.getTransactionId(), exportData.getCost());
            exportData.setPaymentReserved(false);
        }
        exportData.setCancellationPending(false);
        exportList.remove(exportData);
        markDirty();
    }

    /**
     * Attempts to launch an escrowed outpost return using the main station's cached forward route and Lifting Gas.
     * Ordinary station exports never enter this method.
     *
     * @param exportData ready return shipment
     */
    private void dispatchReturnShipment(ExportData exportData)
    {
        if (exportData.getLaunchDelay() > 0)
        {
            exportData.decrementLaunchDelay();
            markDirty();
            return;
        }

        StationData sourceData = exportData.getSourceStationData();
        ITradeCapable source = exportData.getSourceStation();
        if (sourceData == null || source == null)
        {
            LOGGER.warn("Recovering return shipment {} to the main station because its source is unavailable.",
                exportData.getShipmentId());
            recoverReturnToMain(exportData);
            return;
        }

        BuildingStation owner = (BuildingStation) building;
        RouteConnectionResult connection = owner.getRouteConnectionResult(sourceData);
        if (connection == null || !connection.isConnected())
        {
            connection = TradeRouteConnection.findRoute(owner, sourceData, true);
            if (connection != null)
            {
                owner.putRouteConnectionResult(sourceData, connection);
            }
            if (connection == null || !connection.isConnected())
            {
                exportData.setReturnWaitReason(ExportData.ReturnWaitReason.ROUTE_UNAVAILABLE);
                exportData.setLaunchDelay(RETURN_ROUTE_RETRY_DELAY);
                markDirty();
                return;
            }
        }

        net.minecraft.server.level.ServerLevel serverLevel =
            (net.minecraft.server.level.ServerLevel) building.getColony().getWorld();
        boolean routeValid = TradeRouteConnection.validateExistingRoute(serverLevel.getServer(), connection);
        if (!routeValid)
        {
            RouteConnectionResult replacement = TradeRouteConnection.findRoute(owner, sourceData, true);
            if (replacement != null)
            {
                owner.putRouteConnectionResult(sourceData, replacement);
            }
            if (replacement == null || !replacement.isConnected())
            {
                exportData.setReturnWaitReason(ExportData.ReturnWaitReason.ROUTE_UNAVAILABLE);
                exportData.setLaunchDelay(RETURN_ROUTE_RETRY_DELAY);
            }
            markDirty();
            return;
        }

        if (!AirRouteConnection.canLaunch(owner, source, connection.getRoute()))
        {
            exportData.setReturnWaitReason(ExportData.ReturnWaitReason.AIR_ROUTE_UNAVAILABLE);
            markDirty();
            return;
        }

        int roundTripGasCost = roundTripGasCost(AirRouteConnection.liftingGasCost(connection.getRoute()));
        MooringBayBlockEntity departureBay = AirRouteConnection.departureBay(
            serverLevel, connection.getRoute());

        if (roundTripGasCost > 0 && (departureBay == null || departureBay.drainGas(roundTripGasCost, true) < roundTripGasCost))
        {
            exportData.setReturnWaitReason(ExportData.ReturnWaitReason.INSUFFICIENT_GAS);
            markDirty();
            return;
        }

        int gasDebited = roundTripGasCost > 0 && departureBay != null ? departureBay.drainGas(roundTripGasCost, false) : 0;
        if (gasDebited < roundTripGasCost)
        {
            exportData.setReturnWaitReason(ExportData.ReturnWaitReason.INSUFFICIENT_GAS);
            markDirty();
            return;
        }

        if (gasDebited > 0)
        {
            building.getModule(BuildingModules.STATS_MODULE)
                .incrementBy(EntityAIWorkStationMaster.LIFTING_GAS_USED, gasDebited);
        }

        exportData.setGasCharged(true);
        exportData.setReturnWaitReason(ExportData.ReturnWaitReason.NONE);
        exportData.setRouteDistance(connection.getRouteDistance());
        exportData.setShipDistance(0);
        exportData.setReturnShipmentState(ExportData.ReturnShipmentState.IN_TRANSIT);
        exportData.setLastShipDay(building.getColony().getDay());
        markDirty();
    }

    /** Calculates the main-funded outbound-and-return gas debit with overflow protection. */
    static int roundTripGasCost(int oneWayGasCost)
    {
        return oneWayGasCost > Integer.MAX_VALUE / 2 ? Integer.MAX_VALUE : oneWayGasCost * 2;
    }

    /**
     * Modifies the items to be kept in the inventory. This method is called when the inventory is about to be cleared.
     * Any items expected to be exported are added to the list of items to be kept.
     * @param consumer The consumer to call for each item in the inventory.
     */
    @Override
    public void alterItemsToBeKept(final TriConsumer<Predicate<ItemStack>, Integer, Boolean> consumer)
    {
        if(!exportList.isEmpty())
        {
            for(ExportData data : exportList)
            {
                if (data.isReverse())
                {
                    continue;
                }

                ItemStorage item = data.getTradeItem();
                int quantity = data.getQuantity();
                consumer.accept(stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, item.getItemStack(), false, true), quantity, false);
            }
        }
    }
}
