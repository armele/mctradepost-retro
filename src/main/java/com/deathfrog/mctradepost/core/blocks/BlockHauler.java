package com.deathfrog.mctradepost.core.blocks;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.entity.pets.IHerdingPet;
import com.deathfrog.mctradepost.api.entity.pets.ITradePostPet;
import com.deathfrog.mctradepost.api.entity.pets.PetData;
import com.deathfrog.mctradepost.api.entity.pets.PetRoles;
import com.deathfrog.mctradepost.api.entity.pets.goals.HaulInventoryToWarehouseGoal;
import com.deathfrog.mctradepost.api.util.TraceUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BlockHauler extends AbstractBlockPetWorkingLocation
{

    public BlockHauler(@Nonnull Properties properties)
    {
        super(properties);
    }

    @Override
    public VoxelShape getShape(@Nonnull BlockState state, @Nonnull BlockGetter level, @Nonnull BlockPos pos, @Nonnull CollisionContext context)
    {
        VoxelShape SHAPE = Block.box(0.2, 0, 2, 15.8, 16, 14);
        return SHAPE;
    }

    /** {@inheritDoc} */
    @Override
    public PetRoles getPetRole()
    {
        return PetRoles.HAULING;
    }

    /** {@inheritDoc} */
    @Override
    public <P extends Animal & ITradePostPet & IHerdingPet> void assignWorkingGoals(@Nonnull P pet, @Nonnull GoalSelector goalSelector, @Nonnull BlockPos workLocation)
    {
        TraceUtils.dynamicTrace(TraceUtils.TRACE_PETOTHERGOALS, () -> LOGGER.info("Assigning hauling goals for pet {}:", pet.getUUID()));
        goalSelector.addGoal(PetData.JOB_GOAL_PRIORITY, new HaulInventoryToWarehouseGoal<>(pet));
    }
}
