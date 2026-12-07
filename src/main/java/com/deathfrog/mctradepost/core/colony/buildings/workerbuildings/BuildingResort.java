package com.deathfrog.mctradepost.core.colony.buildings.workerbuildings;

import com.deathfrog.mctradepost.core.colony.buildings.modules.CitizenIncentiveModule;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_BURNOUT;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import com.google.common.collect.ImmutableList;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.deathfrog.mctradepost.MCTPConfig;
import com.deathfrog.mctradepost.api.colony.buildings.ModBuildings;
import com.deathfrog.mctradepost.api.colony.buildings.jobs.MCTPModJobs;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ResortGuestListModule;
import com.deathfrog.mctradepost.core.entity.ai.workers.minimal.EntityAIBurnoutTask;
import com.deathfrog.mctradepost.core.entity.ai.workers.minimal.Vacationer;
import com.deathfrog.mctradepost.core.entity.ai.workers.minimal.Vacationer.VacationState;
import com.deathfrog.mctradepost.api.entity.pets.PetHelper;
import com.deathfrog.mctradepost.api.advancements.MCTPAdvancementTriggers;
import com.deathfrog.mctradepost.api.resort.DemandSuppliedContext;
import com.deathfrog.mctradepost.api.resort.CheckInLostContext;
import com.deathfrog.mctradepost.api.resort.CheckInLostReason;
import com.deathfrog.mctradepost.api.util.EconomicConstants;
import com.deathfrog.mctradepost.api.resort.IResortVisitorProvider;
import com.deathfrog.mctradepost.api.resort.RelaxationSpotResult;
import com.deathfrog.mctradepost.api.resort.ResortOperationResult;
import com.deathfrog.mctradepost.api.resort.ResortReservation;
import com.deathfrog.mctradepost.api.resort.ResortReservationResult;
import com.deathfrog.mctradepost.api.resort.ResortVisitContext;
import com.deathfrog.mctradepost.api.resort.ResortVisitState;
import com.deathfrog.mctradepost.api.resort.ResortVisitQueryResult;
import com.deathfrog.mctradepost.api.resort.ResortVisitSnapshot;
import com.deathfrog.mctradepost.api.resort.ResortVisitorRegistry;
import com.deathfrog.mctradepost.api.colony.buildings.moduleviews.ExternalResortGuestView;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.crafting.IGenericRecipe;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.CraftingUtils;
import com.minecolonies.api.util.StatsUtil;
import com.minecolonies.core.util.AdvancementUtils;
import com.minecolonies.api.util.OptionalPredicate;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.Containers;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/*
 * Inspired by, and modeled after, a combination of the Hospital and Restaurant
 */
public class BuildingResort extends AbstractBuilding
{
    public static final Logger LOGGER = LogUtils.getLogger();

    protected final static String GUEST_TAG_ID = "guests";
    private static final String EXTERNAL_VISITS_TAG_ID = "externalResortVisits";
    private static final int CHECK_IN_DISTANCE = 4;
    protected final static int ADVERTISING_COOLDOWN_MAX = MCTPConfig.advertisingCooldown.get();      // In colony ticks (500 regular
                                                                                                     // ticks)
    protected int advertisingCooldown = ADVERTISING_COOLDOWN_MAX;
    protected final static String RELAXATION_STATION_TAG = "relaxation_station";

    public final static String VACATIONS_COMPLETED = "vacations.completed";  // Used for stats.
    public final static String TREATS_SERVED = "treats.served";              // Used for stats.

    public final static int GUESTS_PER_LEVEL = MCTPConfig.guestsPerResortLevel.get();

    /**
     * Whether we did init tags
     */
    private boolean initTags = false;

    /**
     * Sitting positions
     */
    private List<BlockPos> sitPositions;

    /**
     * Current sitting index
     */
    private int lastSitting = -1;

    // Keep a map of who the resort has "advertized" to (who has had the
    // EntityAIBurnoutTask added to their AI)
    // This is deliberately global across all resorts.
    protected static Map<Integer, EntityAIBurnoutTask> advertisingMap = new HashMap<Integer, EntityAIBurnoutTask>();

    private final Map<Integer, Vacationer> guests = new ConcurrentHashMap<Integer, Vacationer>();
    private final Map<UUID, ExternalResortVisit> externalVisits = new ConcurrentHashMap<UUID, ExternalResortVisit>();

    public BuildingResort(@NotNull IColony colony, BlockPos pos)
    {
        super(colony, pos);
    }

    @Override
    public String getSchematicName()
    {
        return ModBuildings.RESORT_ID;
    }

    /**
     * Makes a reservation for the given guest at the resort.
     * <p>If the resort has enough capacity (i.e., the guest count is less than the maximum allowed), the guest is added to the list of
     * guests, the guest's state is set to RESERVED, and the guest is linked to this resort.
     * <p>
     * 
     * @param guest the guest to make a reservation for
     * @return true if the reservation was successful, false otherwise
     */
    public boolean makeReservation(Vacationer guest)
    {
        if (guests.size() + externalVisits.size() < (getBuildingLevel() * GUESTS_PER_LEVEL))
        {
            TraceUtils.dynamicTrace(TRACE_BURNOUT,
                () -> LOGGER.info("New reservation for {} to fix {}.", guest.getCivilianId(), guest.getBurntSkill()));
            guest.setState(Vacationer.VacationState.RESERVED);
            guest.setResort(this);
            this.guests.put(guest.getCivilianId(), guest);

            ResortGuestListModule module = this.getModule(ResortGuestListModule.class);
            if (module != null)
            {
                module.markDirty();
            }

            return true;
        }

        return false;
    }

    /**
     * Determines if the resort has reached maximum capacity.
     * 
     * @return true if the resort is full, false otherwise
     */
    public boolean isFull()
    {
        return guests.size() + externalVisits.size() >= (getBuildingLevel() * GUESTS_PER_LEVEL);
    }

    /**
     * Retrieves the level of the primary skill of the guest services worker assigned to this resort. If there is no guest services
     * worker, or the worker is not assigned to a module, or the module does not have a primary skill, this method returns 0.
     * 
     * @return the level of the primary skill of the guest services worker, or 0 if no suitable worker is found.
     */
    public int getGuestServicesSkillLevel()
    {
        WorkerBuildingModule module =
            this.getModule(WorkerBuildingModule.class, m -> m.getJobEntry() == MCTPModJobs.guestservices.get());

        if (module == null)
        {
            return 0;
        }

        ICitizenData worker = module.getAssignedCitizen().get(0);

        if (worker == null)
        {
            return 0;
        }

        int skill = worker.getCitizenSkillHandler().getLevel(module.getPrimarySkill());

        return skill;
    }

    /**
     * Called every tick that the colony updates.
     * 
     * @param colony the colony that this building is a part of
     */
    @Override
    public void onColonyTick(IColony colony)
    {
        super.onColonyTick(colony);

        // Clear out the guests list when there is no worker here, or the building is destroyed, etc. and don't do any of the
        // advertising logic.
        if (this.getBuildingLevel() <= 0 || !this.hasModule(WorkerBuildingModule.class) ||
            this.getModule(WorkerBuildingModule.class, m -> m.getJobEntry() == MCTPModJobs.guestservices.get())
                .getAssignedCitizen()
                .isEmpty())
        {
            for (Vacationer guest : guests.values())
            {
                removeGuestFile(guest.getCivilianId());
            }
            cancelAllExternalVisits();
            return;
        }

        validateExternalVisitors();

        for (Vacationer guest : getGuests())
        {
            if (guest.getState() == VacationState.CHECKED_OUT || guest.getBurntSkill() == null)
            {
                continue;
            }

            final ICitizenData guestData = colony.getCitizenManager().getCivilian(guest.getCivilianId());
            if (guestData == null || guestData.getJob() == null)
            {
                TraceUtils.dynamicTrace(TRACE_BURNOUT,
                    () -> LOGGER.info("Cancelling vacation for unemployed guest {} at resort {} in colony {}.",
                        guest.getCivilianId(), getPosition(), colony.getID()));
                removeGuestFile(guest.getCivilianId());
                continue;
            }

            if (guestData.getEntity().isEmpty())
            {
                continue;
            }

            AbstractEntityCitizen entity = guestData.getEntity().get();
            if (!entity.isDead())
            {
                resumeGuestVacation(entity, guest, false);
            }

        }

        advertisingCooldown--;

        if (advertisingCooldown > 0) return;

        /* Once the resort is built, citizens start thinking about vacations... */
        colony.getCitizenManager().getCitizens().forEach(citizen -> {
            Optional<AbstractEntityCitizen> citizenEntity = citizen.getEntity();
            if (citizenEntity.isPresent() && citizenEntity.get() instanceof EntityCitizen && !citizenEntity.get().isDead())
            {
                EntityCitizen advertisingTarget = (EntityCitizen) citizenEntity.get();

                if (citizen.getJob() != null)
                {
                    EntityAIBurnoutTask burnoutTask = advertisingMap.get(advertisingTarget.getCivilianID());
                    if (burnoutTask == null || !burnoutTask.isForCitizen(advertisingTarget))
                    {
                        // Citizens who have jobs get the EntityAIBurnoutTask added to their AI

                        burnoutTask = new EntityAIBurnoutTask(advertisingTarget);  // Note that this adds the task
                                                                                   // to the AI automatically
                        advertisingMap.put(advertisingTarget.getCivilianID(), burnoutTask);

                        Vacationer guest = guests.get(advertisingTarget.getCivilianID());
                        if (guest != null)
                        {
                            burnoutTask.setVacationTracker(guest);
                        }

                        TraceUtils.dynamicTrace(TRACE_BURNOUT,
                            () -> LOGGER.info("Added EntityAIBurnoutTask to " + advertisingTarget.getName()));
                    }
                }
            }
        });

        advertisingCooldown = ADVERTISING_COOLDOWN_MAX;
    }

    /**
     * Reattach a persisted guest reservation to the citizen's burnout AI and nudge it back into the vacation flow.
     *
     * @param citizen the summoned citizen.
     * @param guest the resort guest file.
     * @return true when the vacation was active and the resume event was queued.
     */
    public boolean resumeGuestVacation(final AbstractEntityCitizen citizen, final Vacationer guest, boolean force)
    {
        if (!(citizen instanceof EntityCitizen entityCitizen) || guest == null)
        {
            return false;
        }

        if (guest.getState() == VacationState.CHECKED_OUT || guest.getBurntSkill() == null)
        {
            return false;
        }

        final ICitizenData citizenData = getColony().getCitizenManager().getCivilian(guest.getCivilianId());
        if (citizenData == null || citizenData.getJob() == null)
        {
            return false;
        }

        if (guest.getTargetLevel() > 0
            && CitizenIncentiveModule.getNormalLevel(citizenData, guest.getBurntSkill()) >= guest.getTargetLevel())
        {
            return false;
        }

        guest.setResort(this);
        EntityAIBurnoutTask burnoutTask = advertisingMap.get(entityCitizen.getCivilianID());
        if (burnoutTask == null || !burnoutTask.isForCitizen(entityCitizen))
        {
            burnoutTask = new EntityAIBurnoutTask(entityCitizen);
            advertisingMap.put(entityCitizen.getCivilianID(), burnoutTask);
        }

        if (!force && burnoutTask.isTrackingVacation(guest))
        {
            return false;
        }

        burnoutTask.resumeVacation(guest);

        TraceUtils.dynamicTrace(TRACE_BURNOUT,
            () -> LOGGER.info("Queued vacation resume for guest {} at resort {}.", guest.getCivilianId(), getPosition()));

        return true;
    }

    /**
     * Deserializes the NBT data for the building, restoring its state from the provided CompoundTag. Iterates through the list of
     * patient citizens stored in the NBT, and populates the guests map with their data, if not already present.
     *
     * @param provider The holder lookup provider for item and block references.
     * @param compound The CompoundTag containing the serialized state of the building.
     */
    @Override
    public void deserializeNBT(@NotNull HolderLookup.@NotNull Provider provider, CompoundTag compound)
    {
        super.deserializeNBT(provider, compound);
        guests.clear();
        externalVisits.clear();

        ListTag guestTagList = compound.getList(GUEST_TAG_ID, 10);

        for (int i = 0; i < guestTagList.size(); ++i)
        {
            CompoundTag vacationCompound = guestTagList.getCompound(i);
            int guestId = vacationCompound.getInt("id");
            if (!this.guests.containsKey(guestId))
            {
                Vacationer guestFile = new Vacationer(vacationCompound);
                guestFile.setResort(this);
                this.guests.put(guestId, guestFile);
            }
        }

        ListTag externalVisitTags = compound.getList(EXTERNAL_VISITS_TAG_ID, 10);
        for (int i = 0; i < externalVisitTags.size(); i++)
        {
            try
            {
                ExternalResortVisit visit = ExternalResortVisit.read(externalVisitTags.getCompound(i), provider);
                externalVisits.put(visit.getVisitId(), visit);
            }
            catch (RuntimeException exception)
            {
                LOGGER.error("Unable to restore an external resort visit at {}.", getPosition(), exception);
            }
        }

        /* Deliberate choice to forgoe attempting to serialize injected burnout tasks 
        *  and their corresponding vacations, and instead let advertising cooldown start 
        *  at 0 and allow citizens to re-evaluate their need for a vacation immedately upon restart.
        */
        advertisingCooldown = 0;
    }

    /**
     * Serializes the NBT data for the building, including the list of vacationers who have been checked in.
     * 
     * @param provider The holder lookup provider for item and block references.
     * @return The serialized CompoundTag containing the state of the building.
     */
    public CompoundTag serializeNBT(@NotNull HolderLookup.Provider provider)
    {
        CompoundTag compound = super.serializeNBT(provider);
        ListTag guestTagList;
        Iterator<Vacationer> guestIterator;
        CompoundTag guestCompound;

        if (!this.guests.isEmpty())
        {
            guestTagList = new ListTag();
            guestIterator = this.guests.values().iterator();

            while (guestIterator.hasNext())
            {
                Vacationer guest = guestIterator.next();
                guestCompound = new CompoundTag();
                guest.write(guestCompound);
                guestTagList.add(guestCompound);
            }

            compound.put(GUEST_TAG_ID, guestTagList);
        }

        if (!externalVisits.isEmpty())
        {
            ListTag externalVisitTags = new ListTag();
            for (ExternalResortVisit visit : externalVisits.values())
            {
                externalVisitTags.add(visit.write(provider));
            }
            compound.put(EXTERNAL_VISITS_TAG_ID, externalVisitTags);
        }

        return compound;
    }

    /**
     * Called when the building has finished upgrading. Resets the flag to re-check for tagged positions.
     * <p>This is necessary because the when the building is upgraded, we need to re-read the positions to ensure that any new ones in
     * the new level are known.
     */
    @Override
    public void onUpgradeComplete(@Nullable Blueprint blueprint, int newLevel)
    {
        initTags = false;
        super.onUpgradeComplete(blueprint, newLevel);
    }

    /**
     * Reads the tag positions
     */
    public void initTagPositions()
    {
        if (initTags)
        {
            return;
        }

        sitPositions = getLocationsFromTag(RELAXATION_STATION_TAG);
        initTags = !sitPositions.isEmpty();
    }

    /**
     * Gets the next sitting position to use for eating. Positions are selected in round-robin order using the same cursor as external
     * Resort visitors.
     *
     * @return eating position to sit at
     */
    public BlockPos getNextSittingPosition()
    {
        return getNextSittingPosition(Set.of());
    }

    /**
     * Gets the next sitting position that is not excluded, advancing the shared round-robin cursor only when a position is selected.
     *
     * @param excludedPositions positions that cannot currently be assigned
     * @return the next eligible sitting position, or {@code null} when no eligible position exists
     */
    @Nullable
    private BlockPos getNextSittingPosition(final Set<BlockPos> excludedPositions)
    {
        initTagPositions();

        if (sitPositions.isEmpty())
        {
            LOGGER.warn("No relaxation stations found in this resort.");
            return null;
        }

        for (int offset = 1; offset <= sitPositions.size(); offset++)
        {
            int candidateIndex = Math.floorMod(lastSitting + offset, sitPositions.size());
            BlockPos candidate = sitPositions.get(candidateIndex);
            if (!excludedPositions.contains(candidate))
            {
                lastSitting = candidateIndex;
                return candidate;
            }
        }

        return null;
    }

    /**
     * Attempts to admit an external or logical visitor.
     *
     * @param reservation immutable reservation request
     * @return admission outcome
     */
    public ResortReservationResult reserveExternalVisitor(final ResortReservation reservation)
    {
        if (reservation == null || reservation.providerId() == null || reservation.visitorKey() == null
            || reservation.visitorKey().isBlank() || reservation.displayName() == null || reservation.providerData() == null)
        {
            return new ResortReservationResult(ResortReservationResult.Status.INVALID_REQUEST, Optional.empty());
        }
        if (ResortVisitorRegistry.get(reservation.providerId()).isEmpty())
        {
            return new ResortReservationResult(ResortReservationResult.Status.UNKNOWN_PROVIDER, Optional.empty());
        }
        for (ItemStack demand : reservation.demands())
        {
            if (demand.isEmpty() || demand.getCount() <= 0)
            {
                return new ResortReservationResult(ResortReservationResult.Status.INVALID_REQUEST, Optional.empty());
            }
        }
        for (IBuilding colonyBuilding : getColony().getServerBuildingManager().getBuildings().values())
        {
            if (colonyBuilding instanceof BuildingResort otherResort
                && otherResort.hasExternalVisitor(reservation.providerId(), reservation.visitorKey()))
            {
                return new ResortReservationResult(ResortReservationResult.Status.DUPLICATE_VISITOR, Optional.empty());
            }
        }
        if (isFull())
        {
            return new ResortReservationResult(ResortReservationResult.Status.FULL, Optional.empty());
        }
        UUID visitId = UUID.randomUUID();
        externalVisits.put(visitId, new ExternalResortVisit(visitId, reservation));
        markGuestListDirty();
        return new ResortReservationResult(ResortReservationResult.Status.ACCEPTED, Optional.of(visitId));
    }

    /**
     * Queries an active external or logical visit owned by this Resort.
     *
     * @param visitId visit ID
     * @return found snapshot or a visit-not-found result
     */
    public ResortVisitQueryResult getExternalVisit(final UUID visitId)
    {
        ExternalResortVisit visit = externalVisits.get(visitId);
        if (visit == null)
        {
            return new ResortVisitQueryResult(ResortVisitQueryResult.Status.VISIT_NOT_FOUND, Optional.empty());
        }
        ResortVisitSnapshot snapshot = new ResortVisitSnapshot(
            visit.getVisitId(),
            visit.getState(),
            Optional.ofNullable(visit.getRelaxationSpot()),
            createRemainingDemands(visit),
            visit.getEntityId().isPresent());
        return new ResortVisitQueryResult(ResortVisitQueryResult.Status.FOUND, Optional.of(snapshot));
    }

    /**
     * Assigns a free tagged relaxation position to a visit.
     *
     * @param visitId visit ID
     * @return assigned position or failure reason
     */
    public RelaxationSpotResult acquireRelaxationSpot(final UUID visitId)
    {
        ExternalResortVisit visit = externalVisits.get(visitId);
        if (visit == null)
        {
            return new RelaxationSpotResult(ResortOperationResult.VISIT_NOT_FOUND, Optional.empty());
        }
        if (visit.getRelaxationSpot() != null)
        {
            return new RelaxationSpotResult(ResortOperationResult.SUCCESS, Optional.of(visit.getRelaxationSpot()));
        }
        Set<BlockPos> occupied = new HashSet<BlockPos>();
        for (ExternalResortVisit otherVisit : externalVisits.values())
        {
            if (otherVisit.getRelaxationSpot() != null)
            {
                occupied.add(otherVisit.getRelaxationSpot());
            }
        }
        BlockPos position = getNextSittingPosition(occupied);
        if (position != null)
        {
            visit.setRelaxationSpot(position);
            markGuestListDirty();
            return new RelaxationSpotResult(ResortOperationResult.SUCCESS, Optional.of(position));
        }
        return new RelaxationSpotResult(ResortOperationResult.NO_RELAXATION_SPOT, Optional.empty());
    }

    /**
     * Releases a visit's relaxation spot without changing its visit state.
     *
     * @param visitId visit ID
     * @return operation outcome
     */
    public ResortOperationResult releaseRelaxationSpot(final UUID visitId)
    {
        ExternalResortVisit visit = externalVisits.get(visitId);
        if (visit == null)
        {
            return ResortOperationResult.VISIT_NOT_FOUND;
        }
        visit.setRelaxationSpot(null);
        markGuestListDirty();
        return ResortOperationResult.SUCCESS;
    }

    /**
     * Explicitly checks in a logical visitor or a physical visitor near its assigned relaxation spot.
     *
     * @param visitId visit ID
     * @return operation outcome
     */
    @SuppressWarnings("null")
    public ResortOperationResult checkInExternalVisitor(final UUID visitId)
    {
        ExternalResortVisit visit = externalVisits.get(visitId);
        if (visit == null)
        {
            return ResortOperationResult.VISIT_NOT_FOUND;
        }

        if (visit.getState() != ResortVisitState.RESERVED)
        {
            return ResortOperationResult.INVALID_STATE;
        }

        if (visit.getEntityId().isPresent())
        {
            Optional<LivingEntity> entity = resolveExternalEntity(visit);
            if (entity.isEmpty())
            {
                return ResortOperationResult.ENTITY_UNAVAILABLE;
            }
            if (entity.get().level() != getColony().getWorld())
            {
                return ResortOperationResult.WRONG_DIMENSION;
            }
            if (visit.getRelaxationSpot() == null
                || entity.get().blockPosition().distManhattan(visit.getRelaxationSpot()) > CHECK_IN_DISTANCE)
            {
                return ResortOperationResult.TOO_FAR_AWAY;
            }
        }
        visit.setState(ResortVisitState.CHECKED_IN);
        markGuestListDirty();
        return ResortOperationResult.SUCCESS;
    }

    /**
     * Cancels an unfinished external visit.
     *
     * @param visitId visit ID
     * @return operation outcome
     */
    public ResortOperationResult cancelExternalVisit(final UUID visitId)
    {
        ExternalResortVisit visit = externalVisits.remove(visitId);
        if (visit == null)
        {
            return ResortOperationResult.VISIT_NOT_FOUND;
        }

        ResortVisitorRegistry.get(visit.getProviderId()).ifPresent(provider -> {
            try
            {
                provider.onCancelled(createContext(visit));
            }
            catch (RuntimeException exception)
            {
                LOGGER.error("Resort provider {} failed while cancelling visit {}.", visit.getProviderId(), visitId, exception);
            }
        });

        visit.setState(ResortVisitState.CANCELLED);
        markGuestListDirty();
        return ResortOperationResult.SUCCESS;
    }

    /**
     * Summons a loaded physical visitor to this resort in the same dimension.
     *
     * @param visitId visit ID
     * @return operation outcome
     */
    public ResortOperationResult summonExternalVisitor(final UUID visitId)
    {
        ExternalResortVisit visit = externalVisits.get(visitId);
        if (visit == null)
        {
            return ResortOperationResult.VISIT_NOT_FOUND;
        }
        
        if (visit.getEntityId().isEmpty())
        {
            return ResortOperationResult.NOT_PHYSICAL;
        }

        Optional<IResortVisitorProvider> provider = ResortVisitorRegistry.get(visit.getProviderId());
        if (provider.isEmpty())
        {
            return ResortOperationResult.PROVIDER_UNAVAILABLE;
        }

        @SuppressWarnings("null")
        Optional<LivingEntity> entity = provider.get().resolveEntity(
            (ServerLevel) getColony().getWorld(), visit.getEntityId().get(), createContext(visit));
        if (entity.isEmpty())
        {
            return ResortOperationResult.ENTITY_UNAVAILABLE;
        }

        if (entity.get().level() != getColony().getWorld())
        {
            return ResortOperationResult.WRONG_DIMENSION;
        }

        Optional<BlockPos> target = PetHelper.findNearbyValidSpawn(entity.get(), getPosition(), 3);
        if (target.isEmpty())
        {
            return ResortOperationResult.FAILED;
        }

        BlockPos position = target.get();
        entity.get().teleportTo(position.getX() + 0.5D, position.getY(), position.getZ() + 0.5D);
        try
        {
            provider.get().onSummoned(createContext(visit));
        }
        catch (RuntimeException exception)
        {
            LOGGER.error("Resort provider {} failed while handling summon for visit {}.",
                visit.getProviderId(), visit.getVisitId(), exception);
        }
        return ResortOperationResult.SUCCESS;
    }

    ExternalResortVisit getExternalVisitReadyForService()
    {
        for (ExternalResortVisit visit : externalVisits.values())
        {
            if (visit.getState() == ResortVisitState.CHECKED_IN || visit.getState() == ResortVisitState.PENDING)
            {
                return visit;
            }
        }
        return null;
    }

    ResortVisitContext createContext(final ExternalResortVisit visit)
    {
        return new ResortVisitContext(visit.getVisitId(), (ServerLevel) getColony().getWorld(), getPosition(), visit.getProviderData());
    }

    @SuppressWarnings("null")
    Optional<LivingEntity> resolveExternalEntity(final ExternalResortVisit visit)
    {
        Optional<IResortVisitorProvider> provider = ResortVisitorRegistry.get(visit.getProviderId());
        if (provider.isEmpty() || visit.getEntityId().isEmpty())
        {
            return Optional.empty();
        }
        return provider.get().resolveEntity((ServerLevel) getColony().getWorld(), visit.getEntityId().get(), createContext(visit));
    }

    void completeExternalVisit(final ExternalResortVisit visit)
    {
        externalVisits.remove(visit.getVisitId());
        visit.setState(ResortVisitState.COMPLETED);
        markGuestListDirty();
    }

    /**
     * Returns the next outstanding external demand that Guest Services should acquire.
     *
     * @return copied demand stack with the remaining quantity, or an empty stack when no checked-in visit needs an item
     */
    public ItemStack getNextExternalDemand()
    {
        ExternalResortVisit visit = getExternalVisitReadyForService();
        if (visit == null)
        {
            return ItemStack.EMPTY;
        }
        for (int i = 0; i < visit.getDemands().size(); i++)
        {
            ItemStack demand = visit.getDemands().get(i);
            int remaining = demand.getCount() - visit.getDelivered(i);
            if (remaining > 0)
            {
                ItemStack result = demand.copy();
                result.setCount(remaining);
                return result;
            }
        }
        satisfyExternalVisit(visit);
        return ItemStack.EMPTY;
    }

    /**
     * Creates client-safe snapshots of external visitors for the guest-list module.
     *
     * @return immutable external guest snapshots
     */
    public List<ExternalResortGuestView> getExternalGuestViews()
    {
        List<ExternalResortGuestView> result = new java.util.ArrayList<ExternalResortGuestView>();
        for (ExternalResortVisit visit : externalVisits.values())
        {
            result.add(new ExternalResortGuestView(visit.getVisitId(), visit.getDisplayName(), visit.getState(),
                createRemainingDemands(visit), visit.getEntityId().isPresent()));
        }
        return List.copyOf(result);
    }

    /**
     * Extracts and supplies as much of the next demand as the worker currently carries. Provider ownership begins only after its
     * callback returns normally; failed handoffs are returned to resort inventory or dropped safely.
     *
     * @param workerInventory Guest Services inventory
     * @return true when an item was delivered or an empty-demand visit was completed
     */
    @SuppressWarnings("null")
    public boolean deliverNextExternalDemand(final IItemHandler workerInventory)
    {
        ExternalResortVisit visit = getExternalVisitReadyForService();
        if (visit == null)
        {
            return false;
        }
        if (visit.isSatisfied())
        {
            satisfyExternalVisit(visit);
            return true;
        }
        Optional<IResortVisitorProvider> provider = ResortVisitorRegistry.get(visit.getProviderId());
        if (provider.isEmpty())
        {
            visit.setState(ResortVisitState.PROVIDER_ERROR);
            markGuestListDirty();
            return false;
        }
        for (int demandIndex = 0; demandIndex < visit.getDemands().size(); demandIndex++)
        {
            ItemStack demand = visit.getDemands().get(demandIndex);
            int remaining = demand.getCount() - visit.getDelivered(demandIndex);
            if (remaining <= 0)
            {
                continue;
            }
            for (int slot = 0; slot < workerInventory.getSlots(); slot++)
            {
                ItemStack candidate = workerInventory.getStackInSlot(slot);

                if (candidate == null) continue;

                if (!ItemStack.isSameItemSameComponents(candidate, demand))
                {
                    continue;
                }
                ItemStack supplied = workerInventory.extractItem(slot, Math.min(remaining, candidate.getCount()), false);
                if (supplied.isEmpty())
                {
                    return false;
                }
                try
                {
                    provider.get().onDemandSupplied(new DemandSuppliedContext(createContext(visit), demandIndex, supplied.copy()));
                    visit.addDelivered(demandIndex, supplied.getCount());
                    if (visit.isSatisfied())
                    {
                        satisfyExternalVisit(visit);
                    }
                    else
                    {
                        visit.setState(ResortVisitState.PENDING);
                        markGuestListDirty();
                    }
                    return true;
                }
                catch (RuntimeException exception)
                {
                    LOGGER.error("Resort provider {} rejected demand {} for visit {}.", visit.getProviderId(), demandIndex,
                        visit.getVisitId(), exception);
                    ItemStack remainder = ItemHandlerHelper.insertItemStacked(workerInventory, supplied, false);
                    remainder = ItemHandlerHelper.insertItemStacked(getItemHandlerCap(), remainder, false);
                    if (!remainder.isEmpty())
                    {
                        Containers.dropItemStack(getColony().getWorld(), getPosition().getX(), getPosition().getY(),
                            getPosition().getZ(), remainder);
                    }
                    visit.setState(ResortVisitState.PROVIDER_ERROR);
                    markGuestListDirty();
                    return false;
                }
            }
            return false;
        }
        return false;
    }

    private void satisfyExternalVisit(final ExternalResortVisit visit)
    {
        Optional<IResortVisitorProvider> provider = ResortVisitorRegistry.get(visit.getProviderId());
        if (provider.isEmpty())
        {
            visit.setState(ResortVisitState.PROVIDER_ERROR);
            markGuestListDirty();
            return;
        }
        visit.setState(ResortVisitState.SATISFYING);
        try
        {
            provider.get().onSatisfied(createContext(visit));
        }
        catch (RuntimeException exception)
        {
            LOGGER.error("Resort provider {} failed to satisfy visit {}.", visit.getProviderId(), visit.getVisitId(), exception);
            visit.setState(ResortVisitState.PROVIDER_ERROR);
            markGuestListDirty();
            return;
        }
        StatsUtil.trackStat(this, VACATIONS_COMPLETED, 1);
        AdvancementUtils.TriggerAdvancementPlayersForColony(getColony(), player -> {
            if (player != null)
            {
                MCTPAdvancementTriggers.COMPLETE_VACATION.get().trigger(player);
            }
        });
        int incomeGenerated = MCTPConfig.vacationIncome.get() * MCTPConfig.tradeCoinValue.get();
        getColony().getStatisticsManager().incrementBy(EconomicConstants.CURRENT_BALANCE, incomeGenerated, getColony().getDay());
        completeExternalVisit(visit);
    }

    private void validateExternalVisitors()
    {
        for (ExternalResortVisit visit : externalVisits.values())
        {
            boolean activelyServiceable = visit.getState() == ResortVisitState.CHECKED_IN
                || visit.getState() == ResortVisitState.PENDING;
            if (visit.getEntityId().isEmpty() || !activelyServiceable)
            {
                continue;
            }

            Optional<LivingEntity> entity = resolveExternalEntity(visit);
            CheckInLostReason reason = null;
            if (entity.isEmpty())
            {
                reason = CheckInLostReason.ENTITY_UNAVAILABLE;
            }
            else if (entity.get().level() != getColony().getWorld())
            {
                reason = CheckInLostReason.WRONG_DIMENSION;
            }

            if (reason == null)
            {
                continue;
            }

            BlockPos previousRelaxationSpot = visit.getRelaxationSpot();
            visit.setState(ResortVisitState.RESERVED);
            visit.setRelaxationSpot(null);
            markGuestListDirty();
            notifyCheckInLost(visit, reason, previousRelaxationSpot);
        }
    }

    private List<ItemStack> createRemainingDemands(final ExternalResortVisit visit)
    {
        List<ItemStack> remainingDemands = new java.util.ArrayList<ItemStack>();
        for (int i = 0; i < visit.getDemands().size(); i++)
        {
            int remaining = visit.getDemands().get(i).getCount() - visit.getDelivered(i);
            if (remaining > 0)
            {
                ItemStack demand = visit.getDemands().get(i).copy();
                demand.setCount(remaining);
                remainingDemands.add(demand);
            }
        }
        return List.copyOf(remainingDemands);
    }

    private void notifyCheckInLost(
        final ExternalResortVisit visit,
        final CheckInLostReason reason,
        final BlockPos previousRelaxationSpot)
    {
        Optional<IResortVisitorProvider> provider = ResortVisitorRegistry.get(visit.getProviderId());
        if (provider.isEmpty())
        {
            return;
        }
        try
        {
            provider.get().onCheckInLost(new CheckInLostContext(
                createContext(visit),
                reason,
                Optional.ofNullable(previousRelaxationSpot)));
        }
        catch (RuntimeException exception)
        {
            LOGGER.error("Resort provider {} failed while handling lost check-in for visit {}.",
                visit.getProviderId(), visit.getVisitId(), exception);
        }
    }

    private boolean hasExternalVisitor(final net.minecraft.resources.ResourceLocation providerId, final String visitorKey)
    {
        for (ExternalResortVisit visit : externalVisits.values())
        {
            if (visit.getProviderId().equals(providerId) && visit.getVisitorKey().equals(visitorKey))
            {
                return true;
            }
        }
        return false;
    }

    private void cancelAllExternalVisits()
    {
        List<UUID> visitIds = new java.util.ArrayList<UUID>(externalVisits.keySet());
        for (UUID visitId : visitIds)
        {
            cancelExternalVisit(visitId);
        }
    }

    private void markGuestListDirty()
    {
        ResortGuestListModule module = getModule(ResortGuestListModule.class);
        if (module != null)
        {
            module.markDirty();
        }
        markDirty();
    }

    /**
     * Returns a list of all guests currently checked in to this resort.
     * 
     * @return a list of all guests currently checked in to this resort.
     */
    public List<Vacationer> getGuests()
    {
        Collection<Vacationer> guests = this.guests.values();

        if (guests.isEmpty())
        {
            return ImmutableList.of();
        }

        return ImmutableList.copyOf(guests);
    }

    /**
     * Retrieves the guest information for the specified citizen ID.
     * 
     * @param civilianId the ID of the citizen whose guest information is to be retrieved.
     * @return the Vacationer object corresponding to the given citizen ID, or null if not found.
     */
    public Vacationer getGuestFile(int civilianId)
    {
        return this.guests.get(civilianId);
    }

    /**
     * Removes all guest information from the resort's records, effectively clearing out all of the guests at once. This is intended
     * for use when the resort is being removed from the colony, or to resolve unfinished vacations.
     */
    public void clearGuests()
    {
        for (Vacationer guest : this.guests.values())
        {
            guest.reset();
        }

        ResortGuestListModule module = this.getModule(ResortGuestListModule.class);
        if (module != null)
        {
            module.markDirty();
        }

        this.guests.clear();
        cancelAllExternalVisits();
    }

    /**
     * Removes the guest file for the given citizen ID from the resort's records. If the guest is currently checked in, this will
     * "check them out" and remove their information from the map.
     *
     * @param civilianId the ID of the citizen to check out
     */
    public void removeGuestFile(int civilianId)
    {
        Vacationer guest = guests.get(civilianId);

        if (guest != null)
        {
            TraceUtils.dynamicTrace(TRACE_BURNOUT, () -> LOGGER.info("Checking out guest {}.", civilianId));
            guest.setBurntSkill(null);
            guest.setState(VacationState.CHECKED_OUT);
            guest.setResort(null);
            guests.remove(civilianId);

            ResortGuestListModule module = this.getModule(ResortGuestListModule.class);
            if (module != null)
            {
                module.markDirty();
            }
        }
    }

    public static class CraftingModule extends AbstractCraftingBuildingModule.Crafting
    {
        /**
         * Create a new module.
         *
         * @param jobEntry the entry of the job.
         */
        public CraftingModule(final JobEntry jobEntry)
        {
            super(jobEntry);
        }

        @NotNull
        @Override
        public OptionalPredicate<ItemStack> getIngredientValidator()
        {
            // How do we populate the ingredient validator.
            return CraftingUtils.getIngredientValidatorBasedOnTags(MCTPModJobs.BARTENDER_TAG).combine(super.getIngredientValidator());
        }

        @Override
        public boolean isRecipeCompatible(@NotNull final IGenericRecipe recipe)
        {
            if (!super.isRecipeCompatible(recipe)) return false;

            final Optional<Boolean> isRecipeAllowed = CraftingUtils.isRecipeCompatibleBasedOnTags(recipe, MCTPModJobs.BARTENDER_TAG);
            if (isRecipeAllowed.isPresent()) return isRecipeAllowed.get();

            return false;
        }
    }

    /**
     * Should a citizen give the vacation interaction?
     * 
     * @param citizen
     * @return
     */
    public static boolean vacationInteractionPredicate(ICitizenData citizen)
    {
        if (citizen == null || citizen.getColony() == null)
        {
            return false;
        } 
        
        
        if (!citizen.getEntity().isPresent())
        {
            return false;
        }

        BlockPos bestResort = citizen.getColony().getServerBuildingManager().getBestBuilding(citizen.getEntity().get(), BuildingResort.class);

        if (bestResort == null)
        {
            return false;
        }

        IBuilding resortCandidate = citizen.getColony().getServerBuildingManager().getBuilding(bestResort);

        if (resortCandidate == null || !(resortCandidate instanceof BuildingResort resort))
        {
            return false;
        }

        Vacationer vacationFile = resort.getGuestFile(citizen.getEntity().get().getCivilianID());

        if (vacationFile == null)
        {
            return false;
        }

        boolean expectsService = vacationFile.getState() == VacationState.RESERVED
            || vacationFile.getState() == VacationState.CHECKED_IN
            || vacationFile.getState() == VacationState.PENDING
            || vacationFile.getState() == VacationState.REQUESTED;

        long currentGameTime = citizen.getEntity().get().level().getGameTime();

        if (expectsService
            && vacationFile.isServiceGracePeriodComplete(currentGameTime)
            && citizen.getStatus() == EntityAIBurnoutTask.VACATION_STATUS
            && resortCandidate.isInBuilding(citizen.getLastPosition()))
        {
            return true;
        }

        return false;
    }
}
