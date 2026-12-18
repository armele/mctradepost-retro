package com.deathfrog.mctradepost.core.event.wishingwell;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.wishingwell.IRitualHandler;
import com.deathfrog.mctradepost.api.wishingwell.RitualCancellationReason;
import com.deathfrog.mctradepost.api.wishingwell.RitualContext;
import com.deathfrog.mctradepost.api.wishingwell.RitualHandlerRegistry;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingMarketplace;
import com.deathfrog.mctradepost.core.event.wishingwell.ritual.RitualState;
import com.deathfrog.mctradepost.core.event.wishingwell.ritual.RitualState.RitualResult;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Isolates add-on callbacks from payment management and the server tick loop. */
final class ExternalRituals
{
    private static final String FAILURE = "Ritual {} (effect {}) in colony {} at {} failed during {}";

    private ExternalRituals()
    {
    }

    static RitualResult execute(@Nonnull ServerLevel level, BuildingMarketplace marketplace, BlockPos pos, ResourceLocation id, RitualState state)
    {
        String effect = state.originalDefinition.effect();
        IRitualHandler handler = RitualHandlerRegistry.find(effect).orElse(null);
        if (handler == null)
        {
            return RitualResult.UNRECOGNIZED;
        }
        try
        {
            if (!state.isPending())
            {
                state.attemptLimit = Math.clamp(handler.maxAttempts(), 1, 100);
                state.intervalTicks = Math.clamp(handler.retryIntervalTicks(), 0, 72000);
            }
            return switch (handler.execute(context(level, marketplace, pos, id, state)))
            {
                case COMPLETED -> RitualResult.COMPLETED;
                case PENDING -> RitualResult.PENDING;
                case FAILED -> RitualResult.FAILED;
            };
        }
        catch (RuntimeException exception)
        {
            WishingWellHandler.LOGGER.error(FAILURE, id, effect, marketplace.getColony().getID(), pos, "execution", exception);
            return RitualResult.FAILED;
        }
    }

    static void cancel(@Nonnull ServerLevel level, BuildingMarketplace marketplace, BlockPos pos, RitualState state, RitualCancellationReason reason)
    {
        String effect = state.originalDefinition.effect();
        IRitualHandler handler = RitualHandlerRegistry.find(effect).orElse(null);
        if (handler != null)
        {
            ResourceLocation id = state.getPendingRitualId();
            try
            {
                handler.onCancelled(context(level, marketplace, pos, id, state), reason);
            }
            catch (RuntimeException exception)
            {
                WishingWellHandler.LOGGER.error(FAILURE, id, effect, marketplace.getColony().getID(), pos, reason, exception);
            }
        }
    }

    @SuppressWarnings("null")
    private static RitualContext context(@Nonnull ServerLevel level, BuildingMarketplace marketplace, BlockPos pos, ResourceLocation id, RitualState state)
    {
        List<ItemStack> companions = new ArrayList<>();
        int remaining = state.originalDefinition.companionItemCount();
        if (state.isPending())
        {
            // Escrow always stores companion stacks first, followed by the payment.
            for (ItemStack stack : state.getEscrowedItems())
            {
                if (remaining <= 0)
                {
                    break;
                }
                companions.add(stack);
                remaining -= stack.getCount();
            }
        }
        else
        {
            for (ItemEntity entity : state.companionItems)
            {
                if (remaining <= 0)
                {
                    break;
                }
                ItemStack stack = entity.getItem();
                int count = Math.min(remaining, stack.getCount());
                companions.add(stack.copyWithCount(count));
                remaining -= count;
            }
        }
        
        return new RitualContext(level, marketplace, pos.immutable(), id, state.originalDefinition, List.copyOf(companions),
            Optional.ofNullable(state.offeringPlayerId), state.isPending(), state.isPending() ? state.getPendingAttempts() : 1,
            state.isPending() ? state.getPendingStartedGameTime() : level.getGameTime(), state.handlerData);
    }
}
