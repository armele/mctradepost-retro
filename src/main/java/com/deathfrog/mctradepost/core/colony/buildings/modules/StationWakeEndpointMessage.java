package com.deathfrog.mctradepost.core.colony.buildings.modules;

import javax.annotation.Nonnull;

import org.jetbrains.annotations.NotNull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointDescriptor;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.api.trade.TradeEndpointWakeProvider;
import com.deathfrog.mctradepost.api.trade.TradeEndpointWakeProviders;
import com.deathfrog.mctradepost.api.trade.TradeEndpointWakeResult;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DimPos;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.ldtteam.common.network.PlayMessageType;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.network.messages.server.AbstractBuildingServerMessage;

import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Requests on-demand activation of a known external station connection. */
public final class StationWakeEndpointMessage extends AbstractBuildingServerMessage<IBuilding>
{
    private static final String FEEDBACK_PREFIX = "mctradepost.endpoint.wake.";
    private static final String UNKNOWN_POST = "unknown_post";
    private static final String ALREADY_OPEN = "already_open";
    private static final String REFUSED = "refused";
    public static final PlayMessageType<?> TYPE = PlayMessageType.forServer(
        MCTradePostMod.MODID, "station_wake_endpoint", StationWakeEndpointMessage::new);

    private final @Nonnull GlobalPos destination;

    /**
     * Creates an activation request.
     *
     * @param building local station view
     * @param destination endpoint identity
     */
    public StationWakeEndpointMessage(IBuildingView building, @Nonnull GlobalPos destination)
    {
        super(TYPE, building);
        this.destination = destination;
    }

    @SuppressWarnings("null")
    private StationWakeEndpointMessage(RegistryFriendlyByteBuf buf, PlayMessageType<?> type)
    {
        super(buf, type);
        destination = buf.readGlobalPos();
    }

    /**
     * Encodes the destination identity.
     *
     * @param buf destination buffer
     */
    @Override
    protected void toBytes(@NotNull RegistryFriendlyByteBuf buf)
    {
        super.toBytes(buf);
        buf.writeGlobalPos(destination);
    }

    /**
     * Applies an authorized wake request only while the canonical route is connected and the provider allows activation.
     *
     * @param context payload context
     * @param player requesting player
     * @param colony local colony
     * @param building target building
     */
    @SuppressWarnings("null")
    @Override
    protected void onExecute(IPayloadContext context, ServerPlayer player, IColony colony, IBuilding building)
    {
        if (!(building instanceof BuildingStation station) || !player.level().dimension().equals(colony.getDimension()))
        {
            sendFeedback(player, "station_unavailable");
            return;
        }
        StationData remote = station.getStationAt(new DimPos(destination.dimension(), destination.pos()));
        if (remote == null || !remote.isAdapterEndpoint())
        {
            sendFeedback(player, UNKNOWN_POST);
            return;
        }
        if (!station.shouldAttemptConnection(remote))
        {
            sendFeedback(player, "connection_disabled");
            return;
        }
        TradeEndpointDescriptor descriptor = TradeEndpointRegistry.getDescriptor(remote.getGlobalPosition());
        if (descriptor == null)
        {
            sendFeedback(player, UNKNOWN_POST);
            return;
        }
        RouteConnectionResult route = station.getRouteConnectionResult(remote);
        if (route == null || !route.isConnected())
        {
            sendFeedback(player, "route_unavailable", descriptor.displayName());
            return;
        }
        ITradeEndpoint endpoint = remote.getEndpoint();
        if (endpoint != null && endpoint.isOpenForTrade())
        {
            sendFeedback(player, ALREADY_OPEN, descriptor.displayName());
            return;
        }
        TradeEndpointWakeProvider provider = TradeEndpointWakeProviders.find(descriptor);
        if (provider == null)
        {
            sendFeedback(player, "unsupported", descriptor.displayName());
            return;
        }
        StationData local = new StationData(station);
        if (!provider.mayWake(player.server, descriptor, local))
        {
            sendFeedback(player, REFUSED, descriptor.displayName());
            return;
        }
        TradeEndpointWakeResult result = provider.requestWake(descriptor, local, player);
        station.markTradesDirty();
        String feedback = switch (result)
        {
            case REQUESTED -> {
                ITradeEndpoint updatedEndpoint = remote.getEndpoint();
                yield updatedEndpoint != null && updatedEndpoint.isOpenForTrade() ? "ready" : "requested";
            }
            case ALREADY_PENDING -> "pending";
            case ALREADY_OPEN -> ALREADY_OPEN;
            case COOLDOWN -> "cooldown";
            case CAPACITY_EXHAUSTED -> "capacity";
            case REFUSED -> REFUSED;
        };
        sendFeedback(player, feedback, descriptor.displayName());
    }

    @SuppressWarnings("null")
    private static void sendFeedback(ServerPlayer player, String key, Object... arguments)
    {
        player.displayClientMessage(Component.translatable(FEEDBACK_PREFIX + key, arguments), true);
    }
}
