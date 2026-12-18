package com.deathfrog.mctradepost.core.livestock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.entity.pets.ITradePostPet;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Loads livestock from all datapack namespaces and validates entity factories once a level exists. */
public final class LivestockManager extends SimpleJsonResourceReloadListener
{
    private static final List<String> ORDER = List.of("cow", "pig", "chicken", "sheep", "horse", "bee", "rabbit", "armadillo", "frog");
    private static final String ENABLED = "enabled";
    private static final String EXOTIC = "exotic_level";
    private static final String ENTITY = "entity";
    private static final String ITEM = "item";
    private static Map<ResourceLocation, TrainingOffer> pending = Map.of();
    private static List<TrainingOffer> snapshot = List.of();

    /** Reads JSON resources under the livestock directory. */
    public LivestockManager()
    {
        super(MCTradePostMod.GSON, "livestock");
    }

    /**
     * Replaces the pending definitions, skipping disabled or malformed entries individually.
     *
     * @param files highest priority resources by definition ID
     * @param resources server resource manager
     * @param profiler reload profiler
     */
    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> files, @Nonnull ResourceManager resources, @Nonnull ProfilerFiller profiler)
    {
        Map<ResourceLocation, TrainingOffer> loaded = new HashMap<>();
        files.forEach((id, element) -> {
            try
            {
                JsonObject data = element.getAsJsonObject();
                if (data.has(ENABLED) && !GsonHelper.isBooleanValue(data, ENABLED))
                {
                    throw new IllegalArgumentException("Expected a boolean enabled flag");
                }
                if (GsonHelper.getAsBoolean(data, ENABLED, true))
                {
                    loaded.put(id, parse(data));
                }
            }
            catch (RuntimeException exception)
            {
                MCTradePostMod.LOGGER.warn("Skipping livestock {}: {}", id, exception.getMessage());
            }
        });
        pending = loaded;
        snapshot = null;
    }

    @SuppressWarnings("null")
    private static TrainingOffer parse(@Nonnull JsonObject data)
    {
        JsonObject trigger = GsonHelper.getAsJsonObject(data, "summoning");
        ResourceLocation entityId = ResourceLocation.parse(GsonHelper.getAsString(data, ENTITY));
        ResourceLocation itemId = ResourceLocation.parse(GsonHelper.getAsString(trigger, ITEM));
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(entityId)
            .orElseThrow(() -> new IllegalArgumentException("Unknown entity " + entityId));
        Item item = BuiltInRegistries.ITEM.getOptional(itemId).filter(value -> value != Items.AIR)
            .orElseThrow(() -> new IllegalArgumentException("Invalid item " + itemId));
        return new TrainingOffer(type, item, integer(trigger, "count", 1), integer(data, "coin_cost", 1),
            data.has(EXOTIC) ? integer(data, EXOTIC, 0) : 0, false);
    }

    static int integer(@Nonnull JsonObject object, @Nonnull String key, int minimum)
    {
        if (GsonHelper.isNumberValue(object, key))
        {
            int value = object.get(key).getAsBigDecimal().intValueExact();
            if (value >= minimum)
            {
                return value;
            }
        }
        throw new IllegalArgumentException(key + " must be an integer >= " + minimum);
    }

    @SuppressWarnings("null")
    static final Comparator<ResourceLocation> PROCUREMENT_ORDER =
        Comparator.comparingInt(LivestockManager::priority).thenComparing(ResourceLocation::toString);

    private static int priority(ResourceLocation id)
    {
        int index = ORDER.indexOf(id.getPath());
        return MCTradePostMod.MODID.equals(id.getNamespace()) && index >= 0 ? index : ORDER.size();
    }

    /**
     * Resolves the current reload on the server thread. Pets reserve their triggers first.
     *
     * @param level world used to check the actual entity class without spawning it
     * @return immutable offers in deterministic order
     */
    public static List<TrainingOffer> offers(@Nonnull Level level)
    {
        if (snapshot != null)
        {
            return snapshot;
        }

        Map<Item, String> triggers = new HashMap<>();
        for (TrainingOffer pet : TrainingOffer.pets())
        {
            triggers.put(pet.item(), pet.entityType().toString());
        }

        List<ResourceLocation> ids = new ArrayList<>(pending.keySet());
        ids.sort(PROCUREMENT_ORDER);
        List<TrainingOffer> valid = new ArrayList<>();
        for (ResourceLocation id : ids)
        {
            TrainingOffer offer = pending.get(id);
            try
            {
                if (!(offer.entityType().create(level) instanceof Animal animal) || animal instanceof ITradePostPet)
                {
                    MCTradePostMod.LOGGER.warn("Skipping livestock {}: expected a non-working Animal", id);
                    continue;
                }
                String previous = triggers.putIfAbsent(offer.item(), id.toString());
                if (previous != null)
                {
                    MCTradePostMod.LOGGER.warn("Skipping livestock {}: {} already triggers {}", id, offer.item(), previous);
                    continue;
                }
                valid.add(offer);
            }
            catch (RuntimeException exception)
            {
                MCTradePostMod.LOGGER.warn("Cannot create livestock {}", id, exception);
            }
        }
        snapshot = List.copyOf(valid);
        return snapshot;
    }

    /**
     * Sends the full snapshot to the joining player or all players after a reload.
     *
     * @param event server synchronization event
     */
    public static void sync(OnDatapackSyncEvent event)
    {
        ServerLevel localLevel = event.getPlayerList().getServer().overworld();

        if (localLevel == null) return;

        LivestockPacket packet = new LivestockPacket(offers(localLevel));
        ServerPlayer joining = event.getPlayer();
        if (joining != null)
        {
            PacketDistributor.sendToPlayer(joining, packet);
            return;
        }
        
        for (ServerPlayer player : event.getPlayerList().getPlayers())
        {
            if (player == null) continue;

            PacketDistributor.sendToPlayer(player, packet);
        }
    }
}
