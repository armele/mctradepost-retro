package com.deathfrog.mctradepost.core.commands;

import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DiagnosticEndpointTicketManager;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DiagnosticEndpointTicketManager.DiagnosticTicketResult;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Temporarily loads a durable external endpoint identity for diagnosis. */
public final class CommandTradeRegistryLoad extends TradeRegistryIdentityCommand
{
    /**
     * Creates the diagnostic endpoint load command.
     *
     * @param name command node name
     */
    public CommandTradeRegistryLoad(String name)
    {
        super(name);
    }

    /**
     * Loads and tickets a durable endpoint identity for one Minecraft day.
     *
     * @param context command context
     * @return one on success, zero when the identity is unknown or unavailable
     */
    @SuppressWarnings("null")
    @Override
    public int onExecute(CommandContext<CommandSourceStack> context)
    {
        CommandSourceStack source = context.getSource();
        MinecraftServer server = source.getServer();
        GlobalPos identity = identity(context);
        DiagnosticTicketResult result = DiagnosticEndpointTicketManager.load(server, identity);
        if (result == null)
        {
            source.sendFailure(Component.literal("Unknown or unavailable durable endpoint: " + describe(identity)));
            return 0;
        }
        ServerLevel level = server.getLevel(identity.dimension());
        BlockEntity blockEntity = level == null ? null : level.getBlockEntity(identity.pos());
        ITradeEndpoint endpoint = com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry.resolve(identity);
        source.sendSuccess(() -> Component.literal("Diagnostic endpoint ticket loaded: " + describe(identity)), false);
        source.sendSuccess(() -> Component.literal("    previouslyLoaded=" + result.previouslyLoaded()
            + " loaded=" + result.loaded() + " expiresAt=" + result.expiresAt()), false);
        source.sendSuccess(() -> Component.literal("    blockEntity="
            + (blockEntity == null ? "none" : blockEntity.getClass().getName())
            + " endpointBlock=" + (blockEntity instanceof ITradeEndpoint)), false);
        source.sendSuccess(() -> Component.literal("    live=" + (endpoint != null)
            + " open=" + (endpoint != null && endpoint.isOpenForTrade())), false);
        return 1;
    }

    private static String describe(GlobalPos identity)
    {
        return identity.dimension().location() + " " + identity.pos().toShortString();
    }
}
