package com.deathfrog.mctradepost.core.colony.buildings.workerbuildings;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;
import java.util.Queue;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.advancements.MCTPAdvancementTriggers;
import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointDescriptor;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.api.trade.TradeEndpointShipment;
import com.deathfrog.mctradepost.api.trade.TradeEndpointSourceResult;
import com.deathfrog.mctradepost.api.trade.TradeEndpointImportOffer;
import com.deathfrog.mctradepost.api.trade.TradeEndpointConnectionState;
import com.deathfrog.mctradepost.api.trade.TradeEndpointAvailability;
import com.deathfrog.mctradepost.api.trade.TradeEndpointWakeProvider;
import com.deathfrog.mctradepost.api.trade.TradeEndpointWakeProviders;
import com.deathfrog.mctradepost.api.colony.buildings.ModBuildings;
import com.deathfrog.mctradepost.api.colony.buildings.jobs.MCTPModJobs;
import com.deathfrog.mctradepost.api.entity.GhostCartEntity;
import com.deathfrog.mctradepost.api.research.MCTPResearchConstants;
import com.deathfrog.mctradepost.api.util.BuildingUtil;
import com.deathfrog.mctradepost.api.util.MCTPInventoryUtils;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationConnectionModule;
import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationExportModule;
import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationImportModule;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ExportData;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MCTPBuildingModules;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingOutpost.OutpostOrderState;
import com.deathfrog.mctradepost.core.colony.requestsystem.IRequestSatisfaction;
import com.deathfrog.mctradepost.core.colony.requestsystem.resolvers.TrainDeliveryResolver;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.ITradeCapable;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.NativeTradeTransactionLedger;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RegisteredEndpointReconciler;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RoundRobinValidationQueue;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult.FailureKind;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult.RouteFailureDiagnostic;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DimPos;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TradeRoute;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IVisitorData;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.IBuildingModule;
import com.minecolonies.api.colony.buildings.modules.ITickingModule;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.resolver.IRequestResolver;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.Utils;
import com.minecolonies.api.util.StatsUtil;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.WarehouseRequestQueueModule;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.core.colony.eventhooks.citizenEvents.VisitorSpawnedEvent;
import com.minecolonies.core.datalistener.CustomVisitorListener;
import com.minecolonies.core.datalistener.RecruitmentItemsListener;
import com.minecolonies.core.colony.interactionhandling.RecruitmentInteraction;
import com.minecolonies.core.colony.requestsystem.management.IStandardRequestManager;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import com.minecolonies.core.util.AdvancementUtils;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import static com.minecolonies.api.util.constant.Constants.MAX_STORY;
import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_STATION;
import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_OUTPOST;
import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_OUTPOST_REQUESTS;

public class BuildingStation extends AbstractBuilding implements ITradeCapable, IRequestSatisfaction
{
    public static final Logger LOGGER = LogUtils.getLogger();

    public static @Nonnull String EXPORTS_SHIPPED = "exports_shipped";
    public static @Nonnull String IMPORTS_RECEIVED = "imports_received";
    public static @Nonnull String NBT_TDR_TOKEN = "tdr_token";

    protected TrainDeliveryResolver trainDeliveryResolver;
    protected IToken<?> trainDeliveryResolverToken = null;

    /**
     * List of additional citizens (visitors)
     */
    private final List<Integer> externalCitizens = new ArrayList<>();

    /**
     * Serialization tag for the stations.
     */
    private final String TAG_STATIONS = "stations";
    private static final String TAG_CONNECTION_RESULTS = "connection_results";
    private static final String TAG_CONNECTION_STATION = "station";
    private static final String TAG_CONNECTION_CONNECTED = "connected";
    private static final String TAG_CONNECTION_LAST_CHECKED = "last_checked";
    private static final String TAG_CONNECTION_CLOSEST = "closest";
    private static final String TAG_CONNECTION_PATH = "path";
    private static final String TAG_CONNECTION_ROUTE = "route";
    private static final String TAG_CONNECTION_EXTERNAL_ANCHOR = "externalAnchor";
    private static final String TAG_CONNECTION_FAILURE = "failure";
    private static final String TAG_CONNECTION_DISCOVERY_FAILURES = "discovery_failures";
    private static final String TAG_CONNECTION_ATTEMPTS = "connection_attempts";
    private static final String TAG_FAILURE_POSITION = "position";
    private static final String TAG_FAILURE_MODE = "mode";
    private static final String TAG_FAILURE_REASON = "reason";
    private static final String TAG_ROUTE_SEGMENTS = "segments";
    private static final String TAG_ROUTE_SEGMENT_TYPE = "type";
    private static final String TAG_ROUTE_SEGMENT_TRANSFER_FROM = "transfer_from";
    private static final String TAG_ROUTE_SEGMENT_TRANSFER_TO = "transfer_to";
    private static final String TAG_DIMPOS_POS = "pos";

    /**
     * Structurize position tag for the start of the rail network in this station.
     */
    public static final String STATION_START = "station_start";

    /**
     * Map of station data for other stations, keyed by dimension-qualified building position.
     */
    private final Map<DimPos, StationData> stations = new ConcurrentHashMap<DimPos, StationData>();

    /** Destinations for which this station is allowed to discover and maintain a trade route. */
    private final java.util.Set<StationData> connectionAttempts = ConcurrentHashMap.newKeySet();

    /**
     * Map of route connection results for other trade capable buildings (by station data).
     */
    private Map<StationData, RouteConnectionResult> routeConnectionResults = new HashMap<>();

    /** Transient fair rotation of native and externally registered route destinations. */
    private final RoundRobinValidationQueue<StationData> routeValidationQueue = new RoundRobinValidationQueue<>();

    /**
     * Queue of payment requests to other stations
     */
    private Queue<Integer> paymentRequests = new ArrayDeque<>();

    /** Durable native payment and cargo idempotency records. */
    private final NativeTradeTransactionLedger tradeTransactionLedger = new NativeTradeTransactionLedger();

    /**
     * Delay for spawning more visitors when a spot opens up.
     */
    private int noVisitorTime = 10000;

    public final static String EXPORT_ITEMS = "com.deathfrog.mctradepost.gui.workerhuts.station.exports";
    public final static String FUNDING_ITEMS = "com.deathfrog.mctradepost.gui.workerhuts.station.funding";

    public BuildingStation(@NotNull IColony colony, BlockPos pos)
    {
        super(colony, pos);
    }

    /** {@inheritDoc} */
    @Override
    public NativeTradeTransactionLedger getTradeTransactionLedger()
    {
        return tradeTransactionLedger;
    }

    /**
     * Retrieves the schematic name for this building.
     *
     * @return The schematic name as defined in ModBuildings.
     */

    @Override
    public String getSchematicName()
    {
        return ModBuildings.STATION_ID;
    }

    /**
     * Retrieves known destinations keyed by their dimension-qualified building positions.
     * 
     * @return a reference to the map of stations.
     */
    public Map<DimPos, StationData> getStations()
    {
        return stations;
    }

    /**
     * Exposes cached connection results for diagnostics and event-driven cache invalidation.
     *
     * @return mutable cached route results keyed by destination station data
     */
    public Map<StationData, RouteConnectionResult> getConnectionResults()
    {
        return routeConnectionResults;
    }

    /**
     * Reconciles the transient validation rotation with all currently eligible native and external destinations.
     *
     * @param candidates complete collection of eligible destinations
     */
    public void reconcileRouteValidationCandidates(Collection<StationData> candidates)
    {
        routeValidationQueue.reconcile(candidates);
    }

    /**
     * Selects the next due destination from the fair validation rotation.
     *
     * @param now current game time
     * @param validationFrequency normal validation interval in ticks
     * @return next destination due for discovery or validation, or {@code null} when none is due
     */
    public @Nullable StationData pollNextRouteValidation(long now, long validationFrequency)
    {
        return routeValidationQueue.poll(candidate ->
        {
            RouteConnectionResult result = routeConnectionResults.get(candidate);
            return result == null || result.ageOfCheck(now) >= result.retryDelay(validationFrequency);
        });
    }

    /**
     * Removes a cached route result and places its destination at the front of the validation rotation.
     * The stationmaster will process it after the normal validation cooldown.
     *
     * @param destination destination whose route should be refreshed
     */
    public void queueRouteRefresh(StationData destination)
    {
        routeConnectionResults.remove(destination);
        routeValidationQueue.prioritize(destination);
        markDirty();
        BuildingStationConnectionModule module = getModule(MCTPBuildingModules.STATION_CONNECTION);
        if (module != null)
        {
            module.markDirty();
        }
    }

    /**
     * Clears the list of connected stations for this building. This should be called when the building is being destroyed, or when all
     * stations are being cleared from the building for some other reason.
     */
    public void clearConnectedStations()
    {
        stations.clear();
        connectionAttempts.clear();
        routeValidationQueue.clear();
    }

    /**
     * Clears the list of exports for this station. This will remove all export data from the station, and mark the module as dirty so
     * that it will be saved to disk. This is useful when the user changes the trade settings, so that the client can receive the
     * updated trade data.
     */
    public void clearExports()
    {
        BuildingStationExportModule exports = this.getModule(MCTPBuildingModules.EXPORTS);

        if (exports != null)
        {
            exports.clearExports();
        }
    }

    /**
     * Adds a station to the known destination map using its dimension-qualified position.
     *
     * @param sdata station data to add
     */
    public void addStation(StationData sdata)
    {
        if (sdata == null || sdata.getBuildingPosition() == null || sdata.getBuildingPosition().equals(BlockPos.ZERO))
        {
            LOGGER.warn("Attempted to add null station to building.");
            return;
        }
        stations.put(sdata.getDimensionalPosition(), sdata);
        markDirty();
        // LOGGER.info("Adding station to building: {}. There are now {} stations with data recorded.", sdata, stations.size());
    }

    /**
     * Reconciles durable external endpoint identities into this station's visible destination list without selecting them or starting
     * route discovery.
     *
     * @return number of newly visible external endpoints
     */
    public int reconcileRegisteredEndpoints()
    {
        int added = RegisteredEndpointReconciler.reconcile(stations, getColony().getDimension(),
            TradeEndpointRegistry.getDiscoverableEndpoints());
        if (added > 0)
        {
            markDirty();
            BuildingStationConnectionModule module = getModule(MCTPBuildingModules.STATION_CONNECTION);
            if (module != null)
            {
                module.markDirty();
            }
        }
        return added;
    }

    /**
     * Tests whether a permanently withdrawn adapter can be removed without abandoning accepted cargo.
     *
     * @param endpoint adapter endpoint identity
     * @return {@code true} when all affected exports can be cancelled safely
     */
    public boolean canWithdrawAdapterEndpoint(StationData endpoint)
    {
        BuildingStationExportModule exports = getModule(MCTPBuildingModules.EXPORTS);
        return exports == null || exports.canRemoveEndpoint(endpoint);
    }

    /**
     * Removes a permanently withdrawn adapter endpoint and cancels its exports through the existing export module.
     *
     * @param endpoint adapter endpoint identity
     * @return {@code true} when the endpoint and all affected exports were removed
     */
    public boolean withdrawAdapterEndpoint(StationData endpoint)
    {
        BuildingStationExportModule exports = getModule(MCTPBuildingModules.EXPORTS);
        if (exports != null && !exports.removeEndpoint(endpoint))
        {
            return false;
        }
        removeStationData(endpoint);
        markTradesDirty();
        return true;
    }

    /**
     * Checks whether a dimension-qualified station is known to this building.
     *
     * @param station station identity to check
     * @return true when the station is known
     */
    public boolean hasStationAt(@Nonnull StationData station)
    {
        return stations.containsKey(station.getDimensionalPosition());
    }

    /**
     * Retrieves station data by its dimension-qualified position.
     *
     * @param position dimension-qualified building position
     * @return station data, or {@code null} when no station is known there
     */
    public StationData getStationAt(@Nonnull DimPos position)
    {
        return stations.get(position);
    }

    /**
     * Tests whether route discovery is enabled for a destination. Same-colony outposts remain automatic.
     *
     * @param station destination station
     * @return true when route discovery may run
     */
    public boolean shouldAttemptConnection(@Nonnull StationData station)
    {
        return station.isOutpost() || connectionAttempts.contains(station);
    }

    /**
     * Enables or disables route discovery for a destination station.
     *
     * @param station destination station
     * @param enabled whether discovery should be enabled
     */
    public void setConnectionAttempt(@Nonnull StationData station, boolean enabled)
    {
        if (station.isOutpost())
        {
            return;
        }
        if (enabled)
        {
            connectionAttempts.add(station);
            RouteConnectionResult existingResult = routeConnectionResults.get(station);
            if (existingResult != null && !existingResult.isConnected())
            {
                routeConnectionResults.remove(station);
            }
        }
        else
        {
            connectionAttempts.remove(station);
            routeValidationQueue.remove(station);
            BuildingStationExportModule exports = getModule(MCTPBuildingModules.EXPORTS);
            boolean shipmentActive = exports != null && exports.getExports().stream()
                .anyMatch(export -> export.getShipDistance() >= 0 && export.getDestinationStationData().equals(station));
            if (!shipmentActive)
            {
                routeConnectionResults.remove(station);
            }
            if (station.isAdapterEndpoint())
            {
                ITradeEndpoint endpoint = station.getEndpoint();
                if (endpoint != null)
                {
                    endpoint.onConnectionUpdated(new StationData(this), TradeEndpointConnectionState.REMOVED);
                }
            }
        }
        markTradesDirty();
        BuildingStationConnectionModule module = getModule(MCTPBuildingModules.STATION_CONNECTION);
        if (module != null)
        {
            module.markDirty();
        }
    }

    /**
     * Marks the trades as dirty, so that they will be re-sent to the client on the next update. This cascades to both the import and
     * export modules. This is useful when the user changes the trade settings, so that the client can receive the updated trade data.
     */
    public void markTradesDirty()
    {
        markDirty();
        BuildingStationImportModule imports = getModule(MCTPBuildingModules.IMPORTS);

        if (imports != null)
        {
            imports.markDirty();
        }

        BuildingStationExportModule exports = getModule(MCTPBuildingModules.EXPORTS);

        if (exports != null)
        {
            exports.markDirty();
        }
    }

    /**
     * Validates the stations that are connected to this station. Goes through all the stations in the list and checks if they are
     * still valid. Checks for the following conditions: - The server is not null. - The level is not null. - The colony is not null. -
     * The building is not null and is an instance of BuildingStation. If any of these conditions are not met, the station is removed
     * from the list.
     */
    protected void validateStations()
    {
        for (StationData remoteStation : this.stations.values())
        {
            MinecraftServer server = getColony().getWorld().getServer();
            ResourceKey<Level> dimension = remoteStation.getDimension();

            if (server == null || dimension == null)
            {
                removeStationData(remoteStation);
                BuildingStation.LOGGER.warn("Failed to validate station (no server): {} - removing it.", remoteStation);
                markTradesDirty();
                continue;
            }

            if (remoteStation.isAdapterEndpoint())
            {
                ITradeEndpoint endpoint = remoteStation.getEndpoint();
                if (endpoint == null)
                {
                    continue;
                }
                RouteConnectionResult adapterResult = getRouteConnectionResult(remoteStation);
                if (shouldAttemptConnection(remoteStation)
                    && adapterResult != null && adapterResult.connected && !adapterResult.hasUsableRouteData())
                {
                    routeConnectionResults.remove(remoteStation);
                    markTradesDirty();
                }
                continue;
            }

            Level level = server.getLevel(dimension);

            if (level == null)
            {
                removeStationData(remoteStation);
                BuildingStation.LOGGER.warn("Failed to validate station (no level): {} - removing it.", remoteStation);
                markTradesDirty();
                continue;
            }

            IColony stationColony = IColonyManager.getInstance().getIColony(level, remoteStation.getBuildingPosition());

            if (stationColony == null)
            {
                removeStationData(remoteStation);
                BuildingStation.LOGGER.warn("Failed to validate station (no colony): {} - removing it.", remoteStation);
                markTradesDirty();
                continue;
            }

            IBuilding building = stationColony.getServerBuildingManager().getBuilding(remoteStation.getBuildingPosition());

            if (building == null || !(building instanceof ITradeCapable))
            {
                removeStationData(remoteStation);
                BuildingStation.LOGGER.warn("Failed to validate station (no building): {} - removing it.", remoteStation);
                markTradesDirty();
                continue;
            }

            // Restore route connection information if not present (for example, after restoring from a save)
            RouteConnectionResult tcr = getRouteConnectionResult(remoteStation);
            if (!shouldAttemptConnection(remoteStation))
            {
                routeConnectionResults.remove(remoteStation);
                routeValidationQueue.remove(remoteStation);
            }
            else if (tcr != null && tcr.connected && !tcr.hasUsableRouteData())
            {
                TraceUtils.dynamicTrace(TRACE_STATION,
                    () -> LOGGER.info("Colony {} - connected route result between station {} and remote station {} has no reusable route data. Queuing rediscovery.",
                    building.getColony().getID(), building.getPosition(), remoteStation));
                routeConnectionResults.remove(remoteStation);
                markTradesDirty();
            }
        }
    }

    private void removeStationData(StationData station)
    {
        stations.remove(station.getDimensionalPosition());
        connectionAttempts.remove(station);
        routeConnectionResults.remove(station);
        routeValidationQueue.remove(station);
    }

    /**
     * Handles the spawning of tourists in the station, based on the current research level for tourists.
     * <p>If the station is open for business and the number of external citizens is less than the current tourism level multiplied by
     * the building level, a visitor is spawned and the recruitment interaction is triggered with the first name of the visitor.
     * <p>The time until the next visitor is determined by the current number of citizens in the colony, the maximum number of citizens
     * in the colony and the current building level.
     */
    private void handleTourists()
    {
        double tourismLevel =
            this.getColony().getResearchManager().getResearchEffects().getEffectStrength(MCTPResearchConstants.TOURISTS);

        if ((this.getBuildingLevel() > 0) && (externalCitizens.size() < tourismLevel * this.getBuildingLevel()) &&
            isOpenForBusiness() &&
            noVisitorTime <= 0)
        {
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info("Checking for station visitors, with a tourism level of {}.", tourismLevel));

            final IVisitorData visitorData = spawnVisitor();

            if (noVisitorTime > 0)
            {
                noVisitorTime -= 500;
            }

            if (visitorData != null && !CustomVisitorListener.chanceCustomVisitors(visitorData))
            {
                visitorData
                    .triggerInteraction(new RecruitmentInteraction(
                        Component.translatable("com.minecolonies.coremod.gui.chat.recruitstory" +
                            (this.getColony().getWorld().random.nextInt(MAX_STORY) + 1), visitorData.getName().split(" ")[0]),
                        ChatPriority.IMPORTANT));
            }

            noVisitorTime = colony.getWorld().getRandom().nextInt(3000) +
                (6000 / this.getBuildingLevel()) * colony.getCitizenManager().getCurrentCitizenCount() /
                    colony.getCitizenManager().getMaxCitizens();
        }
    }

    /**
     * Called every tick that the colony updates.
     * 
     * @param colony the colony that this building is a part of
     */
    @Override
    public void onColonyTick(@NotNull final IColony colony)
    {
        handleTourists();
        reconcileRegisteredEndpoints();
        validateStations();

        for (IBuildingModule module : this.modules)
        {
            if (module instanceof ITickingModule)
            {
                ((ITickingModule) module).onColonyTick(colony);
            }
        }
    }

    /**
     * Spawns a visitor citizen that can be recruited.
     */
    @Nullable
    public IVisitorData spawnVisitor()
    {
        final int recruitLevel = this.getColony().getWorld().random.nextInt(10 * this.getBuildingLevel()) + 15;
        final RecruitmentItemsListener.RecruitCost cost = RecruitmentItemsListener.getRandomRecruitCost(recruitLevel);
        if (cost == null)
        {
            return null;
        }

        final IVisitorData newCitizen = (IVisitorData) this.getColony().getVisitorManager().createAndRegisterCivilianData();
        newCitizen.setBedPos(this.getPosition());
        newCitizen.setHomeBuilding(this);
        newCitizen.getCitizenSkillHandler().init(recruitLevel);
        newCitizen.setRecruitCosts(cost.recruitItem());

        BlockPos spawnPos = BlockPosUtil.findSpawnPosAround(this.getColony().getWorld(), this.getPosition());
        if (spawnPos == null)
        {
            spawnPos = this.getPosition();
        }

        List<BlockPos> spawnPositions = new ArrayList<>(1);
        spawnPositions.add(spawnPos);

        this.getColony().getVisitorManager().spawnOrCreateCivilian(newCitizen, this.getColony().getWorld(), spawnPositions, true);
        if (newCitizen.getEntity().isPresent())
        {
            newCitizen.getEntity().get().setItemSlot(EquipmentSlot.HEAD, getHats(recruitLevel));
        }
        this.getColony().getEventDescriptionManager().addEventDescription(new VisitorSpawnedEvent(spawnPos, newCitizen.getName()));

        externalCitizens.add(newCitizen.getId());
        return newCitizen;
    }

    /**
     * Get the hat for the given recruit level.
     *
     * @param recruitLevel the input recruit level.
     * @return the itemstack for the boots.
     */
    private ItemStack getHats(final int recruitLevel)
    {
        ItemStack hat = null;

        switch (recruitLevel)
        {
            case 1:
                hat = new ItemStack(NullnessBridge.assumeNonnull(Items.LEATHER_HELMET));
                break;
            case 2:
                hat = new ItemStack(NullnessBridge.assumeNonnull(Items.IRON_HELMET));
                break;
            case 3:
                hat = new ItemStack(NullnessBridge.assumeNonnull(Items.GOLDEN_HELMET));
                break;
            case 4:
                hat = new ItemStack(NullnessBridge.assumeNonnull(Items.DIAMOND_HELMET));
                break;
            default:
                hat = ItemStack.EMPTY;
                break;
        }
        return hat;
    }

    /**
     * Gets the stationmaster (worker) assigned to this building.
     *
     * @return the stationmaster, or null if none is found.
     */
    public ICitizenData getStationmaster()
    {
        List<ICitizenData> employees =
            this.getModule(WorkerBuildingModule.class, m -> m.getJobEntry() == MCTPModJobs.stationmaster.get())
                .getAssignedCitizen();

        if (employees.isEmpty())
        {
            return null;
        }

        return employees.get(0);
    }

    /**
     * Returns true if the station is open for business, i.e. if it has a stationmaster assigned and they are working.
     * 
     * @return true if the station is open for business, false otherwise.
     */
    public boolean isOpenForBusiness()
    {
        ICitizenData stationmaster = getStationmaster();

        if (stationmaster == null)
        {
            return false;
        }

        final Optional<AbstractEntityCitizen> optionalEntityCitizen = stationmaster.getEntity();

        if (!optionalEntityCitizen.isPresent())
        {
            return false;
        }

        AbstractEntityCitizen stationmasterEntity = optionalEntityCitizen.get();

        IState workState = ((EntityCitizen) stationmasterEntity).getCitizenAI().getState();

        return CitizenAIState.WORKING.equals(workState);
    }

    /**
     * Serializes the state of the building to NBT, including the list of stations that this building is connected to.
     * The list of stations is stored in a ListTag with the key {@link #TAG_STATIONS}. Each station is represented by a CompoundTag
     * containing the state of the station, as returned by {@link StationData#toNBT(HolderLookup.Provider)}.
     * Additionally, the token used to identify the outpost resolver used by the train delivery AI is stored in a CompoundTag with the key
     * {@link #NBT_TDR_TOKEN}.
     * 
     * @param provider The holder lookup provider for item and block references.
     * @return The compound tag containing the serialized state of the building.
     */    
    @SuppressWarnings("null")
    @Override
    public CompoundTag serializeNBT(final HolderLookup.Provider provider)
    {
        CompoundTag compound = super.serializeNBT(provider);

        final ListTag stationTagList = new ListTag();

        for (Map.Entry<DimPos, StationData> entry : stations.entrySet())
        {
            if (entry.getValue() != null && !BlockPos.ZERO.equals(entry.getValue().getBuildingPosition()))
            {
                stationTagList.add(entry.getValue().toNBT());
            }
        }

        compound.put(TAG_STATIONS, stationTagList);
        compound.put(TAG_CONNECTION_RESULTS, serializeConnectionResults());
        ListTag attemptTagList = new ListTag();
        for (StationData station : connectionAttempts)
        {
            if (!BlockPos.ZERO.equals(station.getBuildingPosition()))
            {
                attemptTagList.add(station.toNBT());
            }
        }
        compound.put(TAG_CONNECTION_ATTEMPTS, attemptTagList);
        compound.put(NativeTradeTransactionLedger.NBT_TAG, tradeTransactionLedger.serializeNBT());

        if (trainDeliveryResolverToken != null)
        {
            CompoundTag outpostToken = StandardFactoryController.getInstance().serializeTag(provider, trainDeliveryResolverToken);

            if (outpostToken != null)
            {
                compound.put(NullnessBridge.assumeNonnull(NBT_TDR_TOKEN), outpostToken);
            }
        }

        return compound;
    }

    /**
     * Restores the building from NBT and schedules a save if invalid station entries are discarded.
     * 
     * @param provider The holder lookup provider for item and block references.
     * @param compound The compound tag containing the serialized state of the building.
     */
    @Override
    public void deserializeNBT(Provider provider, CompoundTag compound)
    {
        super.deserializeNBT(provider, compound);

        stations.clear();
        routeConnectionResults.clear();
        connectionAttempts.clear();
        routeValidationQueue.clear();
        tradeTransactionLedger.deserializeNBT(compound.getCompound(NativeTradeTransactionLedger.NBT_TAG), getColony().getDay());

        boolean discardedInvalidStation = false;
        ListTag stationTagList = compound.getList(TAG_STATIONS, Tag.TAG_COMPOUND);
        for (int i = 0; i < stationTagList.size(); ++i)
        {
            CompoundTag stationTag = stationTagList.getCompound(i);
            StationData contents = StationData.fromNBT(stationTag);
            if (contents != null)
            {
                // MCTradePostMod.LOGGER.warn("Deserialized station data {} from tag: {}", contents, stationTag);
                addStation(contents);
            }
            else
            {
                MCTradePostMod.LOGGER.warn("Failed to deserialize station data from tag: {}", stationTag);
                discardedInvalidStation = true;
            }
        }
        if (deserializeConnectionResults(compound.getList(TAG_CONNECTION_RESULTS, Tag.TAG_COMPOUND)))
        {
            discardedInvalidStation = true;
        }

        if (compound.contains(TAG_CONNECTION_ATTEMPTS, Tag.TAG_LIST))
        {
            ListTag attemptTagList = compound.getList(TAG_CONNECTION_ATTEMPTS, Tag.TAG_COMPOUND);
            for (int i = 0; i < attemptTagList.size(); i++)
            {
                StationData station = StationData.fromNBT(attemptTagList.getCompound(i));
                if (station != null)
                {
                    connectionAttempts.add(station);
                }
                else
                {
                    discardedInvalidStation = true;
                }
            }
        }
        else
        {
            for (Map.Entry<StationData, RouteConnectionResult> entry : routeConnectionResults.entrySet())
            {
                if (entry.getValue() != null && entry.getValue().isConnected())
                {
                    connectionAttempts.add(entry.getKey());
                }
            }
        }

        if (compound.contains(NBT_TDR_TOKEN))
        {
            trainDeliveryResolverToken =
                StandardFactoryController.getInstance().deserializeTag(provider, compound.getCompound(NBT_TDR_TOKEN));
        }

        if (discardedInvalidStation)
        {
            markDirty();
        }
    }

    /**
     * Serializes the current building state for its client view, including known stations, connection status, transport modes, and
     * non-origin route dimensions, and external endpoint wake eligibility.
     *
     * @param buf      The buffer to serialize the state of the building into.
     * @param fullSync Whether or not to serialize the full state of the building, or just the delta.
     */
    @SuppressWarnings("null")
    @Override
    public void serializeToView(@NotNull final RegistryFriendlyByteBuf buf, final boolean fullSync)
    {
        super.serializeToView(buf, fullSync);
        buf.writeInt(stations.size());
        for (final Entry<DimPos, StationData> station : stations.entrySet())
        {
            boolean attemptConnection = shouldAttemptConnection(station.getValue());
            buf.writeNbt(station.getValue().toNBT());
            buf.writeBoolean(attemptConnection);
            ITradeEndpoint endpoint = station.getValue().getEndpoint();
            Component displayName = endpoint == null ? null : endpoint.getTradeEndpointDisplayName();
            TradeEndpointDescriptor descriptor = station.getValue().isAdapterEndpoint()
                ? TradeEndpointRegistry.getDescriptor(station.getValue().getGlobalPosition()) : null;
            if (displayName == null && descriptor != null)
            {
                displayName = Component.literal(descriptor.displayName());
            }
            if (displayName == null)
            {
                displayName = Component.literal("Trade endpoint at " + station.getValue().getDimension().location() + " "
                    + station.getValue().getBuildingPosition().toShortString());
            }
            ComponentSerialization.STREAM_CODEC.encode(buf, displayName);
            TradeEndpointAvailability availability = endpoint == null
                ? TradeEndpointAvailability.UNAVAILABLE
                : endpoint.isOpenForTrade() ? TradeEndpointAvailability.OPEN : TradeEndpointAvailability.CLOSED;
            buf.writeEnum(availability);
            TradeEndpointWakeProvider wakeProvider = TradeEndpointWakeProviders.find(descriptor);
            RouteConnectionResult wakeRoute = getRouteConnectionResult(station.getValue());
            buf.writeBoolean(wakeProvider != null && availability != TradeEndpointAvailability.OPEN
                && wakeRoute != null && wakeRoute.isConnected()
                && attemptConnection && getColony().getWorld() instanceof ServerLevel serverLevel
                && wakeProvider.mayWake(serverLevel.getServer(), descriptor, new StationData(this)));
            List<TradeEndpointImportOffer> offers = endpoint != null && station.getValue().isAdapterEndpoint()
                ? endpoint.getImportOffers() : List.of();
            buf.writeVarInt(offers.size());
            for (TradeEndpointImportOffer offer : offers)
            {
                buf.writeUUID(offer.offerId());
                Utils.serializeCodecMess(buf, offer.item().getItemStack());
                buf.writeVarInt(offer.price());
                buf.writeVarInt(offer.quantity());
                buf.writeVarInt(offer.revision());
                Component description = offer.description();
                buf.writeBoolean(description != null);
                if (description != null)
                {
                    ComponentSerialization.STREAM_CODEC.encode(buf, description);
                }
            }
        }

        buf.writeInt(routeConnectionResults.size());

        for (final Map.Entry<StationData, RouteConnectionResult> e : routeConnectionResults.entrySet())
        {
            buf.writeNbt(e.getKey().toNBT());       // key
            buf.writeBoolean(e.getValue().connected);     // value
            TradeRoute route = e.getValue().getRoute();
            List<TradeRoute.SegmentType> modes = route == null ? List.of() : route.transportModes();
            buf.writeVarInt(modes.size());
            for (TradeRoute.SegmentType mode : modes)
            {
                if (mode == null)
                {
                    continue;
                }

                buf.writeEnum(mode);
            }

            List<ResourceKey<Level>> dimensions = route == null
                ? List.of()
                : route.traversedDimensions(getColony().getWorld().dimension());

            buf.writeVarInt(dimensions.size());

            for (ResourceKey<Level> dimension : dimensions)
            {
                buf.writeResourceLocation(dimension.location());
            }
            RouteFailureDiagnostic failure = e.getValue().failureDiagnostic;
            buf.writeBoolean(failure != null);
            if (failure != null)
            {
                DimPos.STREAM_CODEC.encode(buf, failure.position());
                buf.writeEnum(failure.attemptedMode());
                buf.writeEnum(failure.reason());
            }
        }
    }

    /**
     * Records the route connection result for a given station.
     *
     * @param stationData The station data for which the route connection result is being recorded.
     * @param result      The result of the route connection, which includes whether the connection is successful, the closest point on
     *                    the track, and the path of the route connection.
     */
    public void putRouteConnectionResult(StationData stationData, RouteConnectionResult result)
    {
        routeConnectionResults.put(stationData, result);
        BuildingStationConnectionModule module = this.getModule(MCTPBuildingModules.STATION_CONNECTION);
        if (module != null)
        {
            module.markDirty();
        }
        markDirty();
    }

    /**
     * Serializes cached route connection results so station connection status and dimension-aware routes survive restarts.
     *
     * @return NBT list containing connection results keyed by station data
     */
    @SuppressWarnings("null")
    private @Nonnull ListTag serializeConnectionResults()
    {
        ListTag list = new ListTag();
        for (Map.Entry<StationData, RouteConnectionResult> entry : routeConnectionResults.entrySet())
        {
            StationData stationData = entry.getKey();
            RouteConnectionResult result = entry.getValue();
            if (stationData == null || result == null || BlockPos.ZERO.equals(stationData.getBuildingPosition()))
            {
                continue;
            }

            CompoundTag tag = new CompoundTag();
            tag.put(TAG_CONNECTION_STATION, stationData.toNBT());
            tag.putBoolean(TAG_CONNECTION_CONNECTED, result.connected);
            tag.putLong(TAG_CONNECTION_LAST_CHECKED, result.lastChecked);
            tag.putInt(TAG_CONNECTION_DISCOVERY_FAILURES, result.getConsecutiveDiscoveryFailures());

            if (result.closestPoint != null)
            {
                BlockPosUtil.write(tag, TAG_CONNECTION_CLOSEST, result.closestPoint);
            }

            TradeRoute route = result.getRoute();

            if (route != null)
            {
                tag.put(TAG_CONNECTION_ROUTE, writeRoute(route));
            }
            if (result.externalAdmissionAnchor != null)
            {
                BlockPosUtil.write(tag, TAG_CONNECTION_EXTERNAL_ANCHOR, result.externalAdmissionAnchor);
            }

            if (result.failureDiagnostic != null)
            {
                CompoundTag failureTag = new CompoundTag();
                failureTag.put(TAG_FAILURE_POSITION, writeDimPos(result.failureDiagnostic.position()));
                failureTag.putString(TAG_FAILURE_MODE, result.failureDiagnostic.attemptedMode().name());
                failureTag.putString(TAG_FAILURE_REASON, result.failureDiagnostic.reason().name());
                tag.put(TAG_CONNECTION_FAILURE, failureTag);
            }

            list.add(tag);
        }
        return list;
    }

    /**
     * Restores cached route connection results from NBT.
     *
     * @param list serialized connection-result list
     * @return whether a result was discarded because its station data was invalid
     */
    @SuppressWarnings("null")
    private boolean deserializeConnectionResults(ListTag list)
    {
        boolean discardedInvalidStation = false;
        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag tag = list.getCompound(i);
            StationData stationData = StationData.fromNBT(tag.getCompound(TAG_CONNECTION_STATION));
            if (stationData == null)
            {
                MCTradePostMod.LOGGER.warn("Skipping connection result with invalid station data: {}", tag);
                discardedInvalidStation = true;
                continue;
            }

            boolean connected = tag.getBoolean(TAG_CONNECTION_CONNECTED);
            long lastChecked = tag.getLong(TAG_CONNECTION_LAST_CHECKED);
            BlockPos closest = tag.contains(TAG_CONNECTION_CLOSEST, Tag.TAG_COMPOUND)
                ? BlockPosUtil.read(tag, TAG_CONNECTION_CLOSEST)
                : stationData.getBuildingPosition();
            List<BlockPos> path = readBlockPosList(tag.getList(TAG_CONNECTION_PATH, Tag.TAG_COMPOUND));
            TradeRoute route = tag.contains(TAG_CONNECTION_ROUTE, Tag.TAG_COMPOUND)
                ? readRoute(tag.getCompound(TAG_CONNECTION_ROUTE))
                : null;
            if (route == null && !path.isEmpty())
            {
                route = TradeRoute.singleDimension(stationData.getDimension(), path);
            }
            RouteFailureDiagnostic failure = readFailureDiagnostic(tag.getCompound(TAG_CONNECTION_FAILURE));

            RouteConnectionResult result = new RouteConnectionResult(connected, closest, route, lastChecked, failure);
            if (tag.contains(TAG_CONNECTION_EXTERNAL_ANCHOR, Tag.TAG_COMPOUND))
            {
                result.externalAdmissionAnchor = BlockPosUtil.read(tag, TAG_CONNECTION_EXTERNAL_ANCHOR);
            }
            result.setConsecutiveDiscoveryFailures(tag.getInt(TAG_CONNECTION_DISCOVERY_FAILURES));
            routeConnectionResults.put(stationData, result);
        }
        return discardedInvalidStation;
    }

    private static RouteFailureDiagnostic readFailureDiagnostic(CompoundTag tag)
    {
        if (tag == null || !tag.contains(TAG_FAILURE_POSITION, Tag.TAG_COMPOUND))
        {
            return null;
        }
        DimPos position = readDimPos(tag.getCompound(TAG_FAILURE_POSITION));
        if (position == null)
        {
            return null;
        }
        try
        {
            TradeRoute.SegmentType mode = TradeRoute.SegmentType.valueOf(tag.getString(TAG_FAILURE_MODE));
            FailureKind reason = FailureKind.valueOf(tag.getString(TAG_FAILURE_REASON));
            return new RouteFailureDiagnostic(position, mode, reason);
        }
        catch (IllegalArgumentException exception)
        {
            return null;
        }
    }

    /**
     * Writes a block position list to NBT.
     *
     * @param positions positions to serialize
     * @return list tag containing block positions
     */
    private static @Nonnull ListTag writeBlockPosList(List<BlockPos> positions)
    {
        ListTag list = new ListTag();
        if (positions == null)
        {
            return list;
        }

        for (BlockPos pos : positions)
        {
            if (pos == null)
            {
                continue;
            }
            CompoundTag posTag = new CompoundTag();
            BlockPosUtil.write(posTag, TAG_DIMPOS_POS, pos);
            list.add(posTag);
        }
        return list;
    }

    /**
     * Reads a block position list from NBT.
     *
     * @param list serialized block positions
     * @return deserialized block positions
     */
    private static List<BlockPos> readBlockPosList(ListTag list)
    {
        List<BlockPos> positions = new ArrayList<>();
        for (int i = 0; i < list.size(); i++)
        {
            BlockPos pos = BlockPosUtil.read(list.getCompound(i), TAG_DIMPOS_POS);
            if (pos != null)
            {
                positions.add(pos);
            }
        }
        return positions;
    }

    /**
     * Serializes a dimension-aware trade route.
     *
     * @param route route to serialize
     * @return compound tag containing route segments
     */
    @SuppressWarnings("null")
    private static @Nonnull CompoundTag writeRoute(TradeRoute route)
    {
        CompoundTag routeTag = new CompoundTag();
        ListTag segmentList = new ListTag();
        for (TradeRoute.Segment segment : route.segments())
        {
            CompoundTag segmentTag = new CompoundTag();
            segmentTag.putString(TAG_ROUTE_SEGMENT_TYPE, segment.type().name());
            segmentTag.putString(BuildingUtil.TAG_DIMENSION, segment.dimension().location().toString());
            segmentTag.put(TAG_CONNECTION_PATH, writeBlockPosList(segment.path()));
            if (segment.transferFrom() != null)
            {
                segmentTag.put(TAG_ROUTE_SEGMENT_TRANSFER_FROM, writeDimPos(segment.transferFrom()));
            }
            if (segment.transferTo() != null)
            {
                segmentTag.put(TAG_ROUTE_SEGMENT_TRANSFER_TO, writeDimPos(segment.transferTo()));
            }
            segmentList.add(segmentTag);
        }
        routeTag.put(TAG_ROUTE_SEGMENTS, segmentList);
        return routeTag;
    }

    /**
     * Deserializes a dimension-aware trade route.
     *
     * @param routeTag serialized route tag
     * @return restored route, or null when no valid segments were found
     */
    @SuppressWarnings("null")
    private static TradeRoute readRoute(CompoundTag routeTag)
    {
        List<TradeRoute.Segment> segments = new ArrayList<>();
        ListTag segmentList = routeTag.getList(TAG_ROUTE_SEGMENTS, Tag.TAG_COMPOUND);
        for (int i = 0; i < segmentList.size(); i++)
        {
            CompoundTag segmentTag = segmentList.getCompound(i);
            TradeRoute.SegmentType type;
            try
            {
                type = TradeRoute.SegmentType.valueOf(segmentTag.getString(TAG_ROUTE_SEGMENT_TYPE));
            }
            catch (IllegalArgumentException exception)
            {
                LOGGER.warn("Skipping unknown route segment type '{}'.", segmentTag.getString(TAG_ROUTE_SEGMENT_TYPE));
                continue;
            }
            if (type == TradeRoute.SegmentType.TRANSFER)
            {
                DimPos from = readDimPos(segmentTag.getCompound(TAG_ROUTE_SEGMENT_TRANSFER_FROM));
                DimPos to = readDimPos(segmentTag.getCompound(TAG_ROUTE_SEGMENT_TRANSFER_TO));
                if (from != null && to != null)
                {
                    segments.add(TradeRoute.Segment.transfer(from, to));
                }
            }
            else if (type == TradeRoute.SegmentType.DOCK)
            {
                ResourceKey<Level> dimension = readDimension(segmentTag.getString(BuildingUtil.TAG_DIMENSION));
                List<BlockPos> path = readBlockPosList(segmentTag.getList(TAG_CONNECTION_PATH, Tag.TAG_COMPOUND));
                if (dimension != null && !path.isEmpty())
                {
                    segments.add(TradeRoute.Segment.dock(dimension, path.getFirst()));
                }
            }
            else if (type == TradeRoute.SegmentType.INTERCHANGE)
            {
                ResourceKey<Level> dimension = readDimension(segmentTag.getString(BuildingUtil.TAG_DIMENSION));
                List<BlockPos> path = readBlockPosList(segmentTag.getList(TAG_CONNECTION_PATH, Tag.TAG_COMPOUND));
                if (dimension != null && !path.isEmpty())
                {
                    segments.add(TradeRoute.Segment.interchange(dimension, path.getFirst()));
                }
            }
            else if (type == TradeRoute.SegmentType.MOORING)
            {
                ResourceKey<Level> dimension = readDimension(segmentTag.getString(BuildingUtil.TAG_DIMENSION));
                List<BlockPos> path = readBlockPosList(segmentTag.getList(TAG_CONNECTION_PATH, Tag.TAG_COMPOUND));
                if (dimension != null && !path.isEmpty())
                {
                    segments.add(TradeRoute.Segment.mooring(dimension, path.getFirst()));
                }
            }
            else if (type == TradeRoute.SegmentType.AIR_TRANSIT)
            {
                ResourceKey<Level> dimension = readDimension(segmentTag.getString(BuildingUtil.TAG_DIMENSION));
                List<BlockPos> path = readBlockPosList(segmentTag.getList(TAG_CONNECTION_PATH, Tag.TAG_COMPOUND));
                if (dimension != null && path.size() >= 2)
                {
                    segments.add(TradeRoute.Segment.airTransit(dimension, path.getFirst(), path.getLast()));
                }
            }
            else
            {
                ResourceKey<Level> dimension = readDimension(segmentTag.getString(BuildingUtil.TAG_DIMENSION));
                List<BlockPos> path = readBlockPosList(segmentTag.getList(TAG_CONNECTION_PATH, Tag.TAG_COMPOUND));
                if (dimension != null && !path.isEmpty())
                {
                    segments.add(TradeRoute.Segment.traversable(type, dimension, path));
                }
            }
        }
        return segments.isEmpty() ? null : new TradeRoute(segments);
    }

    /**
     * Serializes a dimensional block position.
     *
     * @param dimPos position to serialize
     * @return compound tag containing dimension and block position
     */
    @SuppressWarnings("null")
    private static @Nonnull CompoundTag writeDimPos(DimPos dimPos)
    {
        CompoundTag tag = new CompoundTag();
        tag.putString(BuildingUtil.TAG_DIMENSION, dimPos.dimension().location().toString());
        BlockPosUtil.write(tag, TAG_DIMPOS_POS, dimPos.pos());
        return tag;
    }

    /**
     * Deserializes a dimensional block position.
     *
     * @param tag serialized dimensional position
     * @return restored dimensional position, or null when incomplete
     */
    private static DimPos readDimPos(CompoundTag tag)
    {
        if (tag == null || !tag.contains(BuildingUtil.TAG_DIMENSION))
        {
            return null;
        }
        BlockPos pos = BlockPosUtil.read(tag, TAG_DIMPOS_POS);
        if (pos == null)
        {
            return null;
        }
        ResourceKey<Level> dimension = readDimension(tag.getString(BuildingUtil.TAG_DIMENSION));
        return dimension == null ? null : new DimPos(dimension, pos);
    }

    /**
     * Reads a level resource key from a serialized dimension id.
     *
     * @param dimension serialized dimension id
     * @return level resource key
     */
    @SuppressWarnings("null")
    private static ResourceKey<Level> readDimension(String dimension)
    {
        if (dimension == null || dimension.isBlank())
        {
            return null;
        }
        return ResourceKey.create(NullnessBridge.assumeNonnull(Registries.DIMENSION), ResourceLocation.parse(dimension));
    }

    /**
     * Retrieves the route connection result for a given station data object.
     *
     * @param stationData The station data for which the route connection result is being retrieved.
     * @return The route connection result, which includes whether the connection is successful, the closest point on the track, and
     *         the path of the route connection.
     */
    public RouteConnectionResult getRouteConnectionResult(StationData stationData)
    {
        return routeConnectionResults.get(stationData);
    }

    /**
     * Retrieves the physical route-search starting position for this station. If there is no starting point
     * specified, the position of the building itself is returned. If there are multiple starting points specified in the building's
     * NBT, the first one is used. A warning will be logged if there are multiple starting points found.
     * 
     * @return route-search starting position
     */
    public BlockPos getRouteStartPosition()
    {
        List<BlockPos> locations = getLocationsFromTag(STATION_START);
        if (locations.isEmpty())
        {
            return this.getPosition();
        }
        else if (locations.size() > 1)
        {
            MCTradePostMod.LOGGER.warn("More than one station start location found, using the first one.");
        }
        return locations.get(0);
    }

    /**
     * Adds a payment request to the queue. The request will be processed on the next call to {@link #removePaymentRequest()}.
     * 
     * @param amount the amount of the payment request.
     */
    public void addPaymentRequest(Integer amount)
    {
        paymentRequests.add(amount);
    }

    /**
     * Retrieves and removes the next payment request from the queue.
     * 
     * @return the amount of the next payment request, or null if there are no more requests.
     */
    public Integer removePaymentRequest()
    {
        return paymentRequests.poll();
    }

    /**
     * Completes a shipment of goods from this station to another station specified by the export data. This method will add the goods
     * to the remote station's inventory or drop them on the ground if the inventory is full. It will also add the payment to the local
     * station's inventory or drop it on the ground if the inventory is full. Additionally, it will give experience to the worker at
     * the remote station.
     * 
     * @param exportData the export data containing the station to ship to, the item to ship, and the cost of shipping.
     */
    @SuppressWarnings("null")
    public void completeExport(ExportData exportData)
    {
        if (exportData.isReverse())
        {
            completeReturnExport(exportData);
            return;
        }
        if (exportData.isExternalSourcePurchase())
        {
            completeExternalSourcePurchase(exportData);
            return;
        }

        ITradeEndpoint remoteEndpoint = exportData.getDestinationStationData().getEndpoint();
        if (remoteEndpoint == null)
        {
            BuildingStationExportModule exports = getModule(MCTPBuildingModules.EXPORTS);
            if (exportData.getDestinationStationData().isAdapterEndpoint())
            {
                TraceUtils.dynamicTrace(TRACE_STATION,
                    () -> LOGGER.info("Shipment {} is waiting for its destination endpoint to register.", exportData.getShipmentId()));
                exportData.setSettlementPending(true);
                exportData.discardCart();
                markTradesDirty();
                return;
            }

            StationData removedDestination = exportData.getDestinationStationData();
            if (exports != null)
            {
                exports.removeExport(exportData);
            }
            removeStationData(removedDestination);
            markTradesDirty();
            return;
        }

        TraceUtils.dynamicTrace(TRACE_STATION,
            () -> LOGGER.info("Shipment completed of {} for {} at {}",
                exportData.getTradeItem().getItem(),
                exportData.getCost(),
                remoteEndpoint.getTradeEndpointIdentity().pos()));

        @Nonnull ItemStack finalPayment = NullnessBridge.assumeNonnull(ItemStack.EMPTY);

        if (exportData.getCost() > 0)
        {
            Item coinItem = BuildingMarketplace.tradeCurrency();
            finalPayment = new ItemStack(NullnessBridge.assumeNonnull(coinItem), exportData.getCost());
        }

        if (exportData.isLegacyPaymentDebited() && remoteEndpoint instanceof ITradeCapable nativeEndpoint
            && nativeEndpoint.getTradeTransactionLedger() != null)
        {
            nativeEndpoint.getTradeTransactionLedger().adoptLegacyReservation(nativeEndpoint,
                exportData.getTransactionId(), exportData.getCost());
            exportData.setPaymentReserved(true);
            exportData.setLegacyPaymentDebited(false);
            markTradesDirty();
        }

        TradeEndpointShipment endpointShipment = exportData.createEndpointShipment(new StationData(this));
        if (!exportData.isShipmentAccepted())
        {
            if (!remoteEndpoint.acceptShipment(endpointShipment))
            {
                if (exportData.getDestinationStationData().isAdapterEndpoint())
                {
                    return;
                }
                remoteEndpoint.releasePayment(exportData.getTransactionId(), exportData.getCost());
                MCTPInventoryUtils.insertOrDropByQuantity(this, exportData.getTradeItem());
                exportData.setShipDistance(-1);
                exportData.discardCart();
                exportData.resetTransactionState();
                markTradesDirty();
                return;
            }
            exportData.setShipmentAccepted(true);
            markTradesDirty();
        }

        if (!exportData.isPaymentSettled())
        {
            if (!remoteEndpoint.commitPayment(exportData.getTransactionId(), exportData.getCost()))
            {
                return;
            }
            if (InventoryUtils.addItemStackToItemHandler(this.getItemHandlerCap(), finalPayment))
            {
                if (remoteEndpoint instanceof ITradeCapable nativeEndpoint)
                {
                    nativeEndpoint.onShipmentReceived(exportData);
                }
            }
            else
            {
                ServerLevel level = (ServerLevel) this.getColony().getWorld();
                BlockPos dropPos = this.getPosition();

                if (level == null || dropPos == null) return;

                MCTPInventoryUtils.dropItemsInWorld(level, dropPos, finalPayment);
            }
            exportData.setPaymentSettled(true);
            exportData.setPaymentReserved(false);

            int shipmentCountdown = exportData.getShipmentCountdown();
            if (shipmentCountdown > 0)
            {
                exportData.setShipmentCountdown(shipmentCountdown - 1);
            }
            StatsUtil.trackStatByName(this,
                EXPORTS_SHIPPED,
                exportData.getTradeItem().getItemStack().getHoverName(),
                exportData.getQuantity());
            if (remoteEndpoint instanceof ITradeCapable nativeEndpoint)
            {
                StatsUtil.trackStatByName(nativeEndpoint,
                    IMPORTS_RECEIVED,
                    exportData.getTradeItem().getItemStack().getHoverName(),
                    exportData.getQuantity());
            }
            markTradesDirty();
        }

        ITradeCapable exporter = exportData.isReverse() ? exportData.getSourceStation() : this;
        ITradeCapable importer = exportData.isReverse() ? this
            : remoteEndpoint instanceof ITradeCapable nativeEndpoint ? nativeEndpoint : null;

        boolean isInterColonyStationTrade = exporter instanceof BuildingStation
            && importer instanceof BuildingStation
            && exporter.getColony().getID() != importer.getColony().getID();

        if (isInterColonyStationTrade)
        {
            if (exporter !=  null)
            {
                AdvancementUtils.TriggerAdvancementPlayersForColony(exporter.getColony(),
                    player -> {
                        if (player == null)
                        {
                            return;
                        }
                        MCTPAdvancementTriggers.EXPORTER.get().trigger(player);
                    });

                if (exportData.usesAirship())
                {
                    AdvancementUtils.TriggerAdvancementPlayersForColony(exporter.getColony(),
                        player -> {
                            if (player == null)
                            {
                                return;
                            }
                            MCTPAdvancementTriggers.EXPRESS_DELIVERY.get().trigger(player);
                        });
                }
            }

            AdvancementUtils.TriggerAdvancementPlayersForColony(importer.getColony(),
                player -> {
                    if (player == null)
                    {
                        return;
                    }
                    MCTPAdvancementTriggers.IMPORTER.get().trigger(player);
                });
        }

        remoteEndpoint.onShipmentDelivered(endpointShipment);
        this.onShipmentDelivered(exportData);

        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Resetting export."));

        exportData.setSettlementPending(false);
        exportData.setShipDistance(-1);
        exportData.resetTransactionState();
        if (!shouldAttemptConnection(exportData.getDestinationStationData()))
        {
            routeConnectionResults.remove(exportData.getDestinationStationData());
        }
        GhostCartEntity cart = exportData.getCart();
        if (cart != null)
        {
            cart.discard();
            exportData.setCart(null);
        }
    }

    /**
     * Completes cargo insertion, native buyer payment, and external seller settlement for an inbound endpoint purchase.
     * Inventory overflow intentionally uses the native insert-or-drop behavior.
     *
     * @param shipment inbound external-source shipment
     */
    private void completeExternalSourcePurchase(ExportData shipment)
    {
        StationData sourceData = shipment.getSourceStationData();
        ITradeEndpoint source = sourceData == null ? null : sourceData.getEndpoint();
        if (source == null)
        {
            return;
        }
        TradeEndpointShipment endpointShipment = shipment.createEndpointShipment(new StationData(this));
        if (!shipment.isShipmentAccepted())
        {
            if (!acceptShipment(endpointShipment))
            {
                return;
            }
            shipment.setShipmentAccepted(true);
            onShipmentReceived(shipment);
            StatsUtil.trackStatByName(this,
                IMPORTS_RECEIVED,
                shipment.getTradeItem().getItemStack().getHoverName(),
                shipment.getQuantity());
            markTradesDirty();
        }
        if (!shipment.isPaymentSettled())
        {
            if (!commitPayment(shipment.getTransactionId(), shipment.getCost()))
            {
                return;
            }
            shipment.setPaymentSettled(true);
            shipment.setPaymentReserved(false);
            markTradesDirty();
        }
        if (!shipment.isSellerPaymentNotified())
        {
            TradeEndpointSourceResult result = source.settleExportPayment(shipment.getTransactionId(), shipment.getCost());
            if (!result.isSuccessful())
            {
                if (!result.isRetryable())
                {
                    shipment.setSettlementBlocked(true);
                    markTradesDirty();
                    LOGGER.warn("External seller payment settlement failed for a non-temporary reason for shipment {} transaction {} "
                            + "from endpoint {} at price {}: {}. Automatic settlement paused with cargo and payment state preserved.",
                        shipment.getShipmentId(), shipment.getTransactionId(), source.getTradeEndpointIdentity(),
                        shipment.getCost(), result);
                }
                return;
            }
            shipment.setSellerPaymentNotified(true);
            onShipmentDelivered(endpointShipment);
            shipment.setShipmentCountdown(0);
            shipment.setSettlementPending(false);
            shipment.setShipDistance(-1);
            shipment.discardCart();
            markTradesDirty();
        }
    }

    /**
     * Completes escrowed outpost cargo at its main-station processing owner. This path is intentionally separate from ordinary
     * station trade so it cannot affect payment, inventory removal, or recurring-export behavior.
     *
     * @param exportData return shipment to complete
     */
    private void completeReturnExport(ExportData exportData)
    {
        if (exportData.getReturnShipmentState() == ExportData.ReturnShipmentState.DELIVERED)
        {
            getModule(MCTPBuildingModules.EXPORTS).removeExport(exportData);
            return;
        }

        exportData.setReturnShipmentState(ExportData.ReturnShipmentState.DELIVERED);
        MCTPInventoryUtils.insertOrDropByQuantity(this, exportData.getTradeItem());
        StatsUtil.trackStatByName(this,
            IMPORTS_RECEIVED,
            exportData.getTradeItem().getItemStack().getHoverName(),
            exportData.getQuantity());

        onShipmentReceived(exportData);
        ITradeCapable source = exportData.getSourceStation();
        if (source != null)
        {
            StatsUtil.trackStatByName(source,
                EXPORTS_SHIPPED,
                exportData.getTradeItem().getItemStack().getHoverName(),
                exportData.getQuantity());
            source.onShipmentDelivered(exportData);
        }

        exportData.discardCart();
        getModule(MCTPBuildingModules.EXPORTS).removeExport(exportData);
        markTradesDirty();
    }

    /**
     * Called when a shipment is delivered to this station. If the shipment has an associated request token, the request is resolved.
     * Additionally, all assigned citizens at this station receive 1 experience point.
     * 
     * @param shipmentSent the export data containing the shipment that was delivered.
     */
    @Override
    public void onShipmentDelivered(ExportData shipmentSent)
    {
        if (shipmentSent.getRequestToken() != null)
        {
            IRequest<?> associatedRequest = null;

            try
            {
                IRequestManager requestManager = this.getColony().getRequestManager();
                associatedRequest = requestManager.getRequestForToken(shipmentSent.getRequestToken());

                if (associatedRequest != null)
                {
                    resolveRequest(associatedRequest, true);
                }
            }
            catch (Exception e)
            {
                TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                    () -> LOGGER.info("Request for token {} no longer valid (possibly cancelled while shipping).",
                        shipmentSent.getRequestToken(),
                        e));
            }
        }

        for (ICitizenData citizen : getAllAssignedCitizen())
        {
            if (!citizen.getEntity().isEmpty())
            {
                citizen.getEntity().get().getCitizenExperienceHandler().addExperience(1);
            }
        }
    }

    /**
     * Called when a shipment has been received at this building. This method is used to call for a pickup for the received items. If
     * the building is an outpost, it will call for a pickup for the full amount of the shipment. If the building is not an outpost, it
     * will call for a pickup for each stack of the shipment, up to the max stack size of the item.
     * 
     * @param itemShipped the shipment that was received
     */
    @Override
    public void onShipmentReceived(ExportData shipmentReceived)
    {
        boolean calledForPickup = false;
        int pickupAmount = shipmentReceived.getQuantity();
        while (pickupAmount > 0)
        {
            int thisPickup = 0;
            if (pickupAmount > shipmentReceived.getTradeItem().getItemStack().getMaxStackSize())
            {
                thisPickup = shipmentReceived.getTradeItem().getItemStack().getMaxStackSize();
            }
            else
            {
                thisPickup = pickupAmount;
            }
            pickupAmount -= thisPickup;

            Item item = shipmentReceived.getTradeItem().getItemStack().getItem();
            
            IToken<?> token = item == null ? null : BuildingUtil.bringThisToTheWarehouse(this, new ItemStack(item, thisPickup));

            if (token != null)
            {
                calledForPickup = true;
            }
        }

        if (calledForPickup)
        {
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info("Calling for pickup for {} at {}", this.getBuildingDisplayName(), this.getPosition()));
        }

        if (!this.getAllAssignedCitizen().isEmpty())
        {
            ICitizenData worker = this.getStationmaster();

            if (worker != null && !worker.getEntity().isEmpty())
            {
                worker.getEntity().get().getCitizenExperienceHandler().addExperience(shipmentReceived.getCost());
            }
        }
    }

    /**
     * Returns a list of connected outpost buildings. A connected outpost is defined as one which is connected to this station by a
     * track, and is part of the same colony as this station.
     * 
     * @return a list of connected outpost buildings
     */
    public List<BuildingOutpost> findConnectedOutposts()
    {
        List<BuildingOutpost> outposts = new ArrayList<>();
        for (StationData stationData : routeConnectionResults.keySet())
        {
            RouteConnectionResult connectionResult = routeConnectionResults.get(stationData);

            if (connectionResult.isConnected() && stationData.getStation() instanceof BuildingOutpost outpost &&
                this.getColony().getID() == outpost.getColony().getID() && outpost.getBuildingLevel() >= 1)
            {
                outposts.add(outpost);
            }
        }
        return outposts;
    }

    /**
     * Analyzes all requests from connected outposts and attempts to resolve them. If a request is in the CREATED or ASSIGNED state, it
     * checks if the outpost has a qualifying item to ship. If so, it initiates a shipment and sets the request state to RESOLVED. If
     * no qualifying item is found, it echoes the request to the stationmaster and sets the request state to ASSIGNED. If the request
     * is already in progress, it does nothing. This method is called as needed by the worker's AI.
     */
    public void handleOutpostRequests()
    {
        final WarehouseRequestQueueModule module = this.getModule(BuildingModules.WAREHOUSE_REQUEST_QUEUE);
        if (module == null)
        {
            LOGGER.error("No request queue module found on station: {}", this.getBuildingDisplayName());
            return;
        }

        ICitizenData stationmaster = getStationmaster();

        if (stationmaster == null)
        {
            // Cannot do work (no station master)
            return;
        }

        /**
         * List of requests that have been removed from the queue.
         */
        final List<IToken<?>> handledRequestList = new ArrayList<>();

        final IStandardRequestManager requestManager = (IStandardRequestManager) this.getColony().getRequestManager();

        final List<IToken<?>> openTaskList = module.getMutableRequestList();
        final List<IToken<?>> reqsToRemove = new ArrayList<>();

        TraceUtils.dynamicTrace(TRACE_STATION,
            () -> LOGGER.info("Colony {} - Analyzing {} tasks for station: {} in colony {}.",
                getColony().getID(),
                openTaskList.size(),
                this.getBuildingDisplayName(),
                this.getColony().getID()));

        int car = 1;

        // Cycle through open task list, see if we have something that can
        // be shipped, and ship it if so. Remove it from the task list once shipped.
        for (final IToken<?> requestToken : openTaskList)
        {
            final IRequest<?> request = requestManager.getRequestForToken(requestToken);

            if (request == null || !(request.getRequest() instanceof Delivery delivery))
            {
                reqsToRemove.add(requestToken);
                continue;
            }

            try
            {
                final IRequestResolver<?> currentlyAssignedResolver = requestManager.getResolverForRequest(request.getId());

                TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                    () -> LOGGER.info("Request {} is currently assigned to resolver: {}",
                        request.getShortDisplayString(),
                        currentlyAssignedResolver));
            }
            catch (IllegalArgumentException e)
            {
                // Repair request if it is not registered with the request manager.
                // requestManager.getRequestHandler().registerRequest(request);
                // requestManager.assignRequest(request.getId());
                TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                    () -> LOGGER.info("Request {} is not registered with the request manager: ", request.getShortDisplayString(), e));
                reqsToRemove.add(requestToken);
                continue;
            }

            IBuilding destinationBuilding =
                this.getColony().getServerBuildingManager().getBuilding(delivery.getTarget().getInDimensionLocation());

            if (destinationBuilding == null || !(destinationBuilding instanceof BuildingOutpost outpost))
            {
                // Our destination outpost is no longer valid.
                reqsToRemove.add(requestToken);
                continue;
            }

            OutpostShipmentTracking tracking = outpost.trackingForRequest(request);
            TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                () -> LOGGER.info("Analyzing request in state {} with Outpost tracking {} - details: {}",
                    request.getState(),
                    tracking,
                    request.getShortDisplayString()));

            if ((tracking.getState() == OutpostOrderState.NEEDED || tracking.getState() == OutpostOrderState.NEEDS_ITEM_FOR_SHIPPING ||
                tracking.getState() == OutpostOrderState.ITEM_READY_TO_SHIP) && !handledRequestList.contains(request.getId()) &&
                !reqsToRemove.contains(request.getId()))
            {
                boolean satisfied = trySatisfyRequest(request, outpost, car++);

                if (satisfied)
                {
                    tracking.setState(OutpostOrderState.SHIPMENT_INITIATED);
                    reqsToRemove.add(requestToken);
                    continue;
                }
            }
        }

        module.getMutableRequestList().removeAll(reqsToRemove);
        module.markDirty();
        handledRequestList.addAll(reqsToRemove);
    }

    /**
     * Handles the completion of a request in the task queue. If the request was successful, marks it as resolved; otherwise, marks it
     * as failed. If the request was a delivery, attempts to resolve any dependent requests (i.e. other deliveries to the same outpost)
     * and updates the state of those requests accordingly. Adapted from JobDeliveryman
     * 
     * @param request    the request to finish
     * @param successful whether the request was successful or not
     */
    public void resolveRequest(IRequest<?> request, final boolean successful)
    {
        if (request == null)
        {
            return;
        }

        if (request.getRequest() instanceof Delivery)
        {
            TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                () -> LOGGER.info("Outstanding Request {} - {} (state {}) about to be marked as resolved.",
                    request.getId(),
                    request.getShortDisplayString(),
                    request.getState()));

            if (request.getState() == RequestState.IN_PROGRESS)
            {
                getColony().getRequestManager()
                    .updateRequestState(request.getId(), successful ? RequestState.RESOLVED : RequestState.FAILED);

                TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                    () -> LOGGER.info("Outstanding Request {} - {} (state {}) post-update.",
                        request.getId(),
                        request.getShortDisplayString(),
                        request.getState()));

                if (request.getParent() != null)
                {
                    IRequest<?> parent = getColony().getRequestManager().getRequestForToken(request.getParent());
                    TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                        () -> LOGGER.info("Parent Request {} - {} (state {}) post-update.",
                            parent.getId(),
                            parent.getShortDisplayString(),
                            parent.getState()));
                }
            }
        }
    }

    /**
     * Adds a delivery request to the station's work queue if it is not already present, and if the request is a delivery from this
     * station to the given outpost.
     * 
     * @param request The request to check for adding to the work queue.
     * @param outpost The outpost to check for delivery requests to.
     * @return True if the request was added to the work queue, false otherwise.
     */
    protected boolean addTaskForDeliveryIfMissing(@Nonnull IRequest<?> request, BuildingOutpost outpost)
    {
        boolean addedDelivery = false;
        final WarehouseRequestQueueModule module = this.getModule(BuildingModules.WAREHOUSE_REQUEST_QUEUE);
        if (module == null)
        {
            LOGGER.error("No request queue module found on station: {}", this.getBuildingDisplayName());
            return false;
        }

        if (request.getRequest() instanceof Delivery delivery)
        {
            BlockPos deliveryTargetPos = delivery.getTarget().getInDimensionLocation();
            IBuilding deliveryTargetBuilding = getColony().getServerBuildingManager().getBuilding(deliveryTargetPos);

            if (deliveryTargetBuilding == null)
            {
                TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                    () -> LOGGER.info("Delivery Request {} - {} from {} to {} is missing a target building at that location.",
                        request.getId(),
                        request.getShortDisplayString(),
                        delivery.getStart().getInDimensionLocation().toShortString(),
                        delivery.getTarget().getInDimensionLocation().toShortString()));
                return false;
            }

            IBuilding outpostDeliveryTarget = BuildingOutpost.toOutpostBuilding(deliveryTargetBuilding);

            // If this is a delivery to the outpost in question from this station, add it to our work queue.
            if (outpostDeliveryTarget != null && outpostDeliveryTarget.equals(outpost) &&
                delivery.getStart().getInDimensionLocation().equals(this.getPosition()) &&
                !module.getMutableRequestList().contains(request.getId()))
            {
                module.addRequest(request.getId());
                addedDelivery = true;
                TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                    () -> LOGGER.info("Delivery Request {} (state {}) - {} added to station queue.",
                        request.getId(),
                        request.getState(),
                        request.getShortDisplayString()));
            }
            else
            {
                TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
                    () -> LOGGER.info("Delivery Request {} - {} from {} to {} is not a station {} to outpost {} request.",
                        request.getId(),
                        request.getShortDisplayString(),
                        delivery.getStart().getInDimensionLocation().toShortString(),
                        delivery.getTarget().getInDimensionLocation().toShortString(),
                        this.getPosition().toShortString(),
                        outpost.getPosition().toShortString()));
            }
        }
        else
        {
            for (IToken<?> childRequestToken : request.getChildren())
            {
                IRequest<?> childRequest = this.getColony().getRequestManager().getRequestForToken(childRequestToken);

                if (childRequest == null) continue;

                addedDelivery = addedDelivery ||
                    addTaskForDeliveryIfMissing(childRequest, outpost) ||
                    addedDelivery;
            }
        }

        return addedDelivery;
    }

    /**
     * Check if we can satisfy the given request from an outpost. If so, initiate a shipment and mark the request as resolved. If not,
     * check if we need an item to be delivered in order to satisfy the request. If so, request that item and mark the request as
     * needing an item for shipping.
     * 
     * @param request The request to check for satisfaction.
     * @param outpost The outpost to check for satisfaction.
     * @param car     The car to use for the shipment.
     * @return A list of request tokens to remove from the outpost's request list.
     */
    protected boolean trySatisfyRequest(@Nonnull IRequest<?> request, @Nonnull BuildingOutpost outpost, int car)
    {
        boolean satisfied = false;

        TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS,
            () -> LOGGER.info("Checking if satisfiable: {} (state {}) - {}",
                request.getId(),
                request.getState(),
                request.getShortDisplayString()));
        // Check if the building has a qualifying item and ship it if so. Determine state change of request status.
        ItemStorage satisfier = inventorySatisfiesRequest(request, true);

        if (satisfier != null)
        {
            TraceUtils.dynamicTrace(TRACE_OUTPOST_REQUESTS, () -> LOGGER.info("Station has something to ship: {}", satisfier));
            TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Station has something to ship: {}", satisfier));
            initiateShipment(satisfier, request, outpost, car);
            satisfied = true;
        }

        return satisfied;
    }

    /**
     * Initiates a shipment of goods from this station to an outpost. The cost of shipping is hardcoded to 0 (no charge to the outpost
     * for shipping). The shipment data is added to the outpost's expected shipments.
     * 
     * @param thingsToDeliver    the items to ship
     * @param associatedRequest  the request associated with the shipment
     * @param outpostDestination the outpost to ship to
     * @param car                When called multiple times in short succession use different car numbers to space them out on the
     *                           track.
     */
    public void initiateShipment(ItemStorage thingsToDeliver,
        IRequest<?> associatedRequest,
        @Nonnull BuildingOutpost outpostDestination,
        int car)
    {
        BuildingStationExportModule exports = this.getModule(MCTPBuildingModules.EXPORTS);

        if (exports == null)
        {
            LOGGER.error("No export module on connected station - cannot place order.");
            return;
        }

        if (thingsToDeliver == null || thingsToDeliver.isEmpty())
        {
            LOGGER.error("Shipments should not be initiated with nothing to deliver. Associated request: {} (State {}) - {}",
                associatedRequest.getId(),
                associatedRequest.getState(),
                associatedRequest.getShortDisplayString());
            return;
        }

        int cost = 0;

        StationData destinationStation = new StationData(outpostDestination);
        ExportData export = exports.addExport(destinationStation, thingsToDeliver, cost);
        export.setRequestToken(associatedRequest.getId());
        export.setShipmentCountdown(car);

        OutpostShipmentTracking shipment = outpostDestination.trackingForRequest(associatedRequest);
        shipment.setState(OutpostOrderState.SHIPMENT_INITIATED);
        exports.markDirty();
        this.markDirty();

        TraceUtils.dynamicTrace(TRACE_STATION,
            () -> LOGGER.info("Set up export order for {} to {} for request {} - {}.",
                thingsToDeliver,
                outpostDestination.getBuildingDisplayName(),
                associatedRequest == null ? "null" : associatedRequest.getId(),
                associatedRequest == null ? "null" : associatedRequest.getShortDisplayString()));
    }

    /**
     * Initiates a return shipment of goods to this station. It is the caller's responsibility to eliminate the items from the source
     * inventory. The cost of shipping is hardcoded to 0 (no charge to the outpost for shipping).
     * 
     * @param returningFrom the outpost source of the shipment
     * @param thingsToDeliver the items to ship
     * @param carNumber       the carNumber is used to space out cars when many are being sent in a short time frame.
     * @return true when the extracted cargo was accepted into the persistent return queue
     */
    public boolean initiateReturn(StationData returningFrom, ItemStorage thingsToDeliver, int carNumber)
    {
        BuildingStationExportModule exports = this.getModule(MCTPBuildingModules.EXPORTS);

        if (exports == null)
        {
            LOGGER.error("No export module - cannot place return order.");
            return false;
        }

        if (thingsToDeliver == null || thingsToDeliver.isEmpty())
        {
            LOGGER.error("Shipments should not be initiated with nothing to deliver. Item being returned is null.");
            return false;
        }

        ITradeCapable source = returningFrom == null ? null : returningFrom.getStation();
        if (source == null)
        {
            LOGGER.error("No return source found - cannot place return order.");
            return false;
        }

        ExportData export = null;
        try
        {
            export = exports.addReturn(source, thingsToDeliver);
            export.setShipmentCountdown(1);
            export.setLaunchDelay(carNumber);
            export.setShipDistance(-1);
            export.setReturnShipmentState(ExportData.ReturnShipmentState.READY);
            exports.markDirty();
        }
        catch (RuntimeException exception)
        {
            exports.discardUncommittedReturn(export);
            LOGGER.error("Unable to commit return shipment of {} from {}.", thingsToDeliver, returningFrom, exception);
            return false;
        }

        TraceUtils.dynamicTrace(TRACE_OUTPOST,
            () -> LOGGER.info("Set up return for {} to {}.", thingsToDeliver, this.getBuildingDisplayName()));
        return true;
    }

    /**
     * Creates a collection of request resolvers for this outpost. This collection contains all request resolvers from the superclass,
     * as well as an additional resolver for outpost requests. The outpost request resolver is responsible for resolving requests for
     * the outpost.
     * 
     * @return A collection of request resolvers for this outpost.
     */
    @Override
    public ImmutableCollection<IRequestResolver<?>> createResolvers()
    {
        final ImmutableCollection<IRequestResolver<?>> supers = super.createResolvers();
        final ImmutableList.Builder<IRequestResolver<?>> builder = ImmutableList.builder();
        ILocation location = NullnessBridge.assumeNonnull(getRequester().getLocation());
        
        if (trainDeliveryResolverToken != null)
        {
            trainDeliveryResolver = new TrainDeliveryResolver(location, trainDeliveryResolverToken);
        }
        else
        {
            IToken <?> token = colony.getRequestManager().getFactoryController().getNewInstance(TypeConstants.ITOKEN);

            if (token != null)
            {
                trainDeliveryResolver = new TrainDeliveryResolver(location, token);
                trainDeliveryResolverToken = trainDeliveryResolver.getId();
            }
        }

        if (!supers.isEmpty())
        {
            builder.addAll(supers);
        }

        if (trainDeliveryResolver != null)
        {
            builder.add(trainDeliveryResolver);
        }

        return builder.build();
    }
}
