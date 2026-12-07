package com.deathfrog.mctradepost.core.commands;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DiagnosticEndpointTicketManager;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;

/** Releases a diagnostic external endpoint chunk ticket immediately. */
public final class CommandTradeRegistryUnload extends TradeRegistryIdentityCommand
{
    /**
     * Creates the diagnostic endpoint unload command.
     *
     * @param name command node name
     */
    public CommandTradeRegistryUnload(String name)
    {
        super(name);
    }

    /**
     * Releases the selected diagnostic endpoint ticket.
     *
     * @param context command context
     * @return one when a ticket was released, zero when no ticket was active
     */
    @SuppressWarnings("null")
    @Override
    public int onExecute(CommandContext<CommandSourceStack> context)
    {
        GlobalPos identity = identity(context);
        if (!DiagnosticEndpointTicketManager.unload(context.getSource().getServer(), identity))
        {
            context.getSource().sendFailure(Component.literal("No diagnostic ticket is active for "
                + identity.dimension().location() + " " + identity.pos().toShortString()));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("Released diagnostic endpoint ticket for "
            + identity.dimension().location() + " " + identity.pos().toShortString()), false);
        return 1;
    }
}
