package com.deathfrog.mctradepost.core.commands;

import java.util.ArrayList;
import java.util.List;

import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.minecolonies.core.commands.commandTypes.IMCCommand;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Shared command parsing for operations targeting a durable endpoint identity. */
abstract class TradeRegistryIdentityCommand extends AbstractCommands
{
    protected static final String ARGUMENT_DIMENSION = "dimension";
    protected static final String ARGUMENT_POSITION = "position";

    TradeRegistryIdentityCommand(String name)
    {
        super(name);
    }

    /** {@inheritDoc} */
    @SuppressWarnings("null")
    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build()
    {
        ArgumentBuilder<CommandSourceStack, ?> position = IMCCommand
            .newArgument(ARGUMENT_POSITION, BlockPosArgument.blockPos())
            .suggests((context, builder) ->
            {
                String selectedDimension = StringArgumentType.getString(context, ARGUMENT_DIMENSION);
                for (GlobalPos identity : TradeEndpointRegistry.getDiscoverableEndpoints())
                {
                    if (identity.dimension().location().toString().equals(selectedDimension))
                    {
                        BlockPos endpointPosition = identity.pos();
                        builder.suggest(endpointPosition.getX() + " " + endpointPosition.getY() + " "
                            + endpointPosition.getZ());
                    }
                }
                return builder.buildFuture();
            })
            .executes(this::checkPreConditionAndExecute);
        return IMCCommand.newLiteral(getName())
            .then(IMCCommand.newArgument(ARGUMENT_DIMENSION, StringArgumentType.string())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(knownDimensions(),
                    NullnessBridge.assumeNonnull(builder)))
                .then(position));
    }

    /**
     * Resolves the command arguments into a durable endpoint identity.
     *
     * @param context command context containing the dimension and position arguments
     * @return dimension-qualified endpoint identity selected by the command source
     */
    @SuppressWarnings("null")
    protected static GlobalPos identity(CommandContext<CommandSourceStack> context)
    {
        ResourceLocation dimensionName = ResourceLocation.parse(
            StringArgumentType.getString(context, ARGUMENT_DIMENSION));
        ResourceKey<Level> dimension = ResourceKey.create(
            NullnessBridge.assumeNonnull(Registries.DIMENSION), dimensionName);
        BlockPos position = BlockPosArgument.getBlockPos(context, ARGUMENT_POSITION);
        return GlobalPos.of(dimension, position);
    }

    @SuppressWarnings("null")
    private static List<String> knownDimensions()
    {
        List<String> dimensions = new ArrayList<>();
        for (GlobalPos identity : TradeEndpointRegistry.getDiscoverableEndpoints())
        {
            String dimension = identity.dimension().location().toString();
            if (!dimensions.contains(dimension))
            {
                dimensions.add(dimension);
            }
        }
        dimensions.sort(String::compareTo);
        return dimensions;
    }
}
