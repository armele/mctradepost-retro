package com.deathfrog.mctradepost.api.entity.pets.goals;

import static com.deathfrog.mctradepost.api.util.TraceUtils.TRACE_PETOTHERGOALS;

import java.util.EnumSet;
import java.util.Optional;

import javax.annotation.Nonnull;

import org.slf4j.Logger;
import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.entity.pets.ITradePostPet;
import com.deathfrog.mctradepost.api.entity.pets.PetFeeding;
import com.deathfrog.mctradepost.api.util.ItemHandlerHelpers;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.api.util.PathingUtil;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.minecolonies.api.util.IItemHandlerCapProvider;
import com.minecolonies.api.util.InventoryUtils;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

public class WalkToWorkPositionGoal<P extends Animal & ITradePostPet> extends Goal
{
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final int MAX_TRIES = 10;
    private static final int RETRY_COOLDOWN = 10;
    private static final String NBT_LAST_RUN_DAY = "mctradepost:walk_to_work_last_day";
    private final P mob;
    private BlockPos targetPos;
    private static final int SUPPLY_RECHECK_TICKS = 200;
    private long nextSupplyCheck;
    private final double speedModifier;
    private final double stopDistanceSq; // squared distance to stop
    private boolean emergencyThisRun = false;
    private int pathTries = 0;
    private int feedingTries = 0;
    private int retryCooldown = 0;
    private int ticksRunning = 0;
    private static final int HARD_TIMEOUT_TICKS = 20 * 30; // ~30 seconds
    private Vec3 lastProgress = null;
    private int staleTicks = 0;
    private int chestCheckCooldown = 0;

    public WalkToWorkPositionGoal(P mob, @Nonnull BlockPos workPos, double speed, double stopDistance)
    {
        this.mob = mob;
        this.targetPos = PathingUtil.findTopOfWaterColumn(mob.level(), workPos);

        if (this.targetPos == null)
        {
            this.targetPos = workPos;
        }

        this.speedModifier = speed;
        this.stopDistanceSq = stopDistance * stopDistance;
        this.setFlags(NullnessBridge.assumeNonnull(EnumSet.of(Goal.Flag.MOVE)));
    }

    /**
     * Allows a daily visit and additional trips for injured pets that have exhausted their kibble.
     *
     * @return whether the pet can visit its loaded work location now
     */
    @Override
    public boolean canUse()
    {
        Level level = mob.level();
        BlockPos work = mob.getWorkLocation();
        if (level.isClientSide() || !mob.isAlive() || work == null || BlockPos.ZERO.equals(work)
            || targetPos == null || !level.isInWorldBounds(targetPos) || !level.isLoaded(work))
        {
            return false;
        }

        emergencyThisRun = mob.getHealth() < mob.getMaxHealth() && PetFeeding.missingKibble(mob) == PetFeeding.RESERVE;
        if (!hasRunToday(currentDay()))
        {
            return emergencyThisRun || (level.getDayTime() % 24000L < 12000 && !isWithinDistance());
        }

        if (!emergencyThisRun || level.getGameTime() < nextSupplyCheck)
        {
            return false;
        }

        nextSupplyCheck = level.getGameTime() + SUPPLY_RECHECK_TICKS;
        Optional<IItemHandlerCapProvider> provider = ItemHandlerHelpers.getProvider(level, work, null);
        return provider.isPresent()
            && InventoryUtils.getItemCountInItemHandler(provider.get().getItemHandlerCap(), MCTradePostMod.KIBBLE.get()) > 0;
    }

    /**
     * Determines if the goal can continue to run.
     * 
     * This goal can continue to run if the pet is not on the client side, if the target position is not BlockPos.ZERO, if the pet is injured, or if the pet is not within the stop distance of the target position and the navigation is not done.
     * 
     * @return true if the goal can continue to run, false otherwise
     */
    @Override
    public boolean canContinueToUse() 
    {
        if (mob.level().isClientSide()) return false;
        if (!mob.isAlive()) return false;
        if (BlockPos.ZERO.equals(targetPos)) return false;
        if (ticksRunning >= HARD_TIMEOUT_TICKS) return false;

        final boolean stillInjured = mob.getHealth() < mob.getMaxHealth();

        if (emergencyThisRun) 
        {
            // End emergency if we’re no longer injured
            if (!stillInjured) return false;

            // If we can’t reach and we’ve exhausted retries, bail so others can run
            if (pathTries >= MAX_TRIES && mob.getNavigation().isDone() && !isWithinDistance()) 
            {
                return false;
            }

            // If we reached, allow up to MAX_TRIES “no food” checks; otherwise keep trying to move
            if (isWithinDistance()) 
            {
                return (feedingTries < MAX_TRIES);
            } 
            else 
            {
                // still trying to path there
                return pathTries < MAX_TRIES;
            }
        }

        // Normal (non-emergency) daytime run
        return !isWithinDistance() && !mob.getNavigation().isDone();
    }
    /**
     * Retries navigation to the work location and picks up enough kibble to fill the pet's reserve on arrival.
     */
    @Override
    public void tick()
    {
        ticksRunning++;

        final Vec3 localLastProgress = lastProgress;
        final BlockPos localTargetPos = targetPos;
        final P localMob = mob;
        final Level localLevel = localMob.level();

        if (localLevel == null || localLevel.isClientSide())
        {
            return;
        }

        if (localLastProgress == null)
        {
            lastProgress = localMob.position();
            return;
        }

        if (localMob.position().distanceToSqr(localLastProgress) < 0.25) 
        {
            staleTicks++;
        }
        else
        {
            staleTicks = 0;
            lastProgress = localMob.position();
        }

        if (ticksRunning >= HARD_TIMEOUT_TICKS || staleTicks >= 60)
        {
            localMob.getNavigation().stop();
            ticksRunning = HARD_TIMEOUT_TICKS;
            return;
        }

        if (localTargetPos == null || localTargetPos.equals(BlockPos.ZERO))
        {
            return;
        }

        if (isWithinDistance())
        {
            if (chestCheckCooldown-- > 0)
            {
                return;
            }
            // scan every 5 ticks
            chestCheckCooldown = 5; 

            BlockPos work = localMob.getWorkLocation();
            if (work == null || BlockPos.ZERO.equals(work))
            {
                return;
            }

            BlockEntity be = localLevel.getBlockEntity(work);

            if (be == null)
            {
                return;
            }

            TraceUtils.dynamicTrace(TRACE_PETOTHERGOALS, () -> LOGGER.info("Pet {} Looking for food in the work location.", localMob.getUUID()));

            // Pick up food from the working location if there is any
            Optional<IItemHandlerCapProvider> optProvider = ItemHandlerHelpers.getProvider(localLevel, work, null);
            if (optProvider.isEmpty())
            {
                return;
            }

            IItemHandlerCapProvider chestHandlerOpt = optProvider.get();

            int missing = PetFeeding.missingKibble(localMob);
            if (missing == 0)
            {
                feedingTries = MAX_TRIES;
            }
            else if (PetFeeding.transferKibble(chestHandlerOpt.getItemHandlerCap(), localMob.getInventory(), missing))
            {
                feedingTries = MAX_TRIES;
                be.setChanged();
            }
            else
            {
                feedingTries++;
            }
        }
        else
        {
            if (retryCooldown > 0)
            {
                retryCooldown--;
            }

            if ((pathTries < MAX_TRIES) && localMob.getNavigation().isDone() && retryCooldown <= 0)
            {
                TraceUtils.dynamicTrace(TRACE_PETOTHERGOALS, () -> LOGGER.info("WalkToWorkPositionGoal.tick: Retry path to {}", localTargetPos));

                PathingUtil.flexiblePathing(localMob, localTargetPos, speedModifier);
                pathTries++;
                feedingTries++;
                retryCooldown = RETRY_COOLDOWN;
            }
        }
    }

    /**
     * Called when the goal is stopped, either because the target has been reached or because the goal was cancelled. If the target has
     * been reached, pick up food from the working location if there is any.
     */
    @Override
    public void stop()
    {
        TraceUtils.dynamicTrace(TRACE_PETOTHERGOALS, () -> LOGGER.info("Pet {} WalkToWorkPositionGoal.stop: {}, {}, {}, {}, {}", mob.getUUID(), emergencyThisRun, feedingTries, pathTries, retryCooldown));

        emergencyThisRun = false;
        feedingTries = 0;
        pathTries = 0;
        retryCooldown = 0;
        mob.getNavigation().stop();
    }


    /**
     * Starts the goal by setting a path towards the target work position. Also resets the state variables like ticksRunning, lastPos, staleTicks, pathTries, feedingTries, and retryCooldown.
     * <p>This method is called when the goal is started. It resets all internal state and starts the navigation of the pet.</p>
     * 
     * @see net.minecraft.world.entity.ai.goal.Goal#start()
     */
    @Override
    public void start()
    {

        if (!hasRunToday(currentDay())) 
        {
            mob.getPersistentData().putLong(NBT_LAST_RUN_DAY, currentDay());
        }
        
        ticksRunning = 0; 
        lastProgress = mob.position(); 
        staleTicks = 0;
        pathTries = 0;
        feedingTries = 0;
        retryCooldown = 0;

        P localMob = mob;
        BlockPos localTargetPos = targetPos;

        if (localMob == null || localTargetPos == null || localTargetPos.equals(BlockPos.ZERO)) return;

        PathingUtil.flexiblePathing(localMob, localTargetPos, speedModifier);
    }

    /**
     * Checks if the pet is within the stopping distance to the target position.
     * This is used to determine if we should stop the goal.
     * @return true if within the stopping distance, false otherwise
     */
    private boolean isWithinDistance()
    {
        BlockPos localTargetPos = targetPos;

        if (localTargetPos == null) return false;

        Vec3 targetCenter = NullnessBridge.assumeNonnull(Vec3.atCenterOf(localTargetPos));
        return mob.position().distanceToSqr(targetCenter) <= stopDistanceSq;
    }

    /**
     * Checks if the walk-to-work goal has been run today.
     * 
     * @param today the current day index
     * @return true if the goal has been run today, false otherwise
     */
    private boolean hasRunToday(long today)
    {
        CompoundTag tag = mob.getPersistentData();
        if (!tag.contains(NBT_LAST_RUN_DAY)) return false; // never ran yet

        return tag.getLong(NBT_LAST_RUN_DAY) == today;
    }

    /**
     * Get the current day index from the game time.
     * <p>The game time cycles every 24000 ticks, so we floor-divide to get the day index.</p>
     * 
     * @return the current day index
     */
    private long currentDay()
    {
        final long gameTime = mob.level().getGameTime();
        return Math.floorDiv(gameTime, 24000L);
    }
}
