package com.deathfrog.mctradepost.core.commands;

import java.util.stream.Collectors;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.AirRouteConnection;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.ITradeCapable;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.MultimodalRouteConnection;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult.RouteFailureDiagnostic;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TradeRoute;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.deathfrog.mctradepost.network.TradePathDebugPacket;
import com.minecolonies.core.commands.commandTypes.IMCCommand;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;

/** Runs production route selection and displays its result to the requesting player. */
public class CommandTradePath extends AbstractCommands
{
    private static final String START = "start";
    private static final String END = "end";
    private static final String LOAD_CHUNKS = "loadchunks";

    public CommandTradePath(String name) { super(name); }

    /**
     * Builds the trade-path diagnostic command, including its optional temporary chunk-loading mode.
     *
     * @return command tree for route discovery, overlay clearing, and optional chunk loading
     */
    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build()
    {
        return IMCCommand.newLiteral(getName())
            .then(IMCCommand.newLiteral("clear").executes(this::clear))
            .then(IMCCommand.newArgument(START, BlockPosArgument.blockPos())
                .then(IMCCommand.newArgument(END, BlockPosArgument.blockPos())
                    .executes(this::checkPreConditionAndExecute)
                    .then(IMCCommand.newLiteral(LOAD_CHUNKS)
                        .executes(this::checkPreConditionAndExecuteWithChunkLoading))));
    }

    /**
     * Runs route discovery without loading chunks, preserving the original command behavior.
     *
     * @param context command context containing both route coordinates
     * @return {@code 1} when a route connects, or {@code 0} otherwise
     */
    @Override
    public int onExecute(CommandContext<CommandSourceStack> context)
    {
        return execute(context, false);
    }

    /** Runs route discovery with the selected temporary chunk-loading policy. */
    @SuppressWarnings("null")
    private int execute(CommandContext<CommandSourceStack> context, boolean loadChunks)
    {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) return 0;
        BlockPos start = BlockPosArgument.getBlockPos(context, START);
        BlockPos end = BlockPosArgument.getBlockPos(context, END);

        ITradeCapable sourceBuilding = nearestTradeBuilding(player, start);
        ITradeCapable destinationBuilding = nearestTradeBuilding(player, end);
        if (sourceBuilding != null && destinationBuilding != null &&
            !sourceBuilding.getPosition().equals(destinationBuilding.getPosition()))
        {
            context.getSource().sendSuccess(() -> Component.literal("Air endpoint resolution: " +
                describeBuilding(sourceBuilding) + " -> " + describeBuilding(destinationBuilding) + "."), false);

            RouteConnectionResult airResult = AirRouteConnection.findRoute(sourceBuilding,
                new StationData(destinationBuilding), loadChunks, true, false);
            TradeRoute airRoute = airResult == null ? null : airResult.getRoute();
            if (airResult != null && airResult.isConnected() && airRoute != null)
            {
                boolean productionValid = AirRouteConnection.canLaunch(sourceBuilding, destinationBuilding, airRoute);
                PacketDistributor.sendToPlayer(player, TradePathDebugPacket.show(airRoute));
                String modes = routeModes(airRoute);
                String mooringBays = mooringBays(airRoute);
                String validity = productionValid ? "production-valid" : "physically connected but research unavailable";
                context.getSource().sendSuccess(() -> Component.literal("Air connection identified (" + validity + "): distance=" +
                    airRoute.totalDistance() + ", Mooring Bays=" + mooringBays + ", segments=" + airRoute.segments().size() + ", modes=" + modes +
                    ". Overlay expires in 30 seconds."), false);
                return 1;
            }
            if (airResult != null)
            {
                context.getSource().sendSuccess(() -> Component.literal("Air route diagnostic: " +
                    describeFailure(player, airResult, end, loadChunks)), false);
            }
            context.getSource().sendSuccess(() -> Component.literal(
                "No physical air connection found for the resolved trade buildings; trying the literal-coordinate multimodal route."), false);
        }
        else
        {
            String reason = sourceBuilding != null && destinationBuilding != null
                ? "Both coordinates resolved to the same trade building"
                : "Could not resolve both coordinates to a Trade Station or Outpost";
            context.getSource().sendSuccess(() -> Component.literal(
                reason + "; trying the literal-coordinate multimodal route."), false);
        }

        RouteConnectionResult result = MultimodalRouteConnection.findRoute(player.serverLevel(), start, end, loadChunks);
        context.getSource().sendSuccess(() -> Component.literal("Debug route searches bypass colony research restrictions."), false);
        TradeRoute route = result.getRoute();
        if (!result.isConnected() || route == null)
        {
            PacketDistributor.sendToPlayer(player, TradePathDebugPacket.clearOverlay());
            context.getSource().sendFailure(Component.literal("No trade route found between " + start.toShortString() + " and " +
                end.toShortString() + ". " + describeFailure(player, result, end, loadChunks)));
            return 0;
        }

        PacketDistributor.sendToPlayer(player, TradePathDebugPacket.show(route));
        String modes = routeModes(route);
        context.getSource().sendSuccess(() -> Component.literal("Trade route: connected, distance=" + route.totalDistance()
            + ", segments=" + route.segments().size() + ", modes=" + modes + ". Overlay expires in 30 seconds."), false);
        return 1;
    }

    /** Runs the optional chunk-loading form after applying the command's normal permission check. */
    private int checkPreConditionAndExecuteWithChunkLoading(CommandContext<CommandSourceStack> context)
    {
        if (!checkPreCondition(context))
        {
            return 0;
        }
        return execute(context, true);
    }

    /**
     * Formats the most useful failed-search frontier currently retained by route discovery.
     *
     * @param player player whose current dimension supplied the literal-coordinate search
     * @param result failed route result
     * @param destination destination used to calculate approximate remaining distance
     * @param loadChunks whether temporary chunk loading was enabled
     * @return concise diagnostic text suitable for command chat output
     */
    private static String describeFailure(ServerPlayer player,
        RouteConnectionResult result,
        @Nonnull BlockPos destination,
        boolean loadChunks)
    {
        RouteFailureDiagnostic diagnostic = result.failureDiagnostic;
        if (diagnostic == null)
        {
            return "No failed-search frontier was recorded. Temporary chunk loading=" + loadChunks + ".";
        }

        BlockPos frontier = diagnostic.position().pos();
        ChunkPos frontierChunk = new ChunkPos(frontier);
        int remainingDistance = frontier.distManhattan(destination);
        boolean chunkLoaded = diagnostic.position().dimension().equals(player.serverLevel().dimension()) &&
            player.serverLevel().isLoaded(frontier);
        String reason = diagnostic.reason().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return "Best reachable frontier=" + diagnostic.position().shortDescription() +
            ", attempted mode=" + diagnostic.attemptedMode().name() +
            ", reason=" + reason +
            ", approximate remaining distance=" + remainingDistance +
            ", chunk=" + frontierChunk.x + ", " + frontierChunk.z +
            ", chunk currently loaded=" + chunkLoaded +
            ", temporary chunk loading=" + loadChunks + ".";
    }

    /**
     * Resolves a coordinate to the nearest Trade Station or Outpost in the colony containing that coordinate.
     *
     * @param player player issuing the command
     * @param pos coordinate used for colony and distance selection
     * @return nearest trade-capable building, or {@code null} when no suitable building is available
     */
    private static ITradeCapable nearestTradeBuilding(ServerPlayer player, @Nonnull BlockPos pos)
    {
        IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(player.serverLevel(), pos);
        if (colony == null) return null;

        ITradeCapable nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (IBuilding building : colony.getServerBuildingManager().getBuildings().values())
        {
            if (!(building instanceof ITradeCapable candidate)) continue;
            double distance = candidate.getRouteStartPosition().distSqr(pos);
            if (distance < nearestDistance)
            {
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    /**
     * Creates a concise diagnostic description of a resolved trade building.
     *
     * @param building resolved building
     * @return building type, colony id, building position, and route-start position
     */
    private static String describeBuilding(ITradeCapable building)
    {
        return building.getClass().getSimpleName() + " colony=" + building.getColony().getID() +
            " building=" + building.getPosition().toShortString() + " routeStart=" + building.getRouteStartPosition().toShortString();
    }

    /**
     * Formats route segment types in travel order.
     *
     * @param route route to describe
     * @return arrow-separated segment type names
     */
    private static String routeModes(TradeRoute route)
    {
        return route.segments().stream().map(segment -> segment.type().name()).collect(Collectors.joining(" -> "));
    }

    /**
     * Formats the Mooring Bay handoff positions selected by an air route.
     *
     * @param route air route to describe
     * @return arrow-separated Mooring Bay coordinates
     */
    private static String mooringBays(TradeRoute route)
    {
        return route.segments().stream()
            .filter(segment -> segment.type() == TradeRoute.SegmentType.MOORING && !segment.path().isEmpty())
            .map(segment -> segment.path().getFirst().toShortString())
            .collect(Collectors.joining(" -> "));
    }

    @SuppressWarnings("null")
    private int clear(CommandContext<CommandSourceStack> context)
    {
        if (!checkPreCondition(context)) return 0;
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) return 0;
        PacketDistributor.sendToPlayer(player, TradePathDebugPacket.clearOverlay());
        context.getSource().sendSuccess(() -> Component.literal("Trade-path overlay cleared."), false);
        return 1;
    }
}
