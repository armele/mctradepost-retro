package com.deathfrog.mctradepost.core.blocks;

import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import com.deathfrog.mctradepost.api.entity.pets.IHerdingPet;
import com.deathfrog.mctradepost.api.entity.pets.ITradePostPet;
import com.deathfrog.mctradepost.api.entity.pets.PetData;
import com.deathfrog.mctradepost.api.entity.pets.PetRoles;
import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.tileentities.MCTradePostTileEntities;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.core.blocks.blockentity.PetWorkingBlockEntity;
import com.mojang.logging.LogUtils;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.entity.player.Player;

/**
 * Pet Shop working location with a shared inventory and Animal Trainer servicing.
 * Add-ons must call {@code event.modify(MCTradePostTileEntities.PET_WORK_LOCATION.get(), myBlock.get())}
 * during NeoForge's {@link net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent} on the mod bus.
 * This makes the block valid for the inherited block entity before inventory capability registration.
 * See {@code api/entity/pets/PetHowTo.md} for an example.
 */
public abstract class AbstractBlockPetWorkingLocation extends Block implements EntityBlock
{
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final String TOOLTIP_BASE = "item.mctradepost.petworkinglocation.";
    public static final String TOOLTIP_EXPANDED_BASE = "item.mctradepost.petworkinglocation.expanded.";

    public AbstractBlockPetWorkingLocation(@Nonnull Properties properties)
    {
        super(properties);
        BlockState state = this.stateDefinition.any().setValue(NullnessBridge.assumeNonnull(FACING), Direction.NORTH);
        this.registerDefaultState(NullnessBridge.assumeNonnull(state));
    }


    /**
     * Creates a new block entity for the given block position and state.
     * This method will create a new instance of a PetWorkingBlockEntity and set its registry name to the name of the
     * building entry associated with this block hut.
     *
     * @param pos   the block position
     * @param state the block state
     * @return the new block entity, or null if the building entry is not found
     */
    @Override
    @Nullable
    public BlockEntity newBlockEntity(@Nonnull BlockPos pos, @Nonnull BlockState state) 
    {
        return new PetWorkingBlockEntity(pos, state);
    }

    /**
     * Identifies the role used by diagnostics and role-specific built-in behaviors.
     *
     * @return {@link PetRoles#EXTERNAL} by default for add-on blocks
     */
    public PetRoles getPetRole()
    {
        return PetRoles.EXTERNAL;
    }

    /**
     * Adds the complete set of working goals on each server-side goal rebuild.
     * Create fresh goals with explicit priorities and preserve the existing basic goals.
     * Keep per-pet state off the shared block instance. Goals should check the assigned
     * block before starting and while running, since a block can be replaced in place.
     *
     * @param <P> managed animal type satisfying the {@link PetData} contract
     * @param pet animal assigned to this location
     * @param goalSelector ordinary goal selector for this pet
     * @param workLocation assigned position in the pet's level
     */
    public abstract <P extends Animal & ITradePostPet & IHerdingPet> void assignWorkingGoals(@Nonnull P pet, @Nonnull GoalSelector goalSelector, @Nonnull BlockPos workLocation);

    @NotNull
    public static AbstractBlockPetWorkingLocation[] getPetWorkBlocks()
    {
        return new AbstractBlockPetWorkingLocation[] 
        {
            MCTradePostMod.TROUGH.get(),
            MCTradePostMod.SCAVENGE.get(),
            MCTradePostMod.DREDGER.get(),
            MCTradePostMod.FEEDER.get(),
            MCTradePostMod.HAULER.get()
        };
    }
        
    @Override
    protected void createBlockStateDefinition(@Nonnull StateDefinition.Builder<Block, BlockState> builder)
    {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(@Nonnull BlockPlaceContext context)
    {
        // Rotate the block to face *opposite* the player's horizontal facing direction
        Direction facing = context.getHorizontalDirection().getOpposite();
        return this.defaultBlockState().setValue(NullnessBridge.assumeNonnull(FACING), NullnessBridge.assumeNonnull(facing));
    }

    @Override
    public boolean propagatesSkylightDown(@Nonnull BlockState state, @Nonnull BlockGetter level, @Nonnull BlockPos pos) {
        return true;
    }

    @Override
    public boolean isCollisionShapeFullBlock(@Nonnull BlockState state, @Nonnull BlockGetter level, @Nonnull BlockPos pos) {
        return false;
    }

    @Override
    public boolean useShapeForLightOcclusion(@Nonnull BlockState state) {
        return true;
    }

    /**
     * Drops both the normal work inventory and the separately protected focus
     * item when a pet working block is replaced.
     *
     * @param state state being removed
     * @param level level containing the block
     * @param pos position of the block
     * @param newState replacement state
     * @param movedByPiston whether the replacement was caused by piston movement
     */
    @Override
    protected void onRemove(@Nonnull BlockState state, @Nonnull Level level, @Nonnull BlockPos pos,
        @Nonnull BlockState newState, boolean movedByPiston)
    {
        Block newStateBlock = newState.getBlock();

        if (newStateBlock != null && !state.is(newStateBlock) && level.getBlockEntity(pos) instanceof PetWorkingBlockEntity working)
        {
            SimpleContainer focusContainer = working.getFocusContainer();

            Containers.dropContents(level, pos, working);
            if (focusContainer != null)
            {
                Containers.dropContents(level, pos, focusContainer);
            }

            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * Called when the block is placed, and sets the custom name of the PetWorkingBlockEntity to the display name of the item used to place it.
     * This is used to pass the name of the pet to the block entity, so that it can be displayed in the block's inventory.
     * @param level the level the block is being placed in
     * @param pos the position the block is being placed at
     * @param state the block state of the block being placed
     * @param placer the entity that is placing the block, or null if the block is being placed by a dispenser
     * @param stack the item stack used to place the block
     */
    @Override
    public void setPlacedBy(@Nonnull Level level, @Nonnull BlockPos pos, @Nonnull BlockState state,
                            @Nullable LivingEntity placer, @Nonnull ItemStack stack)
    {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;

        // LOGGER.info("In setPlacedBy checking for custom name at {}", pos.toShortString());

        // Only set a custom name if the placing stack actually has one (e.g. renamed in an anvil)
        Component custom = stack.get(NullnessBridge.assumeNonnull(DataComponents.CUSTOM_NAME));
        if (custom == null) return;

        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof PetWorkingBlockEntity petBE) 
        {
            // LOGGER.info("In setPlacedBy using custom name {} at {}", custom.getString(), pos.toShortString());
            petBE.setCustomName(custom);
            petBE.setChanged();
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    /**
     * Handles the block being right-clicked with an item. This is used to open the block's inventory GUI.
     * @param stack the item stack used to interact with the block
     * @param state the block state of the block being interacted with
     * @param level the level the block is being interacted with in
     * @param pos the position of the block being interacted with
     * @param player the player interacting with the block
     * @param hand the hand used to interact with the block
     * @param hit the result of the block ray trace
     * @return the result of the interaction
     */
    @Override
    public ItemInteractionResult useItemOn(
        @Nonnull ItemStack stack,
        @Nonnull BlockState state,
        @Nonnull Level level,
        @Nonnull BlockPos pos,
        @Nonnull Player player,
        @Nonnull InteractionHand hand,
        @Nonnull BlockHitResult hit)
    {
        return handleInteraction(level, pos, player);
    }

    /**
     * Handles the block being right-clicked without an item. This is used to open the block's inventory GUI.
     * @param state the block state of the block being interacted with
     * @param level the level the block is being interacted with in
     * @param pos the position of the block being interacted with
     * @param player the player interacting with the block
     * @param hit the result of the block ray trace
     * @return the result of the interaction
     */
    @Override
    public InteractionResult useWithoutItem(
        @Nonnull BlockState state,
        @Nonnull Level level,
        @Nonnull BlockPos pos,
        @Nonnull Player player,
        @Nonnull BlockHitResult hit)
    {
        ItemInteractionResult result = handleInteraction(level, pos, player);
        
        // Convert manually to InteractionResult
        return switch (result) {
            case CONSUME -> InteractionResult.CONSUME;
            case SUCCESS -> InteractionResult.SUCCESS;
            case FAIL -> InteractionResult.FAIL;
            default -> InteractionResult.PASS;
        };
    }

    
    /**
     * Handles the block being right-clicked by a player. This is used to open the block's inventory GUI.
     * If the block is on the client-side, it returns {@link ItemInteractionResult#SUCCESS} to prevent
     * client-side interaction result propagation to the server.
     * If the block is on the server-side and the block is an instance of {@link MenuProvider}, it opens
     * the menu provided by the block and returns {@link ItemInteractionResult#CONSUME} to consume the
     * interaction result.
     * Otherwise, it returns {@link ItemInteractionResult#PASS_TO_DEFAULT_BLOCK_INTERACTION} to allow
     * the default block interaction (e.g. placing a block) to occur.
     * @param level the level the block is being interacted with in
     * @param pos the position of the block being interacted with
     * @param player the player interacting with the block
     * @return the result of the interaction
     */
    private ItemInteractionResult handleInteraction(Level level, @Nonnull BlockPos pos, Player player)
    {
        if (level.isClientSide)
        {
            return ItemInteractionResult.SUCCESS;
        }

        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof MenuProvider provider)
        {
            if (blockEntity instanceof PetWorkingBlockEntity working && working.supportsFocusedForaging())
            {
                player.openMenu(provider, buffer -> buffer.writeBlockPos(pos));
            }
            else
            {
                player.openMenu(provider);
            }
            return ItemInteractionResult.CONSUME;
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /**
     * Appends information to the item's tooltip.
     * <p>
     * This shows a short line of text, and if Shift is held, provides additional information.
     * </p>
     * @param stack the item stack to generate the tooltip for
     * @param context the tooltip context
     * @param tooltip the list of components to append to
     * @param flag the tooltip flag
     */
    @Override
    public void appendHoverText(@Nonnull ItemStack stack,
                                @Nonnull Item.TooltipContext context,
                                @Nonnull List<Component> tooltip,
                                @Nonnull TooltipFlag flag) 
    {
        String suffix = this.getClass().getSimpleName().toLowerCase();

        // Always show a short line
        tooltip.add(Component.translatable(TOOLTIP_BASE + suffix)
                .withStyle(ChatFormatting.GRAY));

        // Optional: show more when Shift is held
        if (Screen.hasShiftDown()) {
            tooltip.add(Component.translatable(TOOLTIP_EXPANDED_BASE + suffix)
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltip.add(Component.literal("<shift> for more info")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@Nonnull Level level, @Nonnull BlockState state, @Nonnull BlockEntityType<T> type)
    {
        return level.isClientSide ? null :
            (type == MCTradePostTileEntities.PET_WORK_LOCATION.get() ?
                (lvl, pos, st, be) -> PetWorkingBlockEntity.serverTick(lvl, pos, st, (PetWorkingBlockEntity) be) :
                null);
    }
}
