package com.deathfrog.mctradepost.core.event.wishingwell;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.core.event.wishingwell.ritual.RitualState;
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

            if (pos == null) continue;

            CompoundTag ritualTag = new CompoundTag();
            Tag posTag = NBTUtils.writeBlockPos(pos);
            
            if (posTag != null)
            {
                ritualTag.put(TAG_POSITION, posTag);
            }

            ritualTag.putLong("LastUsed", state.lastUsed);

            if (state.isPending())
            {
                ritualTag.putString(TAG_PENDING_RITUAL, state.getPendingRitualId().toString());
                ritualTag.putLong(TAG_PENDING_STARTED, state.getPendingStartedGameTime());
                ritualTag.putInt(TAG_PENDING_ATTEMPTS, state.getPendingAttempts());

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
            BlockPos pos = NBTUtils.readBlockPos(ritualTag.getCompound(TAG_POSITION));

            RitualState state = new RitualState();

            // Make lists null for now; we’ll rebuild them from the world on first tick/usage.
            state.baseCoins = null;
            state.goldCoins = null;
            state.diamondCoins = null;
            state.companionItems = null;

            state.lastUsed = ritualTag.getLong("LastUsed");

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
                    int savedAttempts = ritualTag.getInt(TAG_PENDING_ATTEMPTS);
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
