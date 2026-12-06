package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import com.deathfrog.mctradepost.MCTPConfig;
import com.deathfrog.mctradepost.api.advancements.MCTPAdvancementTriggers;
import com.deathfrog.mctradepost.api.entity.GhostCartEntity;
import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.api.trade.TradeEndpointConnectionState;
import com.deathfrog.mctradepost.api.util.BuildingUtil;
import com.deathfrog.mctradepost.api.util.MCTPInventoryUtils;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationExportModule;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ExportData;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MCTPBuildingModules;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingMarketplace;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingOutpost;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.colony.jobs.JobStationMaster;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.util.StatsUtil;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIInteract;
import com.minecolonies.core.entity.pathfinding.navigation.EntityNavigationUtils;
import com.minecolonies.core.util.AdvancementUtils;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.interactionhandling.StandardInteraction;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_STATION;

public class EntityAIWorkStationMaster extends AbstractEntityAIInteract<JobStationMaster, BuildingStation>
{
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final int MESSAGE_COOLDOWN_TIME = 1000;

    public static final String TRACK_VALIDATIONS = "tracks_validated";

    /** Amount of Lifting Gas consumed by successfully launched shipments. */
    public static final String LIFTING_GAS_USED = "lifting_gas_used";

    public static final int BASE_XP_NEW_TRACK = 5;
    public static final int BASE_XP_EXISTING_TRACK = 1;
    public static final int BASE_XP_SEND_SHIPMENT = 2;

    private static final int TRACK_WALK_SELECTION_RANGE = 50;

    protected static final int OUTPOST_COOLDOWN_TIMER = 10;
    protected int outpostCooldown = OUTPOST_COOLDOWN_TIMER;

    protected static final int VALIDATION_COOLDOWN_TIMER = 60;
    protected int validationCooldown = VALIDATION_COOLDOWN_TIMER;
    private long lastWaterBreakWarning = Long.MIN_VALUE;

    protected static final int MATCHING_COOLDOWN_TIMER = 5;
    protected int matchingCooldown = MATCHING_COOLDOWN_TIMER;

    public static final Map<StationData, Integer> remoteStationMessageCooldown = new HashMap<>();

    public enum StationMasterStates implements IAIState
    {
        CHECK_CONNECTION,
        FIND_MATCHING_OFFERS,
        SEND_SHIPMENT,
        ELIMINATE_OLD_ORDER,
        REQUEST_FUNDS,
        WALK_THE_TRACK,
        HANDLE_OUTPOST_REQUESTS;

        @Override
        public boolean isOkayToEat()
        {
            return true;
        }
    }

    private StationData currentRemoteStation = null;
    private boolean waitingForRouteCheck;
    private ExportData currentExport = null;
    private Integer currentFundRequest = null;
    private BlockPos currentTargetWalkingPosition = null;

    @SuppressWarnings("unchecked")
    public EntityAIWorkStationMaster(@NotNull JobStationMaster job)
    {
        super(job);
        super.registerTargets(
          new AITarget<IAIState>(IDLE, START_WORKING, 10),
          new AITarget<IAIState>(START_WORKING, DECIDE, 10),
          new AITarget<IAIState>(DECIDE, this::decideWhatToDo, 10),
          new AITarget<IAIState>(StationMasterStates.HANDLE_OUTPOST_REQUESTS, this::handleOutpostRequests, 10),
          new AITarget<IAIState>(GET_MATERIALS, this::getMaterials, 50),
          new AITarget<IAIState>(StationMasterStates.ELIMINATE_OLD_ORDER, this::eliminateOldOrder, 50),
          new AITarget<IAIState>(StationMasterStates.FIND_MATCHING_OFFERS, this::findMatchingOffers, 50),
          new AITarget<IAIState>(StationMasterStates.CHECK_CONNECTION, this::checkConnection, 50),
          new AITarget<IAIState>(StationMasterStates.REQUEST_FUNDS, this::requestFunds, 50),
          new AITarget<IAIState>(StationMasterStates.SEND_SHIPMENT, this::sendShipment, 50),
          new AITarget<IAIState>(StationMasterStates.WALK_THE_TRACK, this::walkTheTrack, 10)
        );
        worker.setCanPickUpLoot(true);
    }

    /**
     * Decides what to do next. 
     * 
     * @return the next AI state to transition to.
     */
    protected IAIState decideWhatToDo()
    {
        outpostCooldown--;
        validationCooldown--;
        matchingCooldown--;

        if (outpostCooldown <= 0)
        {
            outpostCooldown = OUTPOST_COOLDOWN_TIMER;
            if (!building.findConnectedOutposts().isEmpty())
            {
                return StationMasterStates.HANDLE_OUTPOST_REQUESTS;
            }
        }

        currentFundRequest = building.removePaymentRequest();
        if (currentFundRequest != null)
        {
            return StationMasterStates.REQUEST_FUNDS;
        }

        if (validationCooldown <= 0)
        {
            validationCooldown = VALIDATION_COOLDOWN_TIMER;
            if (shouldCheckConnection())
            {
                return StationMasterStates.CHECK_CONNECTION;
            }
        }

        if (matchingCooldown <= 0)
        {
            matchingCooldown = MATCHING_COOLDOWN_TIMER;

            if (building.getModule(MCTPBuildingModules.EXPORTS).exportCount() > 0)
            {
                return StationMasterStates.FIND_MATCHING_OFFERS;
            }
        }

        EntityNavigationUtils.walkToRandomPos(worker, 15, 0.6D);

        return AIWorkerState.DECIDE;
    }

    /**
     * Instructs building to handle outpost requests.
     * @return The next AI state to transition to.
     */
    protected IAIState handleOutpostRequests()
    {
        if (!walkToBuilding())
        {
            return getState();
        }

        building.handleOutpostRequests();
        return AIWorkerState.DECIDE;
    }

    /**
     * Cancels an out of date export designation.
     * @return the next AI state to transition to.
     */
    protected IAIState eliminateOldOrder()
    {
        if (currentExport != null)
        {
            TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Eliminating export for {}.", currentExport));

            releasePaymentReservation(currentExport);

            boolean removed = building.getModule(MCTPBuildingModules.EXPORTS).removeExport(currentExport.getDestinationStationData(), currentExport.getTradeItem().getItemStack());
            if (removed)
            {
                TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Successfully eliminated export for {}.", currentExport));
                building.markTradesDirty();
                currentExport = null;  
            }
            else
            {
                TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.warn("Failed to eliminate export for {}.", currentExport));
            }

        }
        else
        {
            LOGGER.warn("Asked to eliminate shipment with no current export identified.");
            currentExport = null;
        }

        return DECIDE;
    }

    /**
     * Selects a shipment or requests missing goods. Open, connected external destinations with stock on hand
     * receive first consideration. Temporarily closed or unloaded adapters retain their configured orders.
     *
     * @return The next AI state to transition to.
     */
    protected IAIState findMatchingOffers()
    {
        if (!walkToBuilding())
        {
            setDelay(2);
            return getState();
        }

        final BuildingStationExportModule exportsModule = building.getModule(MCTPBuildingModules.EXPORTS);

        if (exportsModule.exportCount() == 0)
        {
            TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("No exports configured for {}.", worker.getName()));
            setDelay(10);
            currentExport = null;
            return AIWorkerState.DECIDE;
        }

        int unsatisfiedNeeds = 0;

        List<ExportData> deferred = new ArrayList<>();
        List<ExportData> ordered = new ArrayList<>();
        for (ExportData exportData : exportsModule.getExports())
        {
            StationData destination = exportData.getDestinationStationData();
            if (!exportData.isReverse() && destination.isAdapterEndpoint() && building.shouldAttemptConnection(destination)
                && exportData.getShipmentCountdown() != 0 && exportData.getShipDistance() < 0
                && exportData.getLastShipDay() != building.getColony().getDay()
                && !exportData.isInsufficientFunds() && hasLocalSupply(exportData))
            {
                RouteConnectionResult route = building.getRouteConnectionResult(destination);
                ITradeEndpoint endpoint = destination.getEndpoint();
                if (route != null && route.isConnected() && endpoint != null && endpoint.isOpenForTrade())
                {
                    ordered.add(exportData);
                    continue;
                }
            }
            deferred.add(exportData);
        }
        ordered.addAll(deferred);

        for (ExportData exportData : ordered)
        {
            // Return cargo is already escrowed and is dispatched by the export module. Keeping it out of this loop preserves the
            // inventory, payment, and route semantics of ordinary station-to-station exports.
            if (exportData.isReverse())
            {
                continue;
            }

            if (exportData.getTradeItem().getItemStack().isEmpty())
            {
                currentExport = exportData;
                return StationMasterStates.ELIMINATE_OLD_ORDER;
            }

            if (exportData.getShipmentCountdown() == 0)
            {
                currentExport = exportData;
                return StationMasterStates.ELIMINATE_OLD_ORDER;
            }

            // Skip if already shipping or already shipped today
            if (isAlreadyShippingToday(exportData))
            {
                continue;
            }

            if (!building.shouldAttemptConnection(exportData.getDestinationStationData()))
            {
                continue;
            }

            final StationData dest = exportData.getDestinationStationData();
            final ITradeEndpoint remote = dest.getEndpoint();
            final RouteConnectionResult conn = building.getRouteConnectionResult(dest);
            if (dest.isAdapterEndpoint() && (remote == null || !remote.isOpenForTrade()
                || conn == null || !conn.isConnected()))
            {
                if (!hasLocalSupply(exportData) && !hasOpenExportRequest(exportData.getTradeItem().getItemStack()))
                {
                    unsatisfiedNeeds++;
                }
                continue;
            }

            // 1) Destination must exist or we eliminate the order
            IAIState state = resolveDestinationOrEliminate(exportData);
            if (state != null)
            {
                return state;
            }

            // 2) Connection lookup or check
            state = getConnectionOrCheck(conn, dest, exportData);
            if (state != null)
            {
                return state;
            }

            final boolean stationConnected = conn.isConnected();

            // 3) If not an outpost, the remote must still offer the trade.
            state = validateRemoteImportOrEliminate(dest, exportData);
            if (state != null)
            {
                return state;
            }

            // 4) Do we have the goods locally?
            final boolean hasExports = hasLocalSupply(exportData);

            // 5) Remote must be staffed, else eliminate
            state = ensureRemoteStaffedOrEliminate(remote, exportData);
            if (state != null)
            {
                return state;
            }

            // 6) Decide next state based on supply and connection before reserving buyer funds.
            if (hasExports)
            {
                if (!stationConnected)
                {
                    TraceUtils.dynamicTrace(TRACE_STATION,
                        () -> LOGGER.info("No connection to remote station for export of {} - check connection (status {}).",
                            exportData.getTradeItem(),
                            conn));
                    currentRemoteStation = dest;
                    return StationMasterStates.CHECK_CONNECTION;
                }

                TraceUtils.dynamicTrace(TRACE_STATION,
                    () -> LOGGER.info("Supply of {} {} is available - validating final dispatch conditions.",
                        exportData.getQuantity(),
                        exportData.getTradeItem()));
                currentExport = exportData;
                return StationMasterStates.SEND_SHIPMENT;
            }
            else
            {
                if (dest.isOutpost())
                {
                    TraceUtils.dynamicTrace(TRACE_STATION,
                        () -> LOGGER.info("Colony {}: Outpost export of {} is waiting on outpost request logistics; not requesting generic station materials.",
                            building.getColony().getID(),
                            exportData.getTradeItem().getItem()));
                    continue;
                }

                TraceUtils.dynamicTrace(TRACE_STATION,
                    () -> LOGGER
                        .info("Colony {}: Supplies needed to export {}: {}.", building.getColony().getID(), exportData.getTradeItem().getItem(), exportData.getQuantity()));
                unsatisfiedNeeds++;
                // keep scanning other exports
            }
        }

        final int finalNeeds = unsatisfiedNeeds;

        if (unsatisfiedNeeds > 0)
        {
            TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {}: Total unsatisified needs: ", finalNeeds));
            return AIWorkerState.GET_MATERIALS;
        }

        currentExport = null;
        return AIWorkerState.DECIDE;
    }

    /**
     * Returns true if the export is already in progress or happened already today.
     * @param e the export data to check
     * @return true if the export is already in progress or happened already today, false otherwise
     */
    protected boolean isAlreadyShippingToday(final ExportData e)
    {
        if ((e.getShipDistance() >= 0) || (e.getLastShipDay() == building.getColony().getDay()))
        {
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info("Export of {} is already in progress ({} of {} progress) or happened already today. Cart: {}.",
                    e.getTradeItem(),
                    e.getShipDistance(),
                    e.getRouteDistance(),
                    e.getCart()));
            return true;
        }
        return false;
    }


    /**
     * Resolves the destination station for a given export data object.
     * If the destination station no longer exists, the export is marked for removal and the AI state is set to ELIMINATE_OLD_ORDER.
     * @param e The export data object containing the trade item, cost, and destination station data.
     * @return The next AI state to transition to, or null if no transition is needed.
     */
    protected IAIState resolveDestinationOrEliminate(final ExportData e)
    {
        final ITradeEndpoint remote = e.getDestinationStationData().getEndpoint();
        if (remote == null)
        {
            if (e.getDestinationStationData().isAdapterEndpoint())
            {
                return AIWorkerState.DECIDE;
            }
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info(
                    "Export of {} for {} is no longer valid (destination station no longer exists) - marking for removal.",
                    e.getTradeItem(),
                    e.getCost()));
            currentExport = e;
            return StationMasterStates.ELIMINATE_OLD_ORDER;
        }
        return null;
    }

    /**
     * Checks if the remote station is connected and offers the trade.
     * If the connection is unknown (null), the export is marked for removal and the AI state is set to CHECK_CONNECTION.
     * @param conn The connection result between the local station and the remote station.
     * @param dest The station data object of the remote station.
     * @param e The export data object containing the trade item, cost, and destination station data.
     * @return The next AI state to transition to, or null if no transition is needed.
     */
    protected IAIState getConnectionOrCheck(final RouteConnectionResult conn, final StationData dest, final ExportData e)
    {
        if (conn == null)
        {
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info("UNKNOWN connection to remote station for export of {}.", e.getTradeItem()));
            currentRemoteStation = dest;
            return StationMasterStates.CHECK_CONNECTION;
        }
        return null;
    }

    /**
     * Validates if the remote station still offers the trade.
     * Connectivity is treated as transient and only blocks shipment attempts.
     * Outposts skip import validation.
     * 
     * @param dest the destination station to validate
     * @param e the export data to validate
     * @return the next AI state to transition to, or null if no transition is needed
     */
    protected IAIState validateRemoteImportOrEliminate(final StationData dest, final ExportData e)
    {
        if (dest.isOutpost()) return null; // outposts skip import validation

        ITradeEndpoint endpoint = dest.getEndpoint();
        final boolean tradeOffered = endpoint != null && endpoint.acceptsImport(e.getTradeItem(), e.getCost());

        if (!tradeOffered)
        {
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info("Export of {} for {} is no longer valid (trade not offered) - marking for removal.",
                    e.getTradeItem(),
                    e.getCost()));
            currentExport = e;
            return StationMasterStates.ELIMINATE_OLD_ORDER;
        }

        return null;
    }

    /**
     * Returns true if the building has enough of the specified item to fulfill the export request.
     * 
     * @param e the export data to check against the building's inventory.
     * @return true if the building has enough of the item, false otherwise.
     */
    protected boolean hasLocalSupply(final ExportData e)
    {
        final int available = BuildingUtil.availableCount(building, e.getTradeItem());
        return available >= e.getQuantity();
    }

    /**
     * Ensures that a remote station has a worker assigned to process an export.
     * If the remote station does not have a worker, the export is marked for removal.
     * If the remote station is an outpost and does not have a record of this expected shipment, the export is marked for removal.
     * @param remote the remote station to check.
     * @param e the export data to validate against the remote station.
     * @return the next AI state to transition to, or null if no transition is needed.
     */
    protected IAIState ensureRemoteStaffedOrEliminate(final ITradeEndpoint remote, final ExportData e)
    {
        if (remote == null || !remote.isOpenForTrade())
        {
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info("Export of {} for {} is no longer valid (remote station not staffed) - marking for removal.",
                    e.getTradeItem(),
                    e.getCost()));
            currentExport = e;
            return StationMasterStates.ELIMINATE_OLD_ORDER;
        }

        return null;
    }

    /**
     * Idempotently reserves buyer funds for an export before dispatch.
     *
     * @param remote buyer endpoint
     * @param e export being prepared
     * @return {@code true} when payment is reserved
     */
    protected boolean reserveRemotePayment(final ITradeEndpoint remote, final ExportData e)
    {
        if (e.isPaymentReserved())
        {
            return true;
        }
        final boolean ok = remote.reservePayment(e.getTransactionId(), e.getCost());
        if (ok)
        {
            e.setInsufficientFunds(false);
            e.setPaymentReserved(true);
            building.markTradesDirty();
        }
        return ok;
    }

    /**
     * Records an insufficient-funds result and rate-limits the native payment request notification.
     *
     * @param remote buyer endpoint
     * @param dest buyer identity
     * @param e export that could not reserve payment
     */
    protected void notifyInsufficientFundsAndCooldown(final ITradeEndpoint remote, final StationData dest, final ExportData e)
    {
        e.setInsufficientFunds(true);
        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Necessary funds are NOT available.", e.getTradeItem()));

        int cooldown = remoteStationMessageCooldown.getOrDefault(dest, 0);
        if (cooldown == 0)
        {
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info("Informed remote colony of funding need for {}.", e.getTradeItem()));

            if (remote instanceof BuildingStation remoteStation)
            {
                remoteStation.addPaymentRequest(e.getCost());
            }
            remoteStationMessageCooldown.put(dest, MESSAGE_COOLDOWN_TIME);
        }
        else
        {
            remoteStationMessageCooldown.put(dest, cooldown - 1);
        }
    }


    /**
     * Revalidates dispatch prerequisites, including current external availability and offer terms, before
     * reserving payment and launching the shipment.
     * 
     * @return the next worker state
     */
    protected IAIState sendShipment() 
    {
        if (currentExport != null && currentExport.getTradeItem() != null && !currentExport.getTradeItem().getItemStack().isEmpty())
        {   
            RouteConnectionResult tcr = ((BuildingStation) building).getRouteConnectionResult(currentExport.getDestinationStationData());
            if (tcr == null || !tcr.isConnected())
            {
                currentRemoteStation = currentExport.getDestinationStationData();
                return StationMasterStates.CHECK_CONNECTION;
            }

            int routeDistance = tcr.getRouteDistance();
            ITradeEndpoint destinationEndpoint = currentExport.getDestinationStationData().getEndpoint();
            if (currentExport.getDestinationStationData().isAdapterEndpoint())
            {
                if (!building.shouldAttemptConnection(currentExport.getDestinationStationData())
                    || destinationEndpoint == null || !destinationEndpoint.isOpenForTrade())
                {
                    currentExport = null;
                    return DECIDE;
                }
                if (!destinationEndpoint.acceptsImport(currentExport.getTradeItem(), currentExport.getCost()))
                {
                    return StationMasterStates.ELIMINATE_OLD_ORDER;
                }
            }
            ITradeCapable destinationBuilding = destinationEndpoint instanceof ITradeCapable tradeCapable ? tradeCapable : null;
            boolean airRouteLaunchable = currentExport.getDestinationStationData().isAdapterEndpoint()
                ? AirRouteConnection.canLaunchExternal(building, tcr.getRoute(), false)
                : destinationBuilding != null && AirRouteConnection.canLaunch(building, destinationBuilding, tcr.getRoute());
            if (destinationEndpoint == null || !airRouteLaunchable)
            {
                releasePaymentReservation(currentExport);
                job.clearGasShortage();
                if (destinationEndpoint == null && currentExport.getDestinationStationData().isAdapterEndpoint())
                {
                    return AIWorkerState.DECIDE;
                }
                currentRemoteStation = currentExport.getDestinationStationData();
                tcr.setConnected(false);
                building.putRouteConnectionResult(currentRemoteStation, tcr);
                return StationMasterStates.CHECK_CONNECTION;
            }

            int gasCost = AirRouteConnection.liftingGasCost(tcr.getRoute());
            com.deathfrog.mctradepost.core.blocks.blockentity.MooringBayBlockEntity departureBay =
                AirRouteConnection.departureBay((net.minecraft.server.level.ServerLevel) world, tcr.getRoute());
            if (gasCost > 0 && (departureBay == null || departureBay.drainGas(gasCost, true) < gasCost))
            {
                releasePaymentReservation(currentExport);
                if (job.noteGasShortage(MCTPConfig.gasComplaintAttempts.get()))
                    worker.getCitizenData().triggerInteraction(new StandardInteraction(
                        net.minecraft.network.chat.Component.translatable(com.deathfrog.mctradepost.apiimp.initializer.MCTPInteractionInitializer.NO_LIFTING_GAS), ChatPriority.BLOCKING));
                currentExport = null;
                incrementActionsDoneAndDecSaturation();
                return AIWorkerState.DECIDE;
            }
            job.clearGasShortage();

            if (!reserveRemotePayment(destinationEndpoint, currentExport))
            {
                notifyInsufficientFundsAndCooldown(destinationEndpoint,
                    currentExport.getDestinationStationData(), currentExport);
                building.markTradesDirty();
                currentExport = null;
                incrementActionsDoneAndDecSaturation();
                return AIWorkerState.DECIDE;
            }

            final ItemStack cargoCopy = currentExport.getTradeItem().getItemStack().copy();
            ItemStorage removeFromStorage = new ItemStorage(cargoCopy.copy(), currentExport.getQuantity());
            ItemStorage refundIfNeeded = new ItemStorage(cargoCopy.copy(), currentExport.getQuantity());

            // Remove the outbound export from this building/worker
            if (MCTPInventoryUtils.combinedInventoryRemoval(building, removeFromStorage, currentExport.getQuantity())) 
            {
                if (!currentExport.isPaymentReserved())
                {
                    TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {} send shipment: Receiving station no longer has adequate funds.  Restoring items.", building.getColony().getID()));
                    MCTPInventoryUtils.insertOrDropByQuantity(building, refundIfNeeded);

                    currentExport = null;
                    incrementActionsDoneAndDecSaturation();
                    return AIWorkerState.DECIDE;
                } 

                int gasDebited = gasCost > 0 && departureBay != null ? departureBay.drainGas(gasCost, false) : 0;
                if (gasCost > 0 && gasDebited < gasCost)
                {
                    MCTPInventoryUtils.insertOrDropByQuantity(building, refundIfNeeded);
                    releasePaymentReservation(currentExport);
                    currentExport = null;
                    incrementActionsDoneAndDecSaturation();
                    return AIWorkerState.DECIDE;
                }
                if (gasDebited > 0)
                {
                    building.getModule(BuildingModules.STATS_MODULE).incrementBy(LIFTING_GAS_USED, gasDebited);
                }
            }
            else
            {
                TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {} send shipment: No longer enough {} in worker inventory to ship.", building.getColony().getID(), currentExport.getTradeItem().getItem()));
                releasePaymentReservation(currentExport);
                currentExport = null;
                return AIWorkerState.DECIDE;
            }

            // Commit the departure only after both sides of the inventory transaction succeed. A failed attempt must remain eligible
            // to retry later the same day and must never look like a shipment that is permanently in transit.
            currentExport.snapshotTransportModes(tcr.getRoute());
            currentExport.setRouteDistance(routeDistance);
            currentExport.setShipDistance(0);
            currentExport.setLastShipDay(building.getColony().getDay());

            worker.getCitizenExperienceHandler().addExperience(BASE_XP_EXISTING_TRACK);
            GhostCartEntity cart = currentExport.spawnCartForTrade(tcr.getRoute());
            if (cart == null) {
                TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {} send shipment: Could not spawn cart for export: {}", building.getColony().getID(), currentExport));
            }

            building.markTradesDirty();
            TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {} send shipment: Shipment initiated for export: {}", building.getColony().getID(), 
                currentExport.getTradeItem().getItemStack().getHoverName()));

            currentExport = null;
        }
        else
        {
            LOGGER.warn("Colony {} send shipment: Asked to send a shipment with an invalid current export to initiate shipment for: {}", building.getColony().getID(), currentExport);
            currentExport = null;
        }
        
        return AIWorkerState.DECIDE;
    }

    /**
     * Releases a buyer reservation associated with an export that will not dispatch and rotates the transaction identity so the
     * recurring export can make a fresh attempt.
     *
     * @param exportData export whose reservation should be released
     */
    protected void releasePaymentReservation(ExportData exportData)
    {
        if (exportData == null || !exportData.isPaymentReserved())
        {
            return;
        }
        ITradeEndpoint endpoint = exportData.getDestinationStationData().getEndpoint();
        if (endpoint != null)
        {
            endpoint.releasePayment(exportData.getTransactionId(), exportData.getCost());
            exportData.abortUnlaunchedTransaction();
            building.markTradesDirty();
        }
    }

    /**
     * Determines whether there is a station with an unknown route connection status
     * that should be checked. Iterates through all colonies and their buildings to
     * find stations. If a station is found with an unknown route connection status,
     * sets it as the current remote station and returns true. If a new station is
     * discovered, adds it to the list and returns true. Returns false if no such
     * station is found.
     *
     * @return true if a station with an unknown connection status is found, false otherwise.
     */
    @SuppressWarnings("null")
    protected boolean shouldCheckConnection() 
    { 
        final long now = world.getGameTime();
        List<StationData> candidates = new ArrayList<>();

        for (IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            for (IBuilding checkbuilding : colony.getServerBuildingManager().getBuildings().values())
            {
                // Disregard if it's not a station/outpost, or if it is the current station.
                if (!(checkbuilding instanceof ITradeCapable tradeCapableBuilding))
                {
                    continue;
                }

                StationData candidate = new StationData(tradeCapableBuilding);
                StationData localStation = new StationData(building);

                if (candidate.equals(localStation))
                {
                    continue;
                }

                // Disregard if not built.
                if (checkbuilding.getBuildingLevel() == 0)
                {
                    continue;
                }

                // Disregard other colonies' outposts
                if (checkbuilding instanceof BuildingOutpost && checkbuilding.getColony().getID() != building.getColony().getID())
                {
                    continue;
                }

                BlockPos tcBuildingPos = tradeCapableBuilding.getPosition();

                if (tcBuildingPos == null || BlockPos.ZERO.equals(tcBuildingPos))
                {
                    continue;
                }

                if (this.building.hasStationAt(candidate))
                {
                    StationData knownStation = this.building.getStationAt(candidate.getDimensionalPosition());
                    if (knownStation != null && building.shouldAttemptConnection(knownStation))
                    {
                        candidates.add(knownStation);
                    }
                }
                else
                {
                    // Add the newly discovered station.
                    this.building.addStation(candidate);
                    if (building.shouldAttemptConnection(candidate))
                    {
                        candidates.add(candidate);
                    }
                }
            }
        }

        for (StationData candidate : building.getStations().values())
        {
            if (candidate == null || !candidate.isAdapterEndpoint() || !building.shouldAttemptConnection(candidate))
            {
                continue;
            }
            candidates.add(candidate);
        }

        building.reconcileRouteValidationCandidates(candidates);
        currentRemoteStation = building.pollNextRouteValidation(now, MCTPConfig.trackValidationFrequency.get());
        if (currentRemoteStation != null)
        {
            TraceUtils.dynamicTrace(TRACE_STATION,
                () -> LOGGER.info("Colony {}: Round-robin route validation selected {}.", building.getColony().getID(), currentRemoteStation));
            return true;
        }

        return false;
    }

    /**
     * Checks the selected route and waits for any required external admission before committing its status.
     *
     * @return the connection check state while waiting, or the track walking state when complete
     */
    protected IAIState checkConnection()
    {
        if (waitingForRouteCheck)
        {
            return StationMasterStates.CHECK_CONNECTION;
        }
        StationData selected = currentRemoteStation;
        StationData remote = selected == null || !selected.isAdapterEndpoint() ? selected
            : building.getStationAt(selected.getDimensionalPosition());
        if (remote == null)
        {
            currentRemoteStation = null;
            return StationMasterStates.WALK_THE_TRACK;
        }

        currentTargetWalkingPosition = null;
        RouteConnectionResult cached = building.getRouteConnectionResult(remote);
        boolean wasConnected = cached != null && cached.isConnected();
        waitingForRouteCheck = true;
        StationRouteCheck.check(building, remote, cached,
            () -> worker.isAlive() && building.getStationmaster() == worker.getCitizenData()
                && worker.getCitizenData().getJob() == job
                && (!remote.isAdapterEndpoint() || building.getStationAt(remote.getDimensionalPosition()) == remote)
                && building.getRouteConnectionResult(remote) == cached,
            result -> finishConnectionCheck(remote, wasConnected, result));
        if (waitingForRouteCheck && wasConnected && cached != null)
        {
            // An established route only waits for admission when its endpoint anchor changed.
            cached.setConnected(false);
            building.putRouteConnectionResult(remote, cached);
        }
        return waitingForRouteCheck ? StationMasterStates.CHECK_CONNECTION : StationMasterStates.WALK_THE_TRACK;
    }

    @SuppressWarnings("null")
    private void finishConnectionCheck(StationData remote, boolean wasConnected, StationRouteCheck.Result check)
    {
        waitingForRouteCheck = false;
        currentRemoteStation = null;
        if (check.admission() == StationRouteCheck.Admission.MISSING_ENDPOINT)
        {
            net.minecraft.server.level.ServerLevel level = world.getServer().getLevel(remote.getDimension());
            if (level != null && level.isLoaded(remote.getBuildingPosition())
                && !TradeEndpointRegistry.validateKnownEndpoint(remote.getGlobalPosition()))
            {
                return;
            }
        }

        RouteConnectionResult result = check.route();
        if (result == null)
        {
            return;
        }

        result.setConnected(check.connected());
        result.lastChecked = world.getGameTime();
        building.putRouteConnectionResult(remote, result);
        if (result.isConnected() && check.validatedCache() && wasConnected)
        {
            selectRouteWalkingTarget(result);
        }

        if (!result.isConnected() && wasConnected)
        {
            warnAboutBrokenWaterRoute(result.getRoute());
        }

        if (remote.isAdapterEndpoint())
        {
            ITradeEndpoint endpoint = remote.getEndpoint();
            if (endpoint != null)
            {
                endpoint.onConnectionUpdated(new StationData(building), result.isConnected()
                    ? TradeEndpointConnectionState.CONNECTED : wasConnected
                        ? TradeEndpointConnectionState.INVALIDATED : TradeEndpointConnectionState.DISCONNECTED);
            }
        }

        TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {}: Route check for {} connected={} admission={}.",
            building.getColony().getID(), remote, result.isConnected(), check.admission()));

        if (result.isConnected())
        {
            AdvancementUtils.TriggerAdvancementPlayersForColony(building.getColony(), player -> {
                if (player != null)
                {
                    MCTPAdvancementTriggers.COLONY_CONNECTED.get().trigger(player);
                }
            });
        }
        
        worker.getCitizenExperienceHandler().addExperience(BASE_XP_EXISTING_TRACK);
        incrementActionsDoneAndDecSaturation();
        StatsUtil.trackStat(building, TRACK_VALIDATIONS, 1);
    }

    /** Raises a rate-limited citizen interaction with the saved break interval of a surveyed shipping lane. */
    private void warnAboutBrokenWaterRoute(final TradeRoute route)
    {
        if (route == null || !(world instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;
        long now = world.getGameTime();
        if (lastWaterBreakWarning != Long.MIN_VALUE && now - lastWaterBreakWarning < 24000L) return;
        WaterRouteRegistry registry = WaterRouteRegistry.get(serverLevel);
        for (TradeRoute.Segment segment : route.segments())
        {
            if (segment.type() != TradeRoute.SegmentType.WATER)
            {
                continue;
            }
            WaterRouteRegistry.WaterLink link = registry.matchingPath(segment.path()).orElse(null);
            if (link == null) continue;
            link = registry.validate(serverLevel, link);
            if (link.usable()) continue;
            BlockPos from = link.breakStart() == null ? link.firstDock() : link.breakStart();
            BlockPos to = link.breakEnd() == null ? link.secondDock() : link.breakEnd();
            worker.getCitizenData().triggerInteraction(new StandardInteraction(
                net.minecraft.network.chat.Component.translatable("entity.stationmaster.water_route_broken",
                    link.firstDock().toShortString(), link.secondDock().toShortString(), from.toShortString(), to.toShortString()),
                ChatPriority.BLOCKING));
            lastWaterBreakWarning = now;
            return;
        }
    }


    /** Selects one nearby local rail or road position for the station master's cosmetic validation walk. */
    private void selectRouteWalkingTarget(final RouteConnectionResult connectionResult)
    {
        currentTargetWalkingPosition = null;
        List<BlockPos> path = null;

        if (connectionResult.route != null)
        {
            for (TradeRoute.Segment segment : connectionResult.route.segments())
            {
                if (segment.type() == TradeRoute.SegmentType.TRANSFER)
                {
                    break;
                }
                if (segment.type() == TradeRoute.SegmentType.DOCK || segment.type() == TradeRoute.SegmentType.INTERCHANGE)
                {
                    continue;
                }

                if ((segment.type() == TradeRoute.SegmentType.RAIL || segment.type() == TradeRoute.SegmentType.ROAD) &&
                    segment.dimension().equals(building.getColony().getDimension()))
                {
                    path = segment.path();
                }
                break;
            }
        }

        if (path == null || path.size() < 2)
        {
            return;
        }

        List<BlockPos> candidates = new ArrayList<>();
        int upperBound = Math.min(path.size(), TRACK_WALK_SELECTION_RANGE + 1);
        for (int i = 1; i < upperBound; i++)
        {
            BlockPos candidate = path.get(i);
            IColony candidateColony = IColonyManager.getInstance()
                .getColonyByPosFromWorld(building.getColony().getWorld(), candidate);

            if (building.getColony().equals(candidateColony))
            {
                candidates.add(candidate);
            }
        }

        if (!candidates.isEmpty())
        {
            currentTargetWalkingPosition = candidates.get(worker.getRandom().nextInt(candidates.size()));
        }
    }

    /** Walks once to the selected local route position, then resumes normal work. */
    private IAIState walkTheTrack()
    {
        if (currentTargetWalkingPosition == null)
        {
            return DECIDE;
        }

        IColony targetColony = IColonyManager.getInstance()
            .getColonyByPosFromWorld(building.getColony().getWorld(), currentTargetWalkingPosition);
        if (!building.getColony().equals(targetColony))
        {
            currentTargetWalkingPosition = null;
            return DECIDE;
        }

        if (walkToSafePos(currentTargetWalkingPosition))
        {
            currentTargetWalkingPosition = null;
            return DECIDE;
        }

        return StationMasterStates.WALK_THE_TRACK;
    }
        

    /**
     * Method for the AI to try to get the coins needed to pay for a shipment.
     *
     * @return the new IAIState after doing this
     */
    private IAIState requestFunds()
    {
        if (!walkToBuilding())
        {
            setDelay(2);
            return getState();
        }

        Item coinItem = BuildingMarketplace.tradeCurrency();

        final ArrayList<ItemStack> itemList = new ArrayList<>();
        itemList.add(new ItemStack(coinItem, currentFundRequest));

        worker.getCitizenData()
            .createRequest(new StackList(itemList,
                BuildingStation.FUNDING_ITEMS,
                currentFundRequest.intValue(),
                currentFundRequest.intValue(),
                0));

        currentFundRequest = null;

        setDelay(2);
        return DECIDE;
    }

    /**
     * Method for the AI to try to get the materials needed for the task they're doing. Will request if there are no materials
     *
     * @return the new IAIState after doing this
     */
    private IAIState getMaterials()
    {
        if (!walkToBuilding())
        {
            setDelay(2);
            return getState();
        }

        final ArrayList<ItemStack> itemList = new ArrayList<>();
        for (ExportData exportData : building.getModule(MCTPBuildingModules.EXPORTS).getExports())
        {

            TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {}: Analyzing need for {}.", building.getColony().getID(), exportData.getTradeItem().getItemStack().getHoverName()));

            if (exportData.isReverse())
            {
                // No need to request reverse exports
                continue;
            }

            if (exportData.getQuantity() == 0)
            {
                // No need to request zero quantity exports
                continue;
            }

            if (exportData.getDestinationStationData().isOutpost())
            {
                // Requests for outpost exports are set up by the request resolver system; don't duplicate them here.
                continue;
            }

            StationData destination = exportData.getDestinationStationData();
            if (destination.isAdapterEndpoint()
                && (!building.shouldAttemptConnection(destination) || exportData.getShipmentCountdown() == 0))
            {
                continue;
            }

            if (hasOpenExportRequest(exportData.getTradeItem().getItemStack()))
            {
                TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {}: Skipping request for {} - request already outstanding.", building.getColony().getID(), exportData.getTradeItem().getItemStack().getHoverName()));
                continue;
            }

            int availableExportItemCount = BuildingUtil.availableCount(building, exportData.getTradeItem());

            itemList.clear();
            int quantity = exportData.getQuantity();
            
            int amountStillNeeded = quantity - availableExportItemCount;

            while (amountStillNeeded > 0)
            {
                final ItemStack itemStack = exportData.getTradeItem().getItemStack().copy();

                int amountToTake = Math.min(itemStack.getMaxStackSize(), amountStillNeeded);
                itemStack.setCount(amountToTake);
                amountStillNeeded -= amountToTake;

                final int currentAmountStillNeeded = amountStillNeeded;
                TraceUtils.dynamicTrace(TRACE_STATION, () -> LOGGER.info("Colony {}: Adding {} to delivery request list in colony {}. Total order: {}. On hand: {}. Amount still needed: {}. Taking {} in this stack.", 
                    building.getColony().getID(), itemStack, building.getColony().getID(), quantity, availableExportItemCount, currentAmountStillNeeded, amountToTake));

                itemList.add(itemStack);
            }

            if (itemList.isEmpty())
            {
                continue;
            }

            worker.getCitizenData().createRequestAsync(new StackList(itemList, BuildingStation.EXPORT_ITEMS, quantity));
        }

        setDelay(2);
        return DECIDE;
    }

    /**
     * Checks for outstanding station export requests by inspecting the requested StackList itself. MineColonies'
     * generic isItemStackInRequest check only sees deliveries, which are empty until the request is already being fulfilled.
     *
     * @param requestedStack the export item to check
     * @return true if this station master already has an open export request for the item
     */
    private boolean hasOpenExportRequest(final ItemStack requestedStack)
    {
        return building.hasWorkerOpenRequestsFiltered(worker.getCitizenData().getId(), request -> isMatchingExportRequest(request, requestedStack));
    }

    /**
     * Returns true if the request is a station export StackList that can satisfy the requested item.
     *
     * @param request the open request to inspect
     * @param requestedStack the export item to check
     * @return true if the request is already asking for this export item
     */
    private boolean isMatchingExportRequest(final IRequest<?> request, final ItemStack requestedStack)
    {
        if (!(request.getRequest() instanceof StackList stackList))
        {
            return false;
        }

        return BuildingStation.EXPORT_ITEMS.equals(stackList.getDescription()) && stackList.matches(requestedStack);
    }

    /**
     * The building class this AI is intended to be used with.
     * 
     * @return the building class
     */
    @Override
    public Class<BuildingStation> getExpectedBuildingClass()
    {
        return BuildingStation.class;
    }
    
}
