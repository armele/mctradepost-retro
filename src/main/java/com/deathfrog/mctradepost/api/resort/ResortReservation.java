package com.deathfrog.mctradepost.api.resort;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.ArrayList;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Immutable request to admit a visitor to a resort.
 *
 * <p>The provider data and demand stacks are defensively copied. Demands cannot be changed after admission. An entity UUID is required
 * for a physical visitor and absent for a logical visitor.</p>
 *
 * @param providerId registered provider ID
 * @param visitorKey stable provider-scoped identity used to reject concurrent vacations
 * @param displayName name shown in resort user interfaces
 * @param providerData opaque, provider-versioned persistent data
 * @param demands exact item-and-component demands; stack counts are required quantities
 * @param entityId physical visitor UUID, or empty for a logical visitor
 */
public record ResortReservation(
    ResourceLocation providerId,
    String visitorKey,
    Component displayName,
    CompoundTag providerData,
    List<ItemStack> demands,
    Optional<UUID> entityId)
{
    /**
     * Creates a reservation request and takes defensive copies of mutable inputs.
     *
     * @param providerId registered provider ID
     * @param visitorKey stable provider-scoped visitor identity
     * @param displayName visitor name for user interfaces
     * @param providerData immutable provider payload
     * @param demands exact item demands
     * @param entityId entity UUID, or empty for a logical visitor
     */
    public ResortReservation
    {
        providerData = providerData.copy();
        List<ItemStack> copiedDemands = new ArrayList<ItemStack>();
        for (ItemStack demand : demands)
        {
            copiedDemands.add(demand.copy());
        }
        demands = List.copyOf(copiedDemands);
    }

    /**
     * Returns a defensive copy of provider data.
     *
     * @return copied opaque provider data
     */
    @Override
    public CompoundTag providerData()
    {
        return providerData.copy();
    }

    /**
     * Returns defensive copies of all demands.
     *
     * @return immutable copied demand list
     */
    @Override
    public List<ItemStack> demands()
    {
        List<ItemStack> copiedDemands = new ArrayList<ItemStack>();
        for (ItemStack demand : demands)
        {
            copiedDemands.add(demand.copy());
        }
        return List.copyOf(copiedDemands);
    }
}
