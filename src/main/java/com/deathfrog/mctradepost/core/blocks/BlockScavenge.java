package com.deathfrog.mctradepost.core.blocks;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.entity.pets.IHerdingPet;
import com.deathfrog.mctradepost.api.entity.pets.ITradePostPet;
import com.deathfrog.mctradepost.api.entity.pets.PetData;
import com.deathfrog.mctradepost.api.entity.pets.PetRoles;
import com.deathfrog.mctradepost.api.entity.pets.goals.scavenge.MushroomScavengeProfile;
import com.deathfrog.mctradepost.api.entity.pets.goals.scavenge.ScavengeResourceGoal;
import com.deathfrog.mctradepost.api.util.TraceUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BlockScavenge extends AbstractBlockPetWorkingLocation
{

    public BlockScavenge(@Nonnull Properties properties)
    {
        super(properties);
    }

    @Override
    public VoxelShape getShape(@Nonnull BlockState state, @Nonnull BlockGetter level, @Nonnull BlockPos pos, @Nonnull CollisionContext context) {
        VoxelShape SHAPE = Block.box(0, 2, 2, 14, 14, 16);
        return SHAPE;
    }

    /** {@inheritDoc} */
    @Override
    public PetRoles getPetRole()
    {
        return PetRoles.SCAVENGE_LAND;
    }

    /** {@inheritDoc} */
    @Override
    public <P extends Animal & ITradePostPet & IHerdingPet> void assignWorkingGoals(@Nonnull P pet, @Nonnull GoalSelector goalSelector, @Nonnull BlockPos workLocation)
    {
        TraceUtils.dynamicTrace(TraceUtils.TRACE_PETSCAVENGEGOALS, () -> LOGGER.info("Assigning scavenge_land goals for pet {}:", pet.getUUID()));
        goalSelector.addGoal(PetData.JOB_GOAL_PRIORITY, new ScavengeResourceGoal<>(
            pet,
            new MushroomScavengeProfile<>(),
            16,
            0.11f,          // Chance per try; there are 10 tries per cooldown cycle.
            pet.getPetData().getTrainerBuilding(),
            1000
        ));
    }
}
