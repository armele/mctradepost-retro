package com.deathfrog.mctradepost.api.entity.pets;

import java.util.UUID;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.entity.pets.navigation.IPetNavResult;
import com.minecolonies.api.colony.buildings.IBuilding;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

public interface ITradePostPet
{
    public UUID getUUID();
    ResourceKey<Level> getDimension();

    public void setTrainerBuilding(IBuilding building);

    public IBuilding getTrainerBuilding();

    public void setWorkLocation(BlockPos location);

    public BlockPos getWorkLocation();

    public String getAnimalType();

    public <P extends Animal & ITradePostPet & IHerdingPet> PetData<P> getPetData();

    public ItemStackHandler getInventory();

    public void resetGoals();

    public IPetNavResult moveToEntity(@Nonnull Entity targetEntity, double speed);

    public float getLuck();

    /**
     * Writes optional visual attributes for an assignment portrait on the server.
     * Keep the data small and omit identity, inventory and behavior. The default writes nothing.
     *
     * @param appearance empty compound reserved for this pet's appearance
     */
    default void writePortraitData(final CompoundTag appearance)
    {
    }

    /**
     * Restores visual attributes on an unspawned client preview. Ignore missing or unknown
     * values and avoid world or registration changes. The default keeps the factory appearance.
     *
     * @param appearance detached appearance data from the server or an older save
     */
    default void readPortraitData(final CompoundTag appearance)
    {
    }

    default String petInfo()
    {
        return String.format(
            "%s[animalType=%s, role=%s, trainerBuilding=%s, workLocation=%s, petLocation=%s, availableGoals=%s, activeGoal=%s, stallTicks=%d, inventorySize=%d]",
            this.getClass().getSimpleName(),
            getAnimalType() != null ? getAnimalType() : "null",
            getPetData() != null && getWorkLocation() != null && getPetData().getAnimal() != null ?
                getPetData().roleFromWorkLocation(getPetData().getAnimal().level()) :
                "Unassigned",
            getTrainerBuilding() != null ? getTrainerBuilding().getClass().getSimpleName() : "null",
            getWorkLocation() != null && !BlockPos.ZERO.equals(getWorkLocation()) ? getWorkLocation().toShortString() :
                "No work location set",
            getPetData() != null ? getPetData().getAnimal().getOnPos().toShortString() : "No Pet Data available.",
            getPetData() != null && getPetData().getAvailableGoals() != null && !getPetData().getAvailableGoals().isEmpty() ?
                getPetData().getAvailableGoals().stream().map(w -> w.getPriority() + ":" + w.getGoal().getClass().getSimpleName()).toList() :
                "No Available Goals",
            getPetData() != null && getPetData().getActiveGoal() != null ? getPetData().getActiveGoal().getClass().getSimpleName() :
                "No Active Goal",
            getPetData() != null ? getPetData().getStallTicks() : -1,
            getInventory() != null ? getInventory().getSlots() : 0);
    }
}
