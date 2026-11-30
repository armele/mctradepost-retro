package com.deathfrog.mctradepost.core.colony.buildings.workerbuildings;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import com.deathfrog.mctradepost.api.colony.buildings.ModBuildings;
import com.deathfrog.mctradepost.api.colony.buildings.jobs.MCTPModJobs;
import com.deathfrog.mctradepost.api.util.ChunkUtil;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationExportModule;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ExportData;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MCTPBuildingModules;
import com.deathfrog.mctradepost.core.colony.requestsystem.IRequestSatisfaction;
import com.deathfrog.mctradepost.core.colony.requestsystem.resolvers.OutpostRequestResolver;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.ITradeCapable;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.NativeTradeTransactionLedger;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TrackPathConnection.TrackConnectionResult;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TrackRouteConnection;
import com.deathfrog.mctradepost.core.outpost.OutpostChildBuildingBootstrapper;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.resolver.IRequestResolver;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import com.minecolonies.core.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_OUTPOST;

public class BuildingOutpost extends AbstractBuilding implements ITradeCapable, IRequestSatisfaction
{
    public enum OutpostOrderState
    {
        NEEDED,                 // The outpost has a need for something
        NEEDS_ITEM_FOR_SHIPPING,// Connected station needs something before it can ship
        ITEM_READY_TO_SHIP,     // Connected station has something to ship
        SHIPMENT_INITIATED,     // Connected station has started the shipment
        RECEIVED,               // Outpost has received the order from the connected station
        READY_FOR_DELIVERY,     // Scout is ready to deliver the order (it is in their inventory)
        DELIVERED,              // Scout has delivered the order to the necessary place in the outpost
        CANCELLED               // Something went wrong and we had to cancel this order.
    };

    public static final Logger LOGGER = LogUtils.getLogger();
    public static final int STATION_VALIDATION_COOLDOWN = 100;
    public static final int STATION_CONNECTION_COOLDOWN = 20;

    protected static final String TAG_CONNECTED_STATION = "connected_station";
    protected static final String NBT_OUTPOST_TOKEN = "mctp_outpost_token";
    private static final String TAG_REQUEST_TOKEN             = "request_token";
    private static final String TAG_REQUEST_STATE             = "request_state";
    private static final String TAG_REQUEST_TRACKING = "requestTracking";
    private static final String TAG_CHILD_BOOTSTRAP_COMPLETE = "mctp_child_bootstrap_complete";
    private static final String TAG_BOOTSTRAPPED_CHILDREN = "mctp_bootstrapped_children";
    private static final String TAG_BOOTSTRAPPED_CHILD_POS = "pos";
    private static final String TAG_INITIAL_CONSTRUCTION_PENDING = "mctp_initial_construction_pending";
    private static final String TAG_INITIAL_REPAIR_QUEUED = "mctp_initial_repair_queued";

    protected int stationValidationCooldown = 0;
    protected BuildingStation connectedStation = null;
    protected OutpostRequestResolver outpostResolver;
    protected IToken<?> outpostResolverToken = null;
    protected boolean childBootstrapComplete = false;
    protected Set<BlockPos> bootstrappedChildren = new HashSet<>();
    private boolean initialConstructionPending = false;
    private boolean initialRepairQueued = false;
    private final NativeTradeTransactionLedger tradeTransactionLedger = new NativeTradeTransactionLedger();


    // Map of request tokens to shipment tracking objects.
    public Map<IToken<?>, OutpostShipmentTracking> requestTracking = new ConcurrentHashMap<>();

    protected Map<StationData, TrackConnectionResult> connectionresults = new HashMap<>();
    
    /**
     * Exposes cached station connection results for diagnostics and event-driven cache invalidation.
     *
     * @return mutable cached route results keyed by station data
     */
    public Map<StationData, TrackConnectionResult> getConnectionResults()
    {
        return connectionresults;
    }


    public BuildingOutpost(@NotNull IColony colony, BlockPos pos, String schematicName, int maxLevel)
    {
        // super(colony, pos, schematicName, maxLevel);
        super(colony, pos);
    }

    /** {@inheritDoc} */
    @Override
    public NativeTradeTransactionLedger getTradeTransactionLedger()
    {
        return tradeTransactionLedger;
    }


    @Override
    public String getSchematicName()
    {
        return ModBuildings.OUTPOST_ID;
    }

    /**
     * Requests a work order for the outpost, and if the outpost is currently at level 0, forces the chunk to load for the
     * building to proceed.
     *
     * @param type the type of work order to request
     * @param builder the position of the builder requesting the work order
     */
    @Override
    protected void requestWorkOrder(WorkOrderType type, final BlockPos builder)
    {
        if (getBuildingLevel() == 0)
        {
            forceChunkForBuilding(true);
            final BlockPos outpostBuilder = getBootstrappedBuilderPosition();
            if (outpostBuilder != null)
            {
                super.requestWorkOrder(type, outpostBuilder);
                return;
            }
        }

        super.requestWorkOrder(type, builder);
    }

    /**
     * Called when this outpost is destroyed. This method is responsible for releasing the force load on the chunk for the outpost.
     */
    @Override
    public void onDestroyed()
    {
        super.onDestroyed();
        forceChunkForBuilding(false);
    }

    /**
     * If level 0, keep the chunk around the outpost loaded so the builder can build it.
     * After level 0 fall back to the regular colony chunk handling.  At that point there
     * should be a local builder available.
     */
    protected void forceChunkForBuilding(boolean load)
    {
        Level level = getColony().getWorld();
        BlockPos pos = getPosition();

        if (level == null || pos == null || level.isClientSide) return;

        if (load)
        {
            ChunkUtil.ensureChunkLoadedByTicket((ServerLevel)level, pos, 1, ChunkUtil.OUTPOST_TICKET);
        }
        else
        {
            ChunkUtil.releaseChunkTicket((ServerLevel) level, pos, 1, ChunkUtil.OUTPOST_TICKET);
        }
    }

    /**
     * Called when the outpost is restarted (i.e. when it is rebuilt after being destroyed).
     * This method will re-establish the connection to the connected station (if it still exists),
     * and will force the chunks around the outpost to be loaded if the outpost is at level 1 or higher.
     * This is necessary because the outpost needs to be able to access the connected station in order to
     * function properly.
     * 
     * @param citizen The data of the citizen who is restarting the outpost
     */
    @Override
    public void onRestart(ICitizenData citizen)
    {
        super.onRestart(citizen);
        
        establishConnectedStation();
    }
    
    /**
     * Returns the claim radius for this outpost at the given level.
     * This outpost currently always claims a single block in all directions, 
     * (regardless of level) so the claim radius is always 1.
     * 
     * @param newLevel the new level that the outpost is being upgraded to
     * @return the claim radius for the outpost at the given level
     */
    @Override
    public int getClaimRadius(int newLevel) 
    {
        return 1;
    }


    /**
     * Determines if citizens can be assigned to this outpost.
     * Noteworthy is that this allows level 0 assignment.
     * 
     * @return true if citizens can be assigned to this outpost, false otherwise
     */
    @Override
    public boolean canAssignCitizens()
    {
        return true;
    }

    /**
     * Retrieves the BuildingStation object that is connected to this outpost by tracks.
     * This will be null if no connected station is found.
     * 
     * @return the connected station, or null if no station is connected
     */
    public BuildingStation getConnectedStation()
    {
        return connectedStation;
    }

    /**
     * Tests whether cargo from this outpost is waiting at its connected station for a particular launch condition.
     *
     * @param reason return-shipment wait reason
     * @return true when at least one matching return is waiting
     */
    public boolean hasReturnShipmentWaitingFor(ExportData.ReturnWaitReason reason)
    {
        BuildingStation station = getConnectedStation();
        if (station == null)
        {
            return false;
        }

        BuildingStationExportModule exports = station.getModule(MCTPBuildingModules.EXPORTS);
        return exports != null && exports.hasWaitingReturnFrom(new StationData(this), reason);
    }

    /**
     * Returns true if the outpost is not connected to any other station, false otherwise.
     * 
     * @return true if the outpost is not connected, false otherwise
     */
    public boolean isDisconnected()
    {
        return connectedStation == null;
    }

    /**
     * Returns true if the outpost can be built by a builder at the given level, false otherwise.
     * A builder can build the outpost at level n if the outpost is currently at level n-1.
     * 
     * @param newLevel the level that the outpost is being upgraded to
     * @return true if the outpost can be built by a builder at the given level, false otherwise
     */
    @Override
    public boolean canBeBuiltByBuilder(int newLevel) 
    {
        return getBuildingLevel() + 1 == newLevel;
    }

    /**
     * Serializes the outpost's state into an NBT tag. The tag contains the following elements:
     * <ul>
     * <li>"ConnectedStation": the position of the building station that is connected to this outpost by tracks, stored as a BlockPos.</li>
     * <li>"OutpostResolverToken": the token used to identify the outpost's resolver, stored as a CompoundTag representing the token.</li>
     * <li>"RequestTracking": a list of block positions that are currently being tracked by the outpost, stored as a ListTag of BlockPos.</li>
     * </ul>
     * If any of these values are missing, the default values are set: BlockPos.ZERO for the connected station, null for the outpost resolver token, and an empty list for the request tracking.
     * 
     * @param provider The holder lookup provider for item and block references.
     * @return the serialized NBT tag.
     */
    @SuppressWarnings("null")
    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider)
    {
        CompoundTag compound = super.serializeNBT(provider);
        BlockPosUtil.write(compound, TAG_CONNECTED_STATION, getConnectedStation() != null ? getConnectedStation().getPosition() : BlockPos.ZERO);

        if (outpostResolverToken != null)
        {
            CompoundTag outpostToken = StandardFactoryController.getInstance().serializeTag(provider, outpostResolverToken);
            if (!outpostToken.isEmpty())
            {
                compound.put(NBT_OUTPOST_TOKEN, outpostToken);
            }
        }

        if (!requestTracking.isEmpty())
        {
            writeRequestTrackingToNbt(provider, compound);
        }

        compound.putBoolean(TAG_CHILD_BOOTSTRAP_COMPLETE, childBootstrapComplete);
        compound.putBoolean(TAG_INITIAL_CONSTRUCTION_PENDING, initialConstructionPending);
        compound.putBoolean(TAG_INITIAL_REPAIR_QUEUED, initialRepairQueued);
        compound.put(NativeTradeTransactionLedger.NBT_TAG, tradeTransactionLedger.serializeNBT());
        if (!bootstrappedChildren.isEmpty())
        {
            final ListTag children = new ListTag();
            for (final BlockPos child : bootstrappedChildren)
            {
                final CompoundTag childTag = new CompoundTag();
                BlockPosUtil.write(childTag, TAG_BOOTSTRAPPED_CHILD_POS, child);
                children.add(childTag);
            }
            compound.put(TAG_BOOTSTRAPPED_CHILDREN, children);
        }

        return compound;
    }

    /**
     * Deserializes the NBT data for the outpost, restoring its state from the
     * provided CompoundTag.
     *
     * @param provider The holder lookup provider for item and block references.
     * @param compound The CompoundTag containing the serialized state of the
     *                 outpost.
     */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag compound) 
    {
        super.deserializeNBT(provider, compound);
        tradeTransactionLedger.deserializeNBT(compound.getCompound(NativeTradeTransactionLedger.NBT_TAG), getColony().getDay());
        BlockPos buildingId = BlockPosUtil.read(compound, TAG_CONNECTED_STATION);
        if (!BlockPos.ZERO.equals(buildingId))
        {
            final IBuilding b = getColony().getServerBuildingManager().getBuilding(buildingId);
            if (b instanceof BuildingStation station)
            {
                this.connectedStation = station;
            }
            else
            {
                LOGGER.warn("Connected station at {} is not a BuildingStation ({}).", buildingId, b);
                this.connectedStation = null;
            }
        }
        
        if (compound.contains(NBT_OUTPOST_TOKEN)) 
        {
            outpostResolverToken = StandardFactoryController.getInstance().deserializeTag(provider, compound.getCompound(NBT_OUTPOST_TOKEN));
        }

        readRequestTrackingFromNbt(provider, compound);

        childBootstrapComplete = compound.getBoolean(TAG_CHILD_BOOTSTRAP_COMPLETE);
        initialConstructionPending = compound.getBoolean(TAG_INITIAL_CONSTRUCTION_PENDING);
        initialRepairQueued = compound.getBoolean(TAG_INITIAL_REPAIR_QUEUED);
        bootstrappedChildren.clear();
        if (compound.contains(TAG_BOOTSTRAPPED_CHILDREN, net.minecraft.nbt.Tag.TAG_LIST))
        {
            final ListTag children = compound.getList(TAG_BOOTSTRAPPED_CHILDREN, net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < children.size(); i++)
            {
                final BlockPos child = BlockPosUtil.read(children.getCompound(i), TAG_BOOTSTRAPPED_CHILD_POS);
                if (!BlockPos.ZERO.equals(child))
                {
                    bootstrappedChildren.add(child);
                }
            }
        }
    }

    @Override
    public void serializeToView(@NotNull RegistryFriendlyByteBuf buf, boolean fullSync) 
    {
            super.serializeToView(buf, fullSync);
    }
    
    /**
     * Writes the request tracking data to the provided CompoundTag.
     *
     * Iterates over the request tracking map and for each entry, serializes the
     * token using StandardFactoryController and stores it, along with the
     * state name of the tracking, in a new CompoundTag. The new CompoundTags are
     * then stored in a ListTag which is added to the provided CompoundTag under
     * the key {@link #TAG_REQUEST_TRACKING}.
     * 
     * @param provider The holder lookup provider for item and block references.
     * @param compound The CompoundTag to write the request tracking data to.
     */
    public void writeRequestTrackingToNbt(HolderLookup.Provider provider,final CompoundTag compound)
    {
        final ListTag list = new ListTag();

        for (Map.Entry<IToken<?>, OutpostShipmentTracking> e : requestTracking.entrySet())
        {
            if (e.getKey() == null || e.getValue() == null) continue;

            final CompoundTag entry = new CompoundTag();
            // Serialize the token via StandardFactoryController
            final CompoundTag tokenTag = StandardFactoryController.getInstance().serializeTag(provider, e.getKey());
            if (tokenTag != null)
            {
                entry.put(TAG_REQUEST_TOKEN, tokenTag);
                entry.putString(TAG_REQUEST_STATE, e.getValue().getState().name() + "");
                list.add(entry);
            }
        }

        compound.put(TAG_REQUEST_TRACKING, list);
    }


    /**
     * Reads the request tracking data from the provided CompoundTag.
     * 
     * <p>Clears the request tracking map and then iterates over the list of
     * request tracking entries stored in the CompoundTag under the key
     * {@link #TAG_REQUEST_TRACKING}. For each entry, deserializes the token
     * using StandardFactoryController and then stores it, along with the
     * state name of the tracking, in a new CompoundTag. The new CompoundTags are
     * then stored in a ListTag which is added to the provided CompoundTag under
     * the key {@link #TAG_REQUEST_TRACKING}.
     * 
     * @param provider The holder lookup provider for item and block references.
     * @param compound The CompoundTag to read the request tracking data from.
     */
    public void readRequestTrackingFromNbt(final HolderLookup.Provider provider,
        final CompoundTag compound)
    {
        requestTracking.clear();

        if (!compound.contains(TAG_REQUEST_TRACKING, net.minecraft.nbt.Tag.TAG_LIST))
        {
            return;
        }

        final ListTag list = compound.getList(TAG_REQUEST_TRACKING, net.minecraft.nbt.Tag.TAG_COMPOUND);

        for (int i = 0; i < list.size(); i++)
        {
            final CompoundTag entry = list.getCompound(i);

            // --- Token ---
            if (!entry.contains(TAG_REQUEST_TOKEN, net.minecraft.nbt.Tag.TAG_COMPOUND))
            {
                LOGGER.warn("RequestTracking[{}]: missing or wrong-type token; skipping.", i);
                continue;
            }

            final CompoundTag tokenTag = entry.getCompound(TAG_REQUEST_TOKEN);
            IToken<?> token = null;
            try
            {
                token = (IToken<?>) StandardFactoryController.getInstance().deserializeTag(provider, tokenTag);
            }
            catch (Exception ex)
            {
                LOGGER.warn("RequestTracking[{}]: failed to deserialize token: {}", i, ex.toString());
                continue;
            }
            if (token == null)
            {
                LOGGER.warn("RequestTracking[{}]: deserialized token is null; skipping.", i);
                continue;
            }

            final IRequestManager requestManager = getColony().getRequestManager();
            if (requestManager == null)
            {
                LOGGER.warn("RequestTracking[{}]: token {} is no longer registered; dropping stale tracking entry.", i, token);
                continue;
            }

            final IRequest<?> trackedRequest = requestManager.getRequestForToken(token);
            if (trackedRequest == null)
            {
                LOGGER.warn("RequestTracking[{}]: token {} is no longer registered; dropping stale tracking entry.", i, token);
                continue;
            }

            final RequestState trackedState = trackedRequest.getState();
            if (trackedState != RequestState.CANCELLED
                && trackedState != RequestState.FAILED
                && trackedState != RequestState.COMPLETED
                && trackedState != RequestState.RESOLVED)
            {
                try
                {
                    requestManager.getResolverForRequest(token);
                }
                catch (IllegalArgumentException e)
                {
                    LOGGER.warn("RequestTracking[{}]: token {} exists in the manager but is no longer registered with the handler; dropping stale tracking entry.", i, token);
                    continue;
                }
            }

            // --- State ---
            OutpostOrderState state = OutpostOrderState.NEEDED; // default/fallback

            if (entry.contains(TAG_REQUEST_STATE, net.minecraft.nbt.Tag.TAG_STRING))
            {
                final String name = entry.getString(TAG_REQUEST_STATE);
                try
                {
                    state = OutpostOrderState.valueOf(name);
                }
                catch (IllegalArgumentException iae)
                {
                    LOGGER.warn("RequestTracking[{}]: unknown state '{}'; defaulting to {}.", i, name, state);
                }
            }
            else
            {
                LOGGER.warn("RequestTracking[{}]: missing state; defaulting to {}.", i, state);
            }

            // --- Tracking object ---
            final OutpostShipmentTracking tracking = new OutpostShipmentTracking(state);

            requestTracking.put(token, tracking);
        }
    }

    /**
     * If a scout is not assigned to this outpost, will send a message to the player (if given) or the colony (if no player is given) stating that a scout is missing.
     * If the requested position is not equal to the outpost's current position, will send a message to the player (if given) or the colony (if no player is given) 
     * stating that the outpost's builder has been switched.
     * 
     * Will return the outpost's current position as the requested builder location.
     * 
     * @param player the player that is attempting to build the outpost (may be null)
     * @param requestedBuilder the position that the outpost is to be built at
     * @return the position that the outpost was built at, or BlockPos.ZERO if no outpost was built
     */
    protected BlockPos outpostBuilderPosition(Player player, BlockPos requestedBuilder)
    {

        if (!requestedBuilder.equals(this.getPosition()))
        {
            String buildingDisplayName = this.getBuildingDisplayName() + "";

            if (player != null)
            {
                MessageUtils.format("com.mctradepost.outpost.builder.switched", Component.translatable(buildingDisplayName)).sendTo(player);
            }
            else
            {
                MessageUtils.format("com.mctradepost.outpost.builder.switched", Component.translatable(buildingDisplayName)).sendTo(getColony());
            }
        }

        return this.getPosition();
    }

    /**
     * Called every tick that the colony updates.
     * 
     * @param colony the colony that this building is a part of
     */
    public void onColonyTick(IColony colony)
    {
        super.onColonyTick(colony);

        if (getBuildingLevel() == 0)
        {
            final OutpostChildBuildingBootstrapper.BootstrapResult result =
                OutpostChildBuildingBootstrapper.initExisting(this, null);
            LOGGER.info(
                "Server-side outpost bootstrap at {} placed {}, adopted {}, collided {}, and failed {} child builders.",
                getPosition(),
                result.placed,
                result.adopted,
                result.collisions,
                result.failed);
            if (!startInitialConstruction(null))
            {
                LOGGER.warn(
                    "Outpost at {} was promoted to level 1 without a usable child builder: {}",
                    getPosition(),
                    result.message);
            }
        }

        if (stationValidationCooldown-- <= 0)
        {
            establishConnectedStation();

            if (this.isDisconnected())
            {
                stationValidationCooldown = STATION_CONNECTION_COOLDOWN;
            }
            else
            {
                stationValidationCooldown = STATION_VALIDATION_COOLDOWN;   
            }
        }

        List<IToken<?>> requestsToRemove = new ArrayList<>();

        for (IToken<?> requestId : requestTracking.keySet())
        {
            IRequest<?> request = getTrackedRequest(requestId);
            OutpostShipmentTracking tracking = requestTracking.get(requestId);

            if (tracking == null 
                || request == null
                || tracking.getState() == OutpostOrderState.DELIVERED 
                || tracking.getState() == OutpostOrderState.CANCELLED 
                || request.getState() == RequestState.CANCELLED 
                || request.getState() == RequestState.FAILED
                || request.getState() == RequestState.COMPLETED
                || request.getState() == RequestState.RESOLVED)
            {
                requestsToRemove.add(requestId);
            }
        }

        for (IToken<?> requestId : requestsToRemove)
        {
            requestTracking.remove(requestId);
        }

        advanceInitialConstruction();

        // Keep the remote worksite loaded throughout the builder-hut build and outpost repair.
        if (initialConstructionPending || (isPendingConstruction() && getBuildingLevel() == 0))
        {
            forceChunkForBuilding(true);
        }
        else
        {
            forceChunkForBuilding(false);
        }
    }

    /**
     * Marks the outpost child-building bootstrap as complete.
     * <p>
     * This is set after a builder hut has been placed or an existing child builder hut has been adopted.
     */
    public void markChildBootstrapComplete()
    {
        this.childBootstrapComplete = true;
        markDirty();
    }

    /**
     * Checks whether the outpost has already completed child-building bootstrap.
     *
     * @return true if bootstrap completed successfully at least once.
     */
    public boolean isChildBootstrapComplete()
    {
        return childBootstrapComplete;
    }

    /**
     * Records a child building that was created or adopted by the outpost bootstrap process.
     *
     * @param child the child building position to persist.
     */
    public void addBootstrappedChild(final BlockPos child)
    {
        if (child != null && !BlockPos.ZERO.equals(child))
        {
            bootstrappedChildren.add(child);
            childBootstrapComplete = true;
            markDirty();
        }
    }

    /**
     * Retrieves the persisted child building positions created or adopted by bootstrap.
     *
     * @return an immutable copy of the bootstrapped child positions.
     */
    public Set<BlockPos> getBootstrappedChildren()
    {
        return Set.copyOf(bootstrappedChildren);
    }

    /**
     * Establishes the placed outpost as level 1 and starts construction of its embedded builder hut.
     * The outpost repair is queued automatically after the builder hut reaches level 1.
     *
     * @param player the player placing the outpost, or null during server-side recovery.
     * @return true if the initial builder-hut work order was requested.
     */
    public boolean startInitialConstruction(@Nullable final Player player)
    {
        setBuildingLevel(1);
        onUpgradeComplete(null, 1);

        final BlockPos builderPosition = getBootstrappedBuilderPosition();
        if (builderPosition == null)
        {
            markDirty();
            return false;
        }

        final IBuilding builderBuilding = colony.getServerBuildingManager().getBuilding(builderPosition);
        if (!(builderBuilding instanceof AbstractBuildingStructureBuilder))
        {
            markDirty();
            return false;
        }

        initialConstructionPending = true;
        initialRepairQueued = false;
        forceChunkForBuilding(true);
        if (builderBuilding.getBuildingLevel() == 0)
        {
            builderBuilding.requestUpgrade(player, builderPosition);
        }
        markDirty();
        return builderBuilding.getBuildingLevel() >= 1 || builderBuilding.isPendingConstruction();
    }

    /**
     * Advances the two-step initial construction sequence after the embedded builder hut is complete.
     */
    private void advanceInitialConstruction()
    {
        if (!initialConstructionPending)
        {
            return;
        }

        final BlockPos builderPosition = getBootstrappedBuilderPosition();
        if (builderPosition == null)
        {
            return;
        }

        final IBuilding builderBuilding = colony.getServerBuildingManager().getBuilding(builderPosition);
        if (builderBuilding == null || builderBuilding.getBuildingLevel() < 1)
        {
            return;
        }

        if (!initialRepairQueued)
        {
            requestRepair(builderPosition);
            if (isPendingConstruction())
            {
                initialRepairQueued = true;
                markDirty();
            }
            return;
        }

        if (!isPendingConstruction())
        {
            initialConstructionPending = false;
            initialRepairQueued = false;
            markDirty();
        }
    }

    /**
     * Finds the bootstrapped builder hut that should claim level 0 outpost work orders.
     * <p>
     * Persisted bootstrap children are checked first, then all current outpost children are searched as a repair path
     * for older saves or manually adopted buildings.
     *
     * @return the outpost-local builder hut position, or null if none exists.
     */
    public @Nullable BlockPos getBootstrappedBuilderPosition()
    {
        for (final BlockPos child : bootstrappedChildren)
        {
            final IBuilding building = colony.getServerBuildingManager().getBuilding(child);
            if (building instanceof AbstractBuildingStructureBuilder && this.getID().equals(building.getParent()))
            {
                return child;
            }
        }

        for (final BlockPos child : getChildren())
        {
            final IBuilding building = colony.getServerBuildingManager().getBuilding(child);
            if (building instanceof AbstractBuildingStructureBuilder)
            {
                return child;
            }
        }

        return null;
    }

    /**
     * Iterates through all buildings in the colony and checks if any of them are
     * BuildingStations that are connected to this outpost by a supported trade route.
     * 
     * If a connected station is found, it is stored in the connectedStation field.
     */
    protected void establishConnectedStation()
    {

        TraceUtils.dynamicTrace(TRACE_OUTPOST, () -> LOGGER.info("Validating Outpost connected to station in colony {}.", this.getColony().getName()));

        Collection<IBuilding> buildings = colony.getServerBuildingManager().getBuildings().values();
        BuildingStation candidateStation = null;
        boolean connected = false;

        for (IBuilding building : buildings)
        {
            if (building instanceof BuildingStation station && building.getColony().getID() == this.getColony().getID())
            {
                candidateStation = station;

                StationData stationData = new StationData(station);
                boolean hasNoCachedResult = connectionresults.get(stationData) == null;
                // Search in the same direction this outpost's Scout ships products. The route finder supports rail, road,
                // and (when researched) dock-to-dock water legs, so an outpost does not require a rail-only connection.
                TrackConnectionResult result = TrackRouteConnection.findRoute(this, stationData, hasNoCachedResult);
                connectionresults.put(stationData, result);
                
                if (result.isConnected())
                {
                    connected = true;
                    break;
                }
            }
        }

        if (!connected)
        {
            if (candidateStation == null)
            {
                TraceUtils.dynamicTrace(TRACE_OUTPOST, () -> LOGGER.info("Unable to find connected station - no candidate stations found."));
            }
            else
            {
                final BuildingStation logCopy = candidateStation;
                TraceUtils.dynamicTrace(TRACE_OUTPOST, () -> LOGGER.info("Unable to find connected station between {} and {}.", this.getRailStartPosition(), logCopy.getRailStartPosition()));
            }
            connectedStation = null;
        }
        else
        {
            connectedStation = candidateStation;
            TraceUtils.dynamicTrace(TRACE_OUTPOST, () -> LOGGER.info("Found connected station at {} with rail start position of {}.", connectedStation.getPosition(), connectedStation.getRailStartPosition()));
        }
    }
    

    /**
     * Called when the building has finished upgrading. Resets the flag to re-check for tagged positions.
     * <p>
     * This is necessary because the when the building is upgraded, we need to re-read the
     * positions to ensure that any new ones in the new level are known. Additionally, it
     * will re-check if a connected station is found in the colony.
     * @param buildingLevel the new level of the building.
     */
    @Override
    public void onUpgradeComplete(@Nullable Blueprint blueprint, int newLevel) 
    {
        super.onUpgradeComplete(blueprint, newLevel);
        
        establishConnectedStation();

        forceChunkForBuilding(false);
    }

    /**
     * Retrieves the BlockPos of the starting point of the rail network for this outpost.
     * If there is no starting point specified, the position of the building itself is returned.
     * If there are multiple starting points specified in the building's NBT, the first one is used.
     * A warning will be logged if there are multiple starting points found.
     * @return The BlockPos of the starting point of the rail network for this train outpost.
     */
    public BlockPos getRailStartPosition()
    {
        List<BlockPos> locations = getLocationsFromTag(BuildingStation.STATION_START);
        if (locations.isEmpty())
        {
            return this.getPosition();
        }
        else if (locations.size() > 1)
        {
            LOGGER.warn("More than one station start location found, using the first one.");
        }
        return locations.get(0);
    }


    @Override
    public TrackConnectionResult getTrackConnectionResult(StationData stationData)
    {
        TrackConnectionResult result = connectionresults.get(stationData);
        
        TraceUtils.dynamicTrace(TRACE_OUTPOST, () -> LOGGER.info("Outpost connection result status: {}", result == null ? "Null" : result.isConnected() ? "Connected" : "Not connected."));

        return result;
    }


    @Override
    public void markTradesDirty()
    {
        markDirty();
    }

    /**
     * Called when a shipment has been delivered to another station.
     * 
     * @param shipmentSent The shipment that was delivered.
     */
    @Override
    public void onShipmentDelivered(ExportData shipmentSent)
    {
        if (!getAllAssignedCitizen().isEmpty())
        {
            ICitizenData exportWorker = getScout();
            exportWorker.getEntity().get().getCitizenExperienceHandler().addExperience(1);
        }
    }

    /**
     * Called when a shipment has been received from another station.
     * 
     * @param shipmentReceived The shipment that was received.
     */
    @Override
    public void onShipmentReceived(ExportData shipmentReceived)
    {
        BuildingStationExportModule exports = connectedStation.getModule(MCTPBuildingModules.EXPORTS);

        if (exports == null)
        {
            LOGGER.warn("No export module on connected station - cannot remove order.");
            return;
        }

        if (shipmentReceived.getRequestToken() != null)
        {
            IRequest<?> request = null;
            
            try 
            {
                IRequestManager requestManager = this.getColony().getRequestManager();
                request = requestManager.getRequestForToken(shipmentReceived.getRequestToken());
                
                requestManager.updateRequestState(request.getId(), RequestState.COMPLETED);
                OutpostShipmentTracking tracking = trackingForRequest(request);
                tracking.setState(OutpostOrderState.RECEIVED);

            }
            catch (Exception e)
            {
                LOGGER.warn("Request for token {} no longer valid.", shipmentReceived.getRequestToken(), e);
            }

        }

        exports.removeExport(shipmentReceived);

        if (!getAllAssignedCitizen().isEmpty())
        {
            ICitizenData exportWorker = getScout();
            exportWorker.getEntity().get().getCitizenExperienceHandler().addExperience(1);
        }

        markDirty();
    }

    

    /**
     * Retrieves the number of expected shipments for this outpost.
     * This is the number of shipments that are currently in transit from another station to this outpost.
     * @return The number of expected shipments for this outpost.
     */
    public int getRequestTrackingSize()
    {
        return requestTracking.size();
    }

    /**
     * Retrieves the OutpostShipment associated with the given request, or null if no matching shipment is found.
     * @param shipment The request to find the associated OutpostShipment for.
     * @return The OutpostShipment associated with the given request, or null if no matching shipment is found.
     */
    public OutpostShipmentTracking trackingForRequest(IRequest<?> request)
    {        
        if (request == null)
        {
            return null;
        }

        OutpostShipmentTracking tracking = requestTracking.get(request.getId());

        if (tracking == null)
        {
            tracking = new OutpostShipmentTracking(OutpostOrderState.NEEDED);    
            requestTracking.put(request.getId(), tracking);
        }
    
        return tracking;
    }

    public @Nullable OutpostShipmentTracking getActiveTrackingForRequest(@Nullable IRequest<?> request)
    {
        if (request == null)
        {
            return null;
        }

        final IRequest<?> trackedRequest = getTrackedRequest(request.getId());
        if (trackedRequest == null)
        {
            requestTracking.remove(request.getId());
            return null;
        }

        return trackingForRequest(trackedRequest);
    }

    protected @Nullable IRequest<?> getTrackedRequest(@Nullable IToken<?> token)
    {
        if (token == null)
        {
            return null;
        }

        final IRequestManager requestManager = getColony().getRequestManager();
        if (requestManager == null)
        {
            return null;
        }

        final IRequest<?> request = requestManager.getRequestForToken(token);
        if (request == null)
        {
            return null;
        }

        if (request.getState() == RequestState.CANCELLED
            || request.getState() == RequestState.FAILED
            || request.getState() == RequestState.COMPLETED
            || request.getState() == RequestState.RESOLVED)
        {
            return null;
        }

        try
        {
            requestManager.getResolverForRequest(token);
        }
        catch (IllegalArgumentException e)
        {
            TraceUtils.dynamicTrace(TRACE_OUTPOST,
                () -> LOGGER.info("Tracked outpost request {} is visible to the manager but no longer registered with the handler.", token, e));
            return null;
        }

        return request;
    }


    /**
     * Creates a collection of request resolvers for this outpost.
     * This collection contains all request resolvers from the superclass, as well as an additional resolver for outpost requests.
     * The outpost request resolver is responsible for resolving requests for the outpost.
     * @return A collection of request resolvers for this outpost.
     */
    @Override
    public ImmutableCollection<IRequestResolver<?>> createResolvers()
    {
        final ImmutableCollection<IRequestResolver<?>> supers = super.createResolvers();
        final ImmutableList.Builder<IRequestResolver<?>> builder = ImmutableList.builder();

        if (outpostResolverToken != null)
        {
            outpostResolver = new OutpostRequestResolver(getRequester().getLocation(), outpostResolverToken);
        }
        else
        {
            outpostResolver = new OutpostRequestResolver(getRequester().getLocation(), colony.getRequestManager().getFactoryController().getNewInstance(TypeConstants.ITOKEN));
            outpostResolverToken = outpostResolver.getId();
        }

        if (!supers.isEmpty())
        {
            builder.addAll(supers);
        }

        if (outpostResolver != null)
        {
            builder.add(outpostResolver);
        }

        return builder.build();
    }


    /**
     * Retrieves the request resolver responsible for resolving requests for this outpost.
     * @return The request resolver responsible for resolving requests for this outpost.
     */
    public IRequestResolver<?> getOutpostResolver()
    {
        if (outpostResolver == null)
        {
            createResolvers();
        }

        return outpostResolver;
    }

    /**
     * Checks if the given building is an outpost building, either directly or indirectly through its parent.
     * A building is considered an outpost building if it is an instance of BuildingOutpost, or if its parent is.
     * @param checkBuilding The building to check.
     * @return True if the building is an outpost building, false otherwise.
     */
    public static boolean isOutpostBuilding(@Nonnull IBuilding checkBuilding)
    {
        boolean qualifies = false;

        IBuilding outpostBuilding = toOutpostBuilding(checkBuilding);

        if (outpostBuilding != null)
        {
            qualifies = true;
        }

        return qualifies;
    }

    /**
     * Checks if the given building is an outpost building, either directly or indirectly through its parent.
     * A building is considered an outpost building if it is an instance of BuildingOutpost, or if its parent is.
     * @param checkBuilding The building to check.
     * @return True if the building is an outpost building, false otherwise.
     */
    public static IBuilding toOutpostBuilding(@Nonnull IBuilding checkBuilding)
    {
        IBuilding returnBuilding = null;

        if (checkBuilding instanceof BuildingOutpost)
        {
            returnBuilding = checkBuilding;
        }
        else
        {
            BlockPos parent = checkBuilding.getParent();

            if (parent != null && checkBuilding.getColony() != null)
            {
                IBuilding parentBuilding = checkBuilding.getColony().getServerBuildingManager().getBuilding(parent);
                
                if (parentBuilding instanceof BuildingOutpost)
                {
                    returnBuilding = parentBuilding;
                }
            }
        }
        
        return returnBuilding;
    }

    /**
     * Retrieves all open requests from all buildings in this outpost.
     * This will include all requests from this outpost itself, as well as all requests from all its children.
     * @return A list of all open requests in this outpost.
     */
    public Set<IRequest<?>> getOutstandingOutpostRequests(boolean includeReceived)
    {
        final Set<IRequest<?>> outpostRequests = new HashSet<>();

        for (BlockPos child : this.getWorkBuildings())
        {
            final IBuilding outpostBuilding = this.getColony().getServerBuildingManager().getBuilding(child);
            if (outpostBuilding == null) continue;

            // Citizen-scoped open requests
            final Set<ICitizenData> citizens = outpostBuilding.getAllAssignedCitizen();

            if (citizens != null && !citizens.isEmpty())
            {
                for (ICitizenData citizen : citizens)
                {
                    final Collection<IRequest<?>> openRequests = outpostBuilding.getOpenRequests(citizen.getId());
                    if (openRequests == null || openRequests.isEmpty()) continue;

                    for (IRequest<?> r : openRequests)
                    {
                        final RequestState s = r.getState();
                        if (s != RequestState.CANCELLED && (s != RequestState.RECEIVED || includeReceived))
                        {
                            outpostRequests.add(r);
                        }
                    }
                }
            }

            // Building-scoped open requests (often already filtered by MineColonies)
            final Collection<IRequest<?>> buildingRequests = outpostBuilding.getOpenRequests(-1);
            if (buildingRequests != null && !buildingRequests.isEmpty())
            {
                for (IRequest<?> r : buildingRequests)
                {
                    final RequestState s = r.getState();
                    if (s != RequestState.CANCELLED && (s != RequestState.RESOLVED || includeReceived))
                    {
                        outpostRequests.add(r);
                    }
                }
            }
        }

        return outpostRequests;
    }


    /**
     * Returns a set of BlockPos that represent the building's work buildings. This includes all child buildings of the outpost, as well as the outpost itself.
     *
     * @return A set of BlockPos that represent the building's work buildings.
     */
    public Set<BlockPos> getWorkBuildings()
    {
        Set<BlockPos> workBuildings = new HashSet<>();

        workBuildings.addAll(getChildren());
        workBuildings.add(getPosition());

        return workBuildings;

    }

    /**
     * Gets the scout of the outpost, if any. Returns null if no scout is assigned.
     * 
     * @return the scout of the outpost, or null if none is assigned.
     */
    public ICitizenData getScout()
    {
        List<ICitizenData> employees = this.getModule(WorkerBuildingModule.class, m -> m.getJobEntry() == MCTPModJobs.scout.get()).getAssignedCitizen();
        
        if (employees.isEmpty()) {
            return null;
        }
    
        return employees.get(0);
    }

}
