package com.deathfrog.mctradepost.api.entity.pets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class PetDamageCauseTest
{
    @Test
    void groupsFireAndDescribesEnvironmentalDamage()
    {
        final String fire = PetDamageCause.damageName(ResourceLocation.withDefaultNamespace("in_fire"));
        assertEquals("fire", fire);
        assertEquals(fire, PetDamageCause.damageName(ResourceLocation.withDefaultNamespace("on_fire")));
        assertEquals("drowning", PetDamageCause.damageName(ResourceLocation.withDefaultNamespace("drown")));
        assertEquals("suffocation", PetDamageCause.damageName(ResourceLocation.withDefaultNamespace("in_wall")));
        assertEquals(PetDamageCause.UNKNOWN, PetDamageCause.damageName(ResourceLocation.withDefaultNamespace("generic")));
    }

    @Test
    void formatsModdedDamagePaths()
    {
        assertEquals("magic frost bite", PetDamageCause.damageName(ResourceLocation.parse("example:magic/frost_bite")));
    }

    @Test
    void distinguishesOutcomesAndEscapesStatisticsDelimiters()
    {
        final String pet = "Wolf";
        assertEquals("Wolf died to unknown cause", PetDamageCause.description(pet, PetDamageCause.UNKNOWN, false));
        assertEquals("Wolf saved from Mage’s pet, elite", PetDamageCause.description(pet, "Mage's pet; elite", true));
    }
}
