package com.deathfrog.mctradepost.core.event.wishingwell.ritual;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import com.deathfrog.mctradepost.api.wishingwell.IRitualHandler;
import com.deathfrog.mctradepost.api.wishingwell.IRitualDefinition;
import com.deathfrog.mctradepost.api.wishingwell.RitualHandlerRegistry;
import com.deathfrog.mctradepost.api.wishingwell.RitualResult;
import com.deathfrog.mctradepost.core.event.wishingwell.WellLocations;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

class RitualExtensionTest
{
    private static final ResourceLocation ID = ResourceLocation.parse("example:blessings/harvest");
    private static final String PHASE = "phase";
    private static final String PARAMETERS = "parameters";
    private static final String JSON = """
        {
            "companion_item": "minecraft:apple",
            "companion_item_count": 2,
            "effect_type": "example:grow",
            "target": "minecraft:wheat",
            "radius": 5,
            "coin_type": "mctradepost:mctp_coin",
            "coin_cost": 3,
            "parameters": {"stages": [true, 3, "harvest"]}
        }
        """;

    @Test
    void bundledRitualsRemainValidAndUnambiguous() throws IOException
    {
        Set<ResourceLocation> companions = new HashSet<>();
        Path directory = Path.of("src/main/resources/data/mctradepost/rituals");
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.json"))
        {
            for (Path file : files)
            {
                RitualDefinition definition = RitualDefinition.CODEC.parse(JsonOps.INSTANCE,
                    JsonParser.parseString(Files.readString(file))).getOrThrow();
                assertTrue(companions.add(definition.companionItem()), file.toString());
            }
        }
        assertTrue(!companions.isEmpty());
    }

    @Test
    void registrationRequiresExplicitNamespaceAndRejectsDuplicates()
    {
        IRitualHandler handler = context -> RitualResult.COMPLETED;
        ResourceLocation effect = ResourceLocation.parse("example:weather");
        RitualHandlerRegistry.register(effect, handler);
        assertSame(handler, RitualHandlerRegistry.find(effect.toString()).orElseThrow());
        assertThrows(IllegalStateException.class, () -> RitualHandlerRegistry.register(effect, handler));
        assertTrue(RitualHandlerRegistry.find("weather").isEmpty());
        assertTrue(RitualHandlerRegistry.find("Bad:Name").isEmpty());
    }

    @Test
    void parametersAreOptionalAndMustBeObjects()
    {
        JsonObject json = JsonParser.parseString(JSON).getAsJsonObject();
        json.remove(PARAMETERS);
        assertEquals(0, RitualDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().parameters().size());
        json.addProperty(PARAMETERS, false);
        assertTrue(RitualDefinition.CODEC.parse(JsonOps.INSTANCE, json).error().isPresent());
    }

    @Test
    void networkPreservesJsonTypesAndDoesNotExposeMutableConfiguration()
    {
        RitualDefinition definition = RitualDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(JSON)).getOrThrow();
        definition.parameters().addProperty(PHASE, 2);
        assertEquals(1, definition.parameters().size());
        Tag encoded = RitualDefinition.NETWORK_CODEC.encodeStart(NbtOps.INSTANCE, definition).getOrThrow();
        assertEquals(definition, RitualDefinition.NETWORK_CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
        assertEquals("ritual.example.blessings.harvest.description", IRitualDefinition.descriptionKey(ID));
    }

    @SuppressWarnings("null")
    @Test
    void pendingExecutionSurvivesMarketplaceSave()
    {
        BlockPos center = new BlockPos(-12, 67, 84);
        WellLocations wells = new WellLocations();
        RitualState state = new RitualState();
        state.beginPending(ID, 500, List.of());
        state.incrementPendingAttempts();
        state.offeringPlayerId = UUID.randomUUID();
        state.handlerData.putInt(PHASE, 4);
        state.originalDefinition = RitualDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(JSON)).getOrThrow();
        state.attemptLimit = 8;
        state.intervalTicks = 300;
        state.nextAttempt = 1100;
        wells.getKnownWells().add(center);
        wells.getActiveRituals().put(center, state);

        WellLocations restored = new WellLocations();
        restored.deserializeNBT(RegistryAccess.EMPTY, wells.serializeNBT(RegistryAccess.EMPTY));
        assertTrue(restored.getKnownWells().contains(center));
        RitualState saved = restored.getActiveRituals().get(center);
        assertEquals(state.originalDefinition, saved.originalDefinition);
        assertEquals(state.offeringPlayerId, saved.offeringPlayerId);
        assertEquals(4, saved.handlerData.getInt(PHASE));
        assertEquals(2, saved.getPendingAttempts());
        assertEquals(8, saved.attemptLimit);
        assertEquals(300, saved.intervalTicks);
        assertEquals(1100, saved.nextAttempt);
    }
}
