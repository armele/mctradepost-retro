package com.deathfrog.mctradepost.api.resort;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/**
 * Read-only snapshot of an active Resort visit.
 *
 * @param visitId stable visit ID
 * @param state current visit state
 * @param relaxationSpot currently assigned relaxation spot
 * @param remainingDemands exact remaining item quantities
 * @param physical true when the visit is backed by a real entity
 */
public record ResortVisitSnapshot(
    UUID visitId,
    ResortVisitState state,
    Optional<BlockPos> relaxationSpot,
    List<ItemStack> remainingDemands,
    boolean physical)
{
    /**
     * Creates an immutable snapshot with defensive demand copies.
     *
     * @param visitId stable visit ID
     * @param state current visit state
     * @param relaxationSpot currently assigned relaxation spot
     * @param remainingDemands exact remaining item quantities
     * @param physical true for an entity-backed visit
     */
    public ResortVisitSnapshot
    {
        List<ItemStack> copiedDemands = new ArrayList<ItemStack>();
        for (ItemStack demand : remainingDemands)
        {
            copiedDemands.add(demand.copy());
        }
        remainingDemands = List.copyOf(copiedDemands);
    }

    /**
     * Returns defensive copies of remaining demands.
     *
     * @return immutable copied demand list
     */
    @Override
    public List<ItemStack> remainingDemands()
    {
        List<ItemStack> copiedDemands = new ArrayList<ItemStack>();
        for (ItemStack demand : remainingDemands)
        {
            copiedDemands.add(demand.copy());
        }
        return List.copyOf(copiedDemands);
    }
}
