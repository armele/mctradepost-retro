package com.deathfrog.mctradepost.core.event.wishingwell;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.core.event.wishingwell.ritual.RitualState;
import com.deathfrog.mctradepost.core.event.wishingwell.ritual.RitualDefinition;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.minecolonies.api.util.NBTUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.INBTSerializable;

public class WellLocations implements INBTSerializable<CompoundTag> {
    private static final String TAG_ACTIVE_RITUALS = "ActiveRituals";
    private static final String TAG_ESCROWED_ITEMS = "EscrowedItems";
    private static final String TAG_KNOWN_WELLS = "KnownWells";
    private static final String TAG_PENDING_ATTEMPTS = "PendingAttempts";
    private static final String TAG_PENDING_RITUAL = "PendingRitual";
    private static final String TAG_PENDING_STARTED = "PendingStarted";
    private static final String TAG_PLAYER = "OfferingPlayer";
    private static final String TAG_DATA = "HandlerData";
    private static final String TAG_DEFINITION = "OriginalDefinition";
    private static final String TAG_LIMIT = "AttemptLimit";
    private static final String TAG_INTERVAL = "RetryInterval";
    private static final String TAG_NEXT = "NextAttempt";
    private static final String TAG_LAST_USED = "LastUsed";
    private static final String TAG_POSITION = "Pos";

    private final Map<BlockPos, RitualState> activeRituals = new HashMap<>();
    private final Set<BlockPos> knownWells = new HashSet<>();

    public Map<BlockPos, RitualState> getActiveRituals() {
        return activeRituals;
    }

    public Set<BlockPos> getKnownWells() {
        return knownWells;
    }

    /** {@inheritDoc} */
    @SuppressWarnings("null")
    @Override
    public CompoundTag serializeNBT(@Nonnull HolderLookup.Provider provider)
    {
        CompoundTag tag = new CompoundTag();

        ListTag ritualList = new ListTag();
        for (Map.Entry<BlockPos, RitualState> entry : activeRituals.entrySet())
        {
            BlockPos pos = entry.getKey();
            RitualState state = entry.getValue();

            if (pos == null)
            {
                continue;
            }

            CompoundTag ritualTag = new CompoundTag();
            Tag posTag = NBTUtils.writeBlockPos(pos);
            
            if (posTag != null)
            {
                ritualTag.put(TAG_POSITION, posTag);
            }

            ritualTag.putLong(TAG_LAST_USED, state.lastUsed);

            if (state.isPending())
            {
                ritualTag.putString(TAG_PENDING_RITUAL, state.getPendingRitualId().toString());
                ritualTag.putLong(TAG_PENDING_STARTED, state.getPendingStartedGameTime());
                ritualTag.putInt(TAG_PENDING_ATTEMPTS, state.getPendingAttempts());

                if (state.offeringPlayerId != null)
                {
                    ritualTag.putUUID(TAG_PLAYER, state.offeringPlayerId);
                }
                if (state.originalDefinition != null)
                {
                    ritualTag.putString(TAG_DEFINITION, RitualDefinition.CODEC.encodeStart(JsonOps.INSTANCE,
                        state.originalDefinition).getOrThrow().toString());
                }
                ritualTag.put(TAG_DATA, state.handlerData.copy());
                ritualTag.putInt(TAG_LIMIT, state.attemptLimit);
                ritualTag.putInt(TAG_INTERVAL, state.intervalTicks);
                ritualTag.putLong(TAG_NEXT, state.nextAttempt);

                ListTag escrowedItems = new ListTag();
                for (ItemStack stack : state.getEscrowedItems())
                {
                    escrowedItems.add(stack.saveOptional(provider));
                }
                ritualTag.put(TAG_ESCROWED_ITEMS, escrowedItems);
            }
            ritualList.add(ritualTag);
        }
        tag.put(TAG_ACTIVE_RITUALS, ritualList);

        ListTag wellList = new ListTag();
        for (BlockPos pos : knownWells)
        {
            wellList.add(NBTUtils.writeBlockPos(pos));
        }
        tag.put(TAG_KNOWN_WELLS, wellList);

        return tag;
    }

    /** {@inheritDoc} */
    @SuppressWarnings("null")
    @Override
    public void deserializeNBT(@Nonnull HolderLookup.Provider provider, @Nonnull CompoundTag tag)
    {
        activeRituals.clear();
        knownWells.clear();

        ListTag ritualList = tag.getList(TAG_ACTIVE_RITUALS, Tag.TAG_COMPOUND);
        for (Tag t : ritualList)
        {
            CompoundTag ritualTag = (CompoundTag) t;
            BlockPos pos = NBTUtils.readBlockPos(ritualTag.get(TAG_POSITION));

            RitualState state = new RitualState();

            // Make lists null for now; we’ll rebuild them from the world on first tick/usage.
            state.baseCoins = null;
            state.goldCoins = null;
            state.diamondCoins = null;
            state.companionItems = null;

            state.lastUsed = ritualTag.getLong(TAG_LAST_USED);

            if (ritualTag.contains(TAG_PENDING_RITUAL, Tag.TAG_STRING))
            {
                ResourceLocation ritualId = ResourceLocation.tryParse(ritualTag.getString(TAG_PENDING_RITUAL));
                if (ritualId != null)
                {
                    List<ItemStack> escrowedItems = new java.util.ArrayList<>();
                    ListTag itemList = ritualTag.getList(TAG_ESCROWED_ITEMS, Tag.TAG_COMPOUND);
                    for (int itemIndex = 0; itemIndex < itemList.size(); itemIndex++)
                    {
                        escrowedItems.add(ItemStack.parseOptional(provider, itemList.getCompound(itemIndex)));
                    }
                    state.beginPending(ritualId, ritualTag.getLong(TAG_PENDING_STARTED), escrowedItems);
                    if (ritualTag.hasUUID(TAG_PLAYER))
                    {
                        state.offeringPlayerId = ritualTag.getUUID(TAG_PLAYER);
                    }
                    if (ritualTag.contains(TAG_DEFINITION))
                    {
                        try
                        {
                            state.originalDefinition = RitualDefinition.CODEC.parse(JsonOps.INSTANCE,
                                JsonParser.parseString(ritualTag.getString(TAG_DEFINITION))).getOrThrow();
                        }
                        catch (RuntimeException exception)
                        {
                            WishingWellHandler.LOGGER.warn("Cannot restore definition of pending ritual {} at {}", ritualId, pos, exception);
                        }
                    }
                    state.handlerData = ritualTag.getCompound(TAG_DATA).copy();
                    if (ritualTag.contains(TAG_LIMIT))
                    {
                        state.attemptLimit = Math.clamp(ritualTag.getInt(TAG_LIMIT), 1, 100);
                    }
                    state.intervalTicks = Math.clamp(ritualTag.getInt(TAG_INTERVAL), 0, 72000);
                    state.nextAttempt = ritualTag.getLong(TAG_NEXT);
                    int savedAttempts = Math.min(state.attemptLimit, ritualTag.getInt(TAG_PENDING_ATTEMPTS));
                    while (state.getPendingAttempts() < savedAttempts)
                    {
                        state.incrementPendingAttempts();
                    }
                }
            }

            activeRituals.put(pos, state);
        }

        ListTag wellList = tag.getList(TAG_KNOWN_WELLS, Tag.TAG_INT_ARRAY);
        for (Tag t : wellList)
        {
            BlockPos pos = NBTUtils.readBlockPos((IntArrayTag) t);
            knownWells.add(pos);
        }
    }

}
