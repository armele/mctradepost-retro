package com.deathfrog.mctradepost.core.client.gui.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.deathfrog.mctradepost.core.client.gui.modules.PetAssignmentState.Row;

import net.minecraft.core.BlockPos;

class PetAssignmentStateTest
{
    private static final BlockPos FIRST = new BlockPos(10, 64, 5);
    private static final BlockPos SECOND = new BlockPos(20, 64, 10);
    private static final List<BlockPos> CHOICES = List.of(BlockPos.ZERO, FIRST, SECOND);
    private final PetAssignmentState state = new PetAssignmentState();
    private final Row pet = new Row(UUID.randomUUID(), FIRST);
    private final Row other = new Row(UUID.randomUUID(), null);

    @Test
    void eighthPetCanJoinAnOpenSevenPetWindow()
    {
        final List<Row> roster = new ArrayList<>();
        for (int i = 0; i < 7; i++)
        {
            roster.add(new Row(UUID.randomUUID(), SECOND));
        }
        state.reconcile(roster, 0);
        roster.add(pet);
        state.reconcile(roster, 1);
        assertEquals(FIRST, state.displayed(roster.get(7)));
        assertNull(state.select(pet, 7, roster, CHOICES, 1, 1));
        assertEquals(SECOND, state.select(pet, 7, roster, CHOICES, 2, 1));
    }

    @Test
    void staleRowsCannotActOnReplacementsOrRemovedPets()
    {
        final List<Row> reordered = List.of(other, pet);
        assertFalse(pet.matches(reordered, 0));
        assertTrue(pet.matches(reordered, 1));
        assertFalse(pet.matches(reordered, -1));
        assertFalse(pet.matches(List.of(), 0));
        assertNull(state.select(pet, 0, reordered, CHOICES, 0, 1));
        assertNull(state.select(pet, 0, List.of(new Row(pet.uuid(), SECOND)), CHOICES, 0, 1));
    }

    @Test
    void pendingSelectionsFollowUuidAndAllowOtherPetsToChange()
    {
        final List<Row> roster = List.of(pet, other);
        assertEquals(SECOND, state.select(pet, 0, roster, CHOICES, 2, 0));
        assertEquals(FIRST, state.select(other, 1, roster, CHOICES, 1, 0));
        final List<Row> reordered = List.of(other, pet);
        state.reconcile(reordered, 1);
        assertEquals(SECOND, state.displayed(pet));
        assertNull(state.select(pet, 1, reordered, CHOICES, 2, 1));
        final Row confirmed = new Row(pet.uuid(), SECOND);
        state.reconcile(List.of(confirmed), 2);
        assertEquals(BlockPos.ZERO, state.displayed(other));
        assertEquals(BlockPos.ZERO, state.select(confirmed, 0, List.of(confirmed), CHOICES, 0, 2));
    }

    @Test
    void missingLocationSurvivesInvalidSelectionsAndCanBeCleared()
    {
        final List<BlockPos> choices = List.of(BlockPos.ZERO);
        assertNull(state.select(pet, 0, List.of(pet), choices, -1, 0));
        assertNull(state.select(pet, 0, List.of(pet), choices, 1, 0));
        assertEquals(FIRST, state.displayed(pet));
        assertEquals(BlockPos.ZERO, state.select(pet, 0, List.of(pet), choices, 0, 0));
    }

    @Test
    void conflictingServerUpdateOrTimeoutRestoresServerValue()
    {
        final List<Row> roster = List.of(pet);
        state.select(pet, 0, roster, CHOICES, 2, 0);
        state.reconcile(roster, 100);
        assertEquals(FIRST, state.displayed(pet));
        assertEquals(SECOND, state.select(pet, 0, roster, CHOICES, 2, 101));
        final Row changed = new Row(pet.uuid(), BlockPos.ZERO);
        state.reconcile(List.of(changed), 102);
        assertEquals(BlockPos.ZERO, state.displayed(changed));
    }
}
