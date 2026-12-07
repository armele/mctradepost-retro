package com.deathfrog.mctradepost.core.colony.buildings.workerbuildings;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.deathfrog.mctradepost.api.resort.ResortReservation;
import com.deathfrog.mctradepost.api.resort.ResortVisitState;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Server-side persistent record for a provider-owned resort visit. */
final class ExternalResortVisit
{
    private static final int DATA_VERSION = 1;
    private static final String TAG_VERSION = "version";
    private static final String TAG_VISIT_ID = "visitId";
    private static final String TAG_PROVIDER_ID = "providerId";
    private static final String TAG_VISITOR_KEY = "visitorKey";
    private static final String TAG_DISPLAY_NAME = "displayName";
    private static final String TAG_PROVIDER_DATA = "providerData";
    private static final String TAG_ENTITY_ID = "entityId";
    private static final String TAG_STATE = "state";
    private static final String TAG_RELAXATION_SPOT = "relaxationSpot";
    private static final String TAG_DEMANDS = "demands";
    private static final String TAG_STACK = "stack";
    private static final String TAG_DELIVERED = "delivered";

    private final UUID visitId;
    private final ResourceLocation providerId;
    private final String visitorKey;
    private final Component displayName;
    private final CompoundTag providerData;
    private final List<ItemStack> demands;
    private final int[] delivered;
    private final Optional<UUID> entityId;
    private ResortVisitState state;
    private BlockPos relaxationSpot;

    ExternalResortVisit(final UUID visitId, final ResortReservation reservation)
    {
        this.visitId = visitId;
        this.providerId = reservation.providerId();
        this.visitorKey = reservation.visitorKey();
        this.displayName = reservation.displayName();
        this.providerData = reservation.providerData();
        this.demands = reservation.demands();
        this.delivered = new int[this.demands.size()];
        this.entityId = reservation.entityId();
        this.state = ResortVisitState.RESERVED;
    }

    @SuppressWarnings("null")
    private ExternalResortVisit(final CompoundTag tag, final HolderLookup.Provider lookup)
    {
        this.visitId = tag.getUUID(TAG_VISIT_ID);
        this.providerId = ResourceLocation.parse(tag.getString(TAG_PROVIDER_ID));
        this.visitorKey = tag.getString(TAG_VISITOR_KEY);
        Component parsedDisplayName = Component.Serializer.fromJson(tag.getString(TAG_DISPLAY_NAME), lookup);
        this.displayName = parsedDisplayName == null ? Component.literal("Unknown") : parsedDisplayName;
        this.providerData = tag.getCompound(TAG_PROVIDER_DATA).copy();
        this.entityId = tag.hasUUID(TAG_ENTITY_ID) ? Optional.of(tag.getUUID(TAG_ENTITY_ID)) : Optional.empty();
        this.state = ResortVisitState.valueOf(tag.getString(TAG_STATE));
        this.relaxationSpot = tag.contains(TAG_RELAXATION_SPOT) ? BlockPos.of(tag.getLong(TAG_RELAXATION_SPOT)) : null;
        ListTag demandTags = tag.getList(TAG_DEMANDS, CompoundTag.TAG_COMPOUND);
        this.demands = new ArrayList<ItemStack>();
        this.delivered = new int[demandTags.size()];
        for (int i = 0; i < demandTags.size(); i++)
        {
            CompoundTag demandTag = demandTags.getCompound(i);
            this.demands.add(ItemStack.parseOptional(lookup, demandTag.getCompound(TAG_STACK)));
            this.delivered[i] = demandTag.getInt(TAG_DELIVERED);
        }
    }

    static ExternalResortVisit read(final CompoundTag tag, final HolderLookup.Provider lookup)
    {
        return new ExternalResortVisit(tag, lookup);
    }

    @SuppressWarnings("null")
    CompoundTag write(final HolderLookup.Provider lookup)
    {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_VERSION, DATA_VERSION);
        tag.putUUID(TAG_VISIT_ID, visitId);
        tag.putString(TAG_PROVIDER_ID, providerId.toString());
        tag.putString(TAG_VISITOR_KEY, visitorKey);
        tag.putString(TAG_DISPLAY_NAME, Component.Serializer.toJson(displayName, lookup));
        tag.put(TAG_PROVIDER_DATA, providerData.copy());
        entityId.ifPresent(id -> tag.putUUID(TAG_ENTITY_ID, id));
        tag.putString(TAG_STATE, state.name());
        if (relaxationSpot != null)
        {
            tag.putLong(TAG_RELAXATION_SPOT, relaxationSpot.asLong());
        }
        ListTag demandTags = new ListTag();
        for (int i = 0; i < demands.size(); i++)
        {
            CompoundTag demandTag = new CompoundTag();
            demandTag.put(TAG_STACK, demands.get(i).save(lookup));
            demandTag.putInt(TAG_DELIVERED, delivered[i]);
            demandTags.add(demandTag);
        }
        tag.put(TAG_DEMANDS, demandTags);
        return tag;
    }

    UUID getVisitId() { return visitId; }
    ResourceLocation getProviderId() { return providerId; }
    String getVisitorKey() { return visitorKey; }
    Component getDisplayName() { return displayName; }
    CompoundTag getProviderData() { return providerData.copy(); }
    List<ItemStack> getDemands() { return demands; }
    int getDelivered(final int index) { return delivered[index]; }
    void addDelivered(final int index, final int count) { delivered[index] += count; }
    Optional<UUID> getEntityId() { return entityId; }
    ResortVisitState getState() { return state; }
    void setState(final ResortVisitState state) { this.state = state; }
    BlockPos getRelaxationSpot() { return relaxationSpot; }
    void setRelaxationSpot(final BlockPos relaxationSpot) { this.relaxationSpot = relaxationSpot; }

    boolean isSatisfied()
    {
        for (int i = 0; i < demands.size(); i++)
        {
            if (delivered[i] < demands.get(i).getCount())
            {
                return false;
            }
        }
        return true;
    }
}
