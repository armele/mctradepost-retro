package com.deathfrog.mctradepost.core.event.wishingwell.ritual;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;
class RitualStateTest
{
    @Test
    void pendingStateTracksAttemptsAndClears()
    {
        RitualState state = new RitualState();
        ResourceLocation ritualId = ResourceLocation.fromNamespaceAndPath("mctradepost", "raid_summon");

        state.beginPending(ritualId, 1200L, List.of());

        assertTrue(state.isPending());
        assertEquals(ritualId, state.getPendingRitualId());
        assertEquals(1200L, state.getPendingStartedGameTime());
        assertEquals(1, state.getPendingAttempts());
        assertTrue(state.getEscrowedItems().isEmpty());

        state.incrementPendingAttempts();
        assertEquals(2, state.getPendingAttempts());

        state.clearPending();
        assertFalse(state.isPending());
        assertTrue(state.getEscrowedItems().isEmpty());
    }

    @Test
    void nullEntityPoolsHaveZeroItems()
    {
        RitualState state = new RitualState();

        assertEquals(0, state.entityCount(null));
    }
}
