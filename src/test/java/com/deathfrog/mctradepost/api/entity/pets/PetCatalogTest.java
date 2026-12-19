package com.deathfrog.mctradepost.api.entity.pets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class PetCatalogTest
{
    private static final ResourceLocation WOLF = ResourceLocation.parse("mctradepost:pet_wolf");
    private static final ResourceLocation OTTER = ResourceLocation.parse("example:pet_otter");
    private static final ResourceLocation BONE = ResourceLocation.parse("minecraft:bone");
    private static final ResourceLocation SALMON = ResourceLocation.parse("minecraft:salmon");
    private static final String LEGACY_WOLF = "Wolf";

    // The catalog uses registry keys. Only the public setup adapter needs live Minecraft objects.
    private final PetDefinition wolf = new PetDefinition(null, null, 16, 3, 0);
    private final PetDefinition otter = new PetDefinition(null, null, 16, 3, 1);
    private final PetCatalog catalog = new PetCatalog();

    @SuppressWarnings("null")
    @Test
    void resolvesLegacyAndNamespacedRecordsAndSkipsMissingTypes()
    {
        catalog.add(WOLF, BONE, wolf);
        catalog.addLegacyName(LEGACY_WOLF, wolf);
        assertSame(wolf, catalog.resolve(LEGACY_WOLF));
        assertSame(wolf, catalog.resolve(WOLF.toString()));
        assertEquals(LEGACY_WOLF, catalog.legacyName(wolf));
        assertNull(catalog.resolve(OTTER.toString()));
        assertNull(catalog.resolve("invalid id"));
        catalog.add(OTTER, SALMON, otter);
        assertSame(otter, catalog.resolve(OTTER.toString()));
        assertNull(catalog.legacyName(otter));
    }

    @Test
    void ordersBuiltInsBeforeSortedAddOnsRegardlessOfSetupOrder()
    {
        PetDefinition badger = new PetDefinition(null, null, 1, 0, 0);
        catalog.add(OTTER, SALMON, otter);
        catalog.add(WOLF, BONE, wolf);
        catalog.addLegacyName(LEGACY_WOLF, wolf);
        catalog.add(ResourceLocation.parse("example:pet_badger"), ResourceLocation.parse("example:berry"), badger);
        assertEquals(List.of(wolf, badger, otter), catalog.definitions());
    }

    @Test
    void rejectsConflictsWithoutConsumingTheOtherKey()
    {
        catalog.add(WOLF, BONE, wolf);
        assertThrows(IllegalArgumentException.class, () -> catalog.add(WOLF, SALMON, otter));
        assertThrows(IllegalArgumentException.class, () -> catalog.add(OTTER, BONE, otter));
        catalog.add(OTTER, SALMON, otter);
        assertSame(wolf, catalog.get(WOLF));
        assertSame(otter, catalog.get(OTTER));
    }

    @Test
    void rejectsInvalidRequirementsBeforeReservingKeys()
    {
        assertThrows(IllegalArgumentException.class, () -> catalog.add(WOLF, BONE, new PetDefinition(null, null, 0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> catalog.add(WOLF, BONE, new PetDefinition(null, null, 1, -1, 0)));
        assertThrows(IllegalArgumentException.class, () -> catalog.add(WOLF, BONE, new PetDefinition(null, null, 1, 0, -1)));
        catalog.add(WOLF, BONE, wolf);
        assertSame(wolf, catalog.get(WOLF));
    }
}
