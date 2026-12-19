package com.deathfrog.mctradepost.api.entity.pets;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;

/** Display-only data stored inside the petshop's existing pet record. */
public final class PetPortrait
{
    private static final String TAG = "portrait";
    private static final String NAME = "name";
    private static final String POSITION = "position";
    private static final String HEALTH = "health";
    private static final String MAX_HEALTH = "maxHealth";
    private static final String TIME = "gameTime";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String APPEARANCE = "appearance";

    // Shared legacy keys for reading flat snapshots written before the appearance hooks.
    static final String VARIANT = "variant";
    static final String HIDDEN = "hiddenGene";

    private final CompoundTag data;

    /**
     * Reads a snapshot, allowing older records with no display fields.
     *
     * @param petTag petshop record
     */
    public PetPortrait(final CompoundTag petTag)
    {
        data = petTag.getCompound(TAG);
    }

    /**
     * Replaces the cached snapshot without serializing entity behavior or inventory.
     *
     * @param petTag destination petshop record
     * @param animal resolved server animal
     */
    public static void capture(final CompoundTag petTag, final Animal animal)
    {
        final CompoundTag tag = new CompoundTag();
        if (animal.hasCustomName())
        {
            tag.putString(NAME, animal.getName().getString() + "");
        }

        tag.putLong(POSITION, animal.blockPosition().asLong());
        tag.putLong(TIME, animal.level().getGameTime());
        tag.putFloat(HEALTH, animal.getHealth());
        tag.putFloat(MAX_HEALTH, animal.getMaxHealth());
        if (animal instanceof ITradePostPet pet)
        {
            writeAppearance(tag, pet);
        }
        petTag.put(TAG, tag);
    }

    static void writeAppearance(final CompoundTag tag, final ITradePostPet pet)
    {
        final CompoundTag appearance = new CompoundTag();
        try
        {
            pet.writePortraitData(appearance);
            if (!appearance.isEmpty())
            {
                tag.put(APPEARANCE, appearance);
            }
        }
        catch (final RuntimeException exception)
        {
            LOGGER.warn("Cannot capture portrait appearance for {}", pet.getClass().getName(), exception);
        }
    }

    @SuppressWarnings("null")
    CompoundTag appearance()
    {
        if (data.contains(APPEARANCE, Tag.TAG_COMPOUND))
        {
            return data.getCompound(APPEARANCE).copy();
        }
        final CompoundTag legacy = new CompoundTag();
        if (data.contains(VARIANT))
        {
            legacy.put(VARIANT, data.get(VARIANT).copy());
            if (data.contains(HIDDEN))
            {
                legacy.put(HIDDEN, data.get(HIDDEN).copy());
            }
        }
        return legacy;
    }

    /**
     * Supplies the Animal Manager's remembered location for a detached view record.
     *
     * @param petTag outgoing copy of the petshop record
     * @param position manager location, with zero treated as unknown
     */
    public static void rememberPosition(final CompoundTag petTag, final BlockPos position)
    {
        if (!BlockPos.ZERO.equals(position))
        {
            final CompoundTag tag = petTag.getCompound(TAG);
            tag.putLong(POSITION, position.asLong());
            petTag.put(TAG, tag);
        }
    }

    /**
     * Creates an unspawned preview. Never apply these appearance changes to a tracked pet.
     *
     * @param level client world supplying registries
     * @param type registered pet definition
     * @return preview or null if creation is unavailable
     */
    public Animal preview(final Level level, final PetDefinition type)
    {
        if (!level.isClientSide())
        {
            return null;
        }
        final Animal animal = type.entityType().create(level);
        if (animal instanceof ITradePostPet pet)
        {
            final CompoundTag appearance = appearance();
            if (!appearance.isEmpty())
            {
                try
                {
                    pet.readPortraitData(appearance);
                }
                catch (final RuntimeException exception)
                {
                    LOGGER.warn("Cannot restore portrait appearance for {}", pet.getClass().getName(), exception);
                    // The hook may already have changed the preview before failing.
                    return type.entityType().create(level);
                }
            }
        }
        return animal;
    }

    /**
     * Distinguishes an observed server entity from a persisted record when the client lacks the pet.
     *
     * @param entityId server runtime ID, or -1 for a cached record
     * @return translation key for the snapshot status
     */
    public String statusKey(final int entityId)
    {
        if (entityId != -1 && gameTime() >= 0)
        {
            return "mctradepost.pet.server_loaded";
        }
        return position() != null || gameTime() >= 0 ? "mctradepost.pet.last_known" : "com.minecolonies.coremod.gui.petstore.outofrange";
    }

    /** @return custom name or an empty string for an unnamed animal */
    public String name()
    {
        return data.getString(NAME);
    }

    /** @return recorded position or null if no location is known */
    public BlockPos position()
    {
        return data.contains(POSITION) ? BlockPos.of(data.getLong(POSITION)) : null;
    }

    /** @return snapshot game tick, or -1 for records without a snapshot */
    public long gameTime()
    {
        return data.contains(TIME) ? data.getLong(TIME) : -1;
    }

    /** @return health at capture or zero if unknown */
    public float health()
    {
        return data.getFloat(HEALTH);
    }

    /** @return maximum health at capture or zero if unknown */
    public float maxHealth()
    {
        return data.getFloat(MAX_HEALTH);
    }
}
