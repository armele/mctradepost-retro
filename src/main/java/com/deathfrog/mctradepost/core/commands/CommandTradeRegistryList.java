package com.deathfrog.mctradepost.core.commands;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointDescriptor;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.core.colony.buildings.modules.EndpointSettlementManager;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Lists durable external trade endpoints and their current non-loading live state. */
public final class CommandTradeRegistryList extends AbstractCommands
{
    /**
     * Creates the external trade registry list command.
     *
     * @param name command node name
     */
    public CommandTradeRegistryList(String name)
    {
        super(name);
    }

    /**
     * Prints every durable endpoint without loading endpoint chunks.
     *
     * @param context command context
     * @return one when the registry was inspected successfully
     */
    @Override
    public int onExecute(CommandContext<CommandSourceStack> context)
    {
        CommandSourceStack source = context.getSource();
        MinecraftServer server = source.getServer();
        List<TradeEndpointDescriptor> descriptors = descriptors();
        source.sendSuccess(() -> Component.literal("External trade registry: " + descriptors.size()
            + " durable endpoint(s)."), false);
        source.sendSuccess(() -> Component.literal(EndpointSettlementManager.describeActiveWork()), false);
        if (descriptors.isEmpty())
        {
            source.sendSuccess(() -> Component.literal("No durable external endpoints are registered."), false);
            return 1;
        }

        int index = 1;
        for (TradeEndpointDescriptor descriptor : descriptors)
        {
            TradeRegistryEndpointSnapshot snapshot = snapshot(server, descriptor);
            for (String line : TradeRegistryListFormatter.format(index, snapshot))
            {
                if (line == null) continue;

                source.sendSuccess(() -> Component.literal(line), false);
            }
            index++;
        }
        return 1;
    }

    private static List<TradeEndpointDescriptor> descriptors()
    {
        List<TradeEndpointDescriptor> descriptors = new ArrayList<>();
        for (GlobalPos identity : TradeEndpointRegistry.getDiscoverableEndpoints())
        {
            TradeEndpointDescriptor descriptor = TradeEndpointRegistry.getDescriptor(identity);
            if (descriptor != null)
            {
                descriptors.add(descriptor);
            }
        }
        descriptors.sort(Comparator
            .comparing((TradeEndpointDescriptor descriptor) -> descriptor.identity().dimension().location().toString())
            .thenComparingLong(descriptor -> descriptor.identity().pos().asLong()));
        return descriptors;
    }

    @SuppressWarnings("null")
    private static TradeRegistryEndpointSnapshot snapshot(MinecraftServer server, TradeEndpointDescriptor descriptor)
    {
        GlobalPos identity = descriptor.identity();
        ServerLevel level = server.getLevel(identity.dimension());
        boolean dimensionAvailable = level != null;
        boolean chunkLoaded = level != null && level.isLoaded(identity.pos());
        BlockEntity blockEntity = chunkLoaded ? level.getBlockEntity(identity.pos()) : null;
        ITradeEndpoint endpoint = TradeEndpointRegistry.resolve(identity);
        return new TradeRegistryEndpointSnapshot(descriptor, endpoint != null, dimensionAvailable, chunkLoaded,
            blockEntity == null ? null : blockEntity.getClass().getName(), blockEntity instanceof ITradeEndpoint,
            endpoint == null ? null : endpoint.getClass().getName(), endpoint != null && endpoint.isOpenForTrade());
    }
}
