package com.deathfrog.mctradepost.api.wishingwell;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingMarketplace;
import com.deathfrog.mctradepost.core.event.wishingwell.WishingWellHandler;
import com.minecolonies.api.colony.IColony;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * One synchronous callback. Never retain world references or the mutable tag after return.
 * Ownership is best effort because dropped stacks may merge. Check permissions separately.
 *
 * @param level server world containing the well
 * @param marketplace owning Marketplace
 * @param wellPosition immutable well center
 * @param ritualId datapack definition ID, independent of the effect ID
 * @param definition original configuration
 * @param companionItems detached stacks covering only the required quantity, excluding coins
 * @param offeringPlayerId observed companion thrower, empty for unknown or mixed ownership
 * @param pending true during retries and pending cancellation
 * @param attempt one-based number of the current or last attempt
 * @param startedGameTime game tick of the initial attempt
 * @param data private mutable handler data persisted while pending, initially empty
 */
public record RitualContext(@Nonnull ServerLevel level, @Nonnull BuildingMarketplace marketplace, @Nonnull BlockPos wellPosition,
    @Nonnull ResourceLocation ritualId, @Nonnull IRitualDefinition definition, @Nonnull List<ItemStack> companionItems,
    @Nonnull Optional<UUID> offeringPlayerId, boolean pending, int attempt, long startedGameTime, @Nonnull CompoundTag data)
{
    /** @return the colony owning this Marketplace */
    public IColony colony()
    {
        return marketplace.getColony();
    }

    /** @return the identified player if currently online, including in another dimension */
    @SuppressWarnings("null")
    public Optional<ServerPlayer> offeringPlayer()
    {
        return offeringPlayerId.map(id -> level.getServer().getPlayerList().getPlayer(id));
    }

    /** Plays the standard Trade Post particles and sound at the well. */
    public void showRitualEffect()
    {
        WishingWellHandler.showRitualEffect(level, wellPosition);
    }
}
