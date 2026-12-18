package com.deathfrog.mctradepost.core.livestock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

class LivestockManagerTest
{
    private static final String COUNT = "count";
    private static final String PREFIX = "minecraft:";
    private static final String COW = "cow";

    @Test
    void builtInDefinitionsPreserveTrainerRequirements() throws IOException
    {
        checkAnimal(COW, "minecolonies:durum", 2, 0);
        checkAnimal("pig", "minecraft:beetroot", 2, 0);
        checkAnimal("chicken", "minecraft:wheat_seeds", 2, 0);
        checkAnimal("sheep", "minecraft:wheat", 2, 0);
        checkAnimal("horse", "minecraft:golden_carrot", 3, 1);
        checkAnimal("bee", "minecraft:dandelion", 3, 1);
        checkAnimal("rabbit", "minecraft:carrot", 3, 1);
        checkAnimal("armadillo", "minecraft:spider_eye", 4, 2);
        checkAnimal("frog", "minecraft:slime_ball", 4, 2);
    }

    private void checkAnimal(String name, String item, int price, int exotic) throws IOException
    {
        String path = "/data/mctradepost/livestock/" + name + ".json";
        try (InputStream stream = getClass().getResourceAsStream(path))
        {
            assertNotNull(stream, path);
            JsonObject data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject trigger = data.getAsJsonObject("summoning");
            assertEquals(PREFIX + name, data.get("entity").getAsString());
            assertEquals(item, trigger.get("item").getAsString());
            assertEquals(16, LivestockManager.integer(trigger, COUNT, 1));
            assertEquals(price, LivestockManager.integer(data, "coin_cost", 1));
            assertEquals(exotic, LivestockManager.integer(data, "exotic_level", 0));
        }
    }

    @Test
    void rejectsMissingNonPositiveFractionalAndOverflowingCounts()
    {
        JsonObject data = new JsonObject();
        assertThrows(IllegalArgumentException.class, () -> LivestockManager.integer(data, COUNT, 1));
        data.addProperty(COUNT, 0);
        assertThrows(IllegalArgumentException.class, () -> LivestockManager.integer(data, COUNT, 1));
        data.addProperty(COUNT, 1.5);
        assertThrows(ArithmeticException.class, () -> LivestockManager.integer(data, COUNT, 1));
        data.addProperty(COUNT, Long.MAX_VALUE);
        assertThrows(ArithmeticException.class, () -> LivestockManager.integer(data, COUNT, 1));
    }

    @Test
    void originalOrderWinsBeforeNamespacedAdditions()
    {
        List<ResourceLocation> expected = List.of(ResourceLocation.parse("mctradepost:cow"),
            ResourceLocation.parse("mctradepost:armadillo"), ResourceLocation.parse("alpha:yak"),
            ResourceLocation.parse("beta:cow"));
        List<ResourceLocation> reversed = new ArrayList<>(expected);
        Collections.reverse(reversed);
        reversed.sort(LivestockManager.PROCUREMENT_ORDER);
        assertEquals(expected, reversed);
    }
}
