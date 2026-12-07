package com.deathfrog.mctradepost.core.colony.buildings.modules;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.ITradeCapable;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.ldtteam.common.network.PlayMessageType;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.Utils;
import com.minecolonies.core.network.messages.server.AbstractBuildingServerMessage;
import com.mojang.logging.LogUtils;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import org.slf4j.Logger;

import org.jetbrains.annotations.NotNull;
import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_STATION;

import javax.annotation.Nullable;

public class TradeMessage extends AbstractBuildingServerMessage<IBuilding>
{
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final PlayMessageType<?> TYPE = PlayMessageType.forServer(MCTradePostMod.MODID, "export_message", TradeMessage::new);

    public enum TradeAction
    {
        ADD, REMOVE, QUERY
    }

    public enum TradeType
    {
        IMPORT, EXPORT, QUERY
    }

    public static final String TRADES_UPDATED = "mctradepost.station.trades_updated";

    private TradeAction tradeAction;
    private TradeType tradeType;

    private final @Nullable StationData remoteStation;

    /**
     * What item are we trading for.
     */
    private ItemStack itemStack;

    /**
     * How many coins will these items be exchanged for?
     */
    private int cost;

    /**
     * How many items are we trading?
     */
    private int quantity;

    /**
     * Creates a trade update. Export updates require a destination.
     *
     * @param building building receiving the update
     * @param action operation to perform
     * @param tradeType type of trade
     * @param remoteStation export destination, or null when absent
     * @param itemStack traded item
     * @param cost price in coins
     * @param quantity trade quantity
     */
    public TradeMessage(final IBuildingView building, TradeAction action, TradeType tradeType, @Nullable final StationData remoteStation, final ItemStack itemStack, final int cost, final int quantity)
    {
        super(TYPE, building);
        this.remoteStation = tradeType == TradeType.EXPORT && remoteStation != StationData.EMPTY ? remoteStation : null;
        this.itemStack = itemStack;
        this.cost = cost;
        this.tradeAction = action;
        this.tradeType = tradeType;
        this.quantity = quantity;
    }

    /**
     * Creates a destination-free trade query.
     *
     * @param building building to query
     * @param tradeType type of trade query
     */
    public TradeMessage(final IBuildingView building, TradeType tradeType)
    {
        super(TYPE, building);
        this.tradeType = tradeType;
        this.remoteStation = null;
        this.itemStack = ItemStack.EMPTY;
        this.tradeAction = TradeAction.QUERY;
    }

    /**
     * Decodes a trade message and its optional destination.
     *
     * @param buf source network buffer
     * @param type message type
     */
    protected TradeMessage(final RegistryFriendlyByteBuf buf, final PlayMessageType<?> type)
    {
        super(buf, type);

        CompoundTag destinationTag = buf.readBoolean() ? buf.readNbt() : null;
        remoteStation = destinationTag == null ? null : StationData.fromNBT(destinationTag);
        itemStack = Utils.deserializeCodecMess(buf);
        cost = buf.readInt();
        quantity = buf.readInt();
        tradeAction = TradeAction.values()[buf.readInt()];
        tradeType = TradeType.values()[buf.readInt()];
    }

    /**
     * Encodes the trade message and writes station data only when a destination is present.
     *
     * @param buf destination network buffer
     */
    @Override
    protected void toBytes(@NotNull final RegistryFriendlyByteBuf buf)
    {
        super.toBytes(buf);
        buf.writeBoolean(remoteStation != null);
        if (remoteStation != null)
        {
            buf.writeNbt(remoteStation.toNBT());
        }
        Utils.serializeCodecMess(buf, itemStack);
        buf.writeInt(cost);
        buf.writeInt(quantity);
        buf.writeInt(tradeAction.ordinal());
        buf.writeInt(tradeType.ordinal());
    }

    /**
     * Applies a trade update or refreshes trade views. Export updates without a destination are ignored.
     *
     * @param ctxIn payload context
     * @param player requesting player
     * @param colony colony owning the building
     * @param building target building
     */
    @Override
    protected void onExecute(final IPayloadContext ctxIn, final ServerPlayer player, final IColony colony, final IBuilding building)
    {
        final StationData localStationData = remoteStation;

        switch (tradeType)
        {
            case EXPORT:
                if (localStationData != null && building.hasModule(MCTPBuildingModules.EXPORTS))
                {
                    if (tradeAction == TradeAction.REMOVE)
                    {
                        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Executing TradeMessage to remove export."));
                        building.getModule(MCTPBuildingModules.EXPORTS).removeExport(localStationData, itemStack);
                    }
                    else
                    {
                        if (building instanceof BuildingStation station && !station.shouldAttemptConnection(localStationData))
                        {
                            return;
                        }
                        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Executing TradeMessage to add export."));
                        building.getModule(MCTPBuildingModules.EXPORTS).addExport(localStationData, new ItemStorage(itemStack, quantity), cost);
                    }
                    notifyConnectedStations(building, player, true, true);
                }
                break;

            case IMPORT:
                if (building.hasModule(MCTPBuildingModules.IMPORTS))
                {
                    if (tradeAction == TradeAction.REMOVE)
                    {
                        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Executing TradeMessage to remove import."));
                        building.getModule(MCTPBuildingModules.IMPORTS).removeImport(itemStack);
                    }
                    else
                    {
                        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Executing TradeMessage to add import."));
                        building.getModule(MCTPBuildingModules.IMPORTS).addImport(itemStack, cost, quantity);
                    }
                    notifyConnectedStations(building, player, true, true);
                }
                break;

            case QUERY:
                notifyConnectedStations(building, player, false, false);
                break;

        }
    }

    /**
     * Notifies connected stations and subscribes the requesting player to their colony views.
     * Query messages use this only to obtain fresh remote views for export offer display.
     */
    protected void notifyConnectedStations(IBuilding building, final ServerPlayer player, final boolean markTradesDirty, final boolean announce)
    {
        if (building instanceof BuildingStation station)
        {

            for (StationData remoteStationData : station.getStations().values())
            {
                if (remoteStationData == null) continue;

                if (station.shouldAttemptConnection(remoteStationData) &&
                    remoteStationData.getStation() != null &&
                    station.getRouteConnectionResult(remoteStationData) != null &&
                    station.getRouteConnectionResult(remoteStationData).connected)
                {
                    ITradeCapable remoteStation = remoteStationData.getStation();
                    IColony colony = remoteStation.getColony();

                    if (markTradesDirty)
                    {
                        remoteStation.markTradesDirty();
                    }

                    if (announce)
                    {
                        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Notifying station at {} of trade terms changes.", station.getPosition()));
                        MessageUtils.format(TRADES_UPDATED).sendTo(colony).forAllPlayers();
                    }

                    colony.getPackageManager().addCloseSubscriber(player);
                }
            }
        }
    }
}
