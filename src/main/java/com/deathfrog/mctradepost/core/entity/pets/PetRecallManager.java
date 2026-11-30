package com.deathfrog.mctradepost.core.entity.pets;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.entity.pets.ITradePostPet;
import com.deathfrog.mctradepost.api.entity.pets.PetHelper;
import com.deathfrog.mctradepost.api.util.PetAnimalManagerUtil;
import com.deathfrog.mctradepost.api.util.PetRegistryUtil;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingPetshop;
import com.minecolonies.api.colony.IAnimalData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.util.MessageUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nonnull;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Coordinates bounded asynchronous retrieval of unloaded pet-shop animals. */
@EventBusSubscriber(modid = MCTradePostMod.MODID)
public final class PetRecallManager
{
    private static final int MAX_RETRIEVAL_TICKS = 40;
    private static final int TICKET_RADIUS = 2;
    private static final String RETRIEVING_MESSAGE_KEY = "com.minecolonies.coremod.gui.petstore.retrieving";
    private static final String RETRIEVAL_FAILED_MESSAGE_KEY = "com.minecolonies.coremod.gui.petstore.retrievalfailed";
    private static final String SUMMON_FAILED_MESSAGE_KEY = "com.minecolonies.coremod.gui.petstore.summonfailed";
    private static final String SUMMONED_MESSAGE_KEY = "com.minecolonies.coremod.gui.petstore.summoned";
    private static final Map<UUID, RecallJob> JOBS = new HashMap<>();

    @SuppressWarnings("null")
    private static final @Nonnull TicketType<ChunkPos> PET_RECALL_TICKET = TicketType.create(
        "mctradepost_pet_recall", Comparator.comparingLong(ChunkPos::toLong), MAX_RETRIEVAL_TICKS + 20);

    private PetRecallManager()
    {
    }

    /**
     * Starts retrieving an unloaded pet from the location retained by MineColonies.
     *
     * @param player player requesting the recall
     * @param colony colony whose animal manager owns the pet
     * @param petshop destination pet shop
     * @param petUuid UUID of the pet to retrieve
     * @param targetLevel level containing the destination pet shop
     */
    public static void start(@Nonnull ServerPlayer player, @Nonnull IColony colony, @Nonnull BuildingPetshop petshop,
        @Nonnull UUID petUuid, @Nonnull ServerLevel targetLevel)
    {
        IAnimalData animalData = findAnimalData(colony, petUuid);
        PetRegistryUtil.PetHandle handle = PetRegistryUtil.findHandle(petshop, petUuid).orElse(null);
        MinecraftServer server = targetLevel.getServer();

        @SuppressWarnings("null")
        ServerLevel sourceLevel = handle == null || server == null ? null : server.getLevel(handle.dimension());

        if (animalData == null || handle == null || sourceLevel == null)
        {
            fail(player, petUuid);
            return;
        }

        BlockPos lastPosition = animalData.getLastPosition().immutable();

        if (lastPosition == null) return;

        ChunkPos sourceChunk = new ChunkPos(lastPosition);
        RecallJob previousJob = JOBS.put(petUuid,
            new RecallJob(player.getUUID(), petUuid, petshop, targetLevel, sourceLevel, sourceChunk));
        if (previousJob != null)
        {
            previousJob.releaseTicket();
        }

        sourceLevel.getChunkSource().addRegionTicket(PET_RECALL_TICKET, sourceChunk, TICKET_RADIUS, sourceChunk);
        MessageUtils.format(Component.translatable(RETRIEVING_MESSAGE_KEY)).sendTo(player);
    }

    /**
     * Advances active pet retrievals after each server tick.
     *
     * @param event completed server tick
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event)
    {
        Iterator<RecallJob> iterator = JOBS.values().iterator();
        while (iterator.hasNext())
        {
            RecallJob job = iterator.next();
            if (job.tick(event.getServer()))
            {
                job.releaseTicket();
                iterator.remove();
            }
        }
    }

    private static IAnimalData findAnimalData(IColony colony, UUID petUuid)
    {
        for (IAnimalData animalData : colony.getAnimalManager().getAnimals())
        {
            if (animalData != null && petUuid.equals(animalData.getUUID()))
            {
                return animalData;
            }
        }
        return null;
    }

    private static void fail(ServerPlayer player, UUID petUuid)
    {
        MCTradePostMod.LOGGER.warn("Unable to start retrieval of pet {} because its managed location or dimension is unavailable.", petUuid);
        MessageUtils.format(Component.translatable(RETRIEVAL_FAILED_MESSAGE_KEY)).sendTo(player);
    }

    private static Entity teleportPetHome(Entity entity, ServerLevel targetLevel, BlockPos targetPosition)
    {
        double x = targetPosition.getX() + 0.5D;
        double y = targetPosition.getY();
        double z = targetPosition.getZ() + 0.5D;
        if (entity.level() == targetLevel)
        {
            entity.teleportTo(x, y, z);
            return entity;
        }

        @SuppressWarnings("null")
        Entity changedEntity = entity.changeDimension(new DimensionTransition(targetLevel, new Vec3(x, y, z), Vec3.ZERO,
            entity.getYRot(), entity.getXRot(), DimensionTransition.DO_NOTHING));
        return changedEntity == null ? entity : changedEntity;
    }

    private static final class RecallJob
    {
        private final UUID playerUuid;
        private final UUID petUuid;
        private final BuildingPetshop petshop;
        private final ServerLevel targetLevel;
        private final ServerLevel sourceLevel;
        private final @Nonnull ChunkPos sourceChunk;
        private int elapsedTicks;

        private RecallJob(UUID playerUuid, UUID petUuid, BuildingPetshop petshop, ServerLevel targetLevel,
            ServerLevel sourceLevel, @Nonnull ChunkPos sourceChunk)
        {
            this.playerUuid = playerUuid;
            this.petUuid = petUuid;
            this.petshop = petshop;
            this.targetLevel = targetLevel;
            this.sourceLevel = sourceLevel;
            this.sourceChunk = sourceChunk;
        }

        @SuppressWarnings("null")
        private boolean tick(MinecraftServer server)
        {
            ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
            ITradePostPet pet = PetRegistryUtil.resolve(server, petUuid);
            if (pet instanceof Entity entity)
            {
                if (!petshop.equals(pet.getTrainerBuilding()))
                {
                    send(player, RETRIEVAL_FAILED_MESSAGE_KEY);
                    return true;
                }

                Optional<BlockPos> targetPosition = PetHelper.findNearbyValidSpawn(targetLevel, entity, petshop.getPosition(), 3);
                if (targetPosition.isEmpty())
                {
                    send(player, SUMMON_FAILED_MESSAGE_KEY);
                    return true;
                }

                Entity recalledEntity = teleportPetHome(entity, targetLevel, targetPosition.get());
                if (recalledEntity instanceof ITradePostPet recalledPet)
                {
                    PetRegistryUtil.register(recalledPet);
                    PetAnimalManagerUtil.ensureManaged(recalledPet);
                    petshop.rememberPetData(recalledPet);
                    petshop.markPetsDirty();
                    send(player, SUMMONED_MESSAGE_KEY);
                    return true;
                }
            }

            elapsedTicks++;
            if (elapsedTicks >= MAX_RETRIEVAL_TICKS)
            {
                MCTradePostMod.LOGGER.warn("Timed out retrieving pet {} from chunk {} in {}.", petUuid, sourceChunk,
                    sourceLevel.dimension().location());
                send(player, RETRIEVAL_FAILED_MESSAGE_KEY);
                return true;
            }
            return false;
        }

        private void releaseTicket()
        {
            sourceLevel.getChunkSource().removeRegionTicket(PET_RECALL_TICKET, sourceChunk, TICKET_RADIUS, sourceChunk);
        }

        private void send(ServerPlayer player, @Nonnull String key)
        {
            if (player != null)
            {
                MessageUtils.format(Component.translatable(key)).sendTo(player);
            }
        }
    }
}
