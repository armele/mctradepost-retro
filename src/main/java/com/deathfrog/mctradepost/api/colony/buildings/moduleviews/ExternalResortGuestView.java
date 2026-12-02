package com.deathfrog.mctradepost.api.colony.buildings.moduleviews;

import java.util.List;
import java.util.UUID;

import com.deathfrog.mctradepost.api.resort.ResortVisitState;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Client-safe display data for an external resort visitor.
 *
 * @param visitId visit identifier used by resort actions
 * @param displayName provider-supplied display name
 * @param state current visit state
 * @param demands remaining item demands
 * @param physical whether the visitor has a real entity
 */
public record ExternalResortGuestView(
    UUID visitId,
    Component displayName,
    ResortVisitState state,
    List<ItemStack> demands,
    boolean physical)
{
}
