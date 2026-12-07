package com.deathfrog.mctradepost.api.trade;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.ITradeCapable;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TradeEndpointAttachmentManager;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;

import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Server-thread registry of live adapter-provided trade endpoints. */
public final class TradeEndpointRegistry
{
    private static final TradeEndpointRegistryState STATE = new TradeEndpointRegistryState();

    private TradeEndpointRegistry()
    {
    }

    /**
     * Registers a live adapter endpoint.
     *
     * @param endpoint endpoint to register
     * @return registration result, including idempotent and conflicting registrations
     * @throws IllegalArgumentException if the endpoint does not provide an identity
     * @throws IllegalStateException if called off-thread
     */
    public static TradeEndpointRegistrationResult register(ITradeEndpoint endpoint)
    {
        requireServerThread();
        if (endpoint == null || endpoint.getTradeEndpointIdentity() == null)
        {
            throw new IllegalArgumentException("A registered endpoint must provide an identity.");
        }
        if (hasNativeEndpoint(endpoint.getTradeEndpointIdentity()))
        {
            return TradeEndpointRegistrationResult.NATIVE_ENDPOINT_CONFLICT;
        }
        TradeEndpointRegistrationResult result = STATE.register(endpoint);
        if (result == TradeEndpointRegistrationResult.REGISTERED
            || result == TradeEndpointRegistrationResult.ALREADY_REGISTERED)
        {
            TradeEndpointCatalog.get(ServerLifecycleHooks.getCurrentServer()).put(endpoint.getTradeEndpointDescriptor());
        }
        return result;
    }

    /**
     * Unregisters an endpoint only when the same live implementation owns the identity.
     *
     * @param endpoint endpoint being unloaded
     * @return {@code true} when it was registered and removed
     * @throws IllegalStateException if called off the server thread
     */
    public static boolean unregister(ITradeEndpoint endpoint)
    {
        requireServerThread();
        return STATE.unregister(endpoint);
    }

    /**
     * Permanently withdraws an endpoint and removes its safe station attachments.
     * <p>
     * Unlike {@link #unregister(ITradeEndpoint)}, this operation represents block removal rather than temporary unloading. It fails
     * while an accepted shipment still requires settlement, in which case the caller must keep the endpoint live and retry later.
     *
     * @param endpoint endpoint being permanently removed
     * @return {@code true} when every attachment was safely removed and the endpoint was unregistered
     * @throws IllegalStateException if called off the server thread
     */
    public static boolean withdraw(ITradeEndpoint endpoint)
    {
        requireServerThread();
        if (!STATE.owns(endpoint))
        {
            return false;
        }
        StationData identity = StationData.forRegisteredEndpoint(endpoint.getTradeEndpointIdentity());
        if (!TradeEndpointAttachmentManager.withdraw(identity))
        {
            return false;
        }
        boolean unregistered = STATE.unregister(endpoint);
        if (unregistered)
        {
            TradeEndpointCatalog.get(ServerLifecycleHooks.getCurrentServer()).remove(endpoint.getTradeEndpointIdentity());
        }
        return unregistered;
    }

    /**
     * Resolves a live adapter endpoint without loading its chunk.
     *
     * @param identity persisted adapter identity
     * @return live endpoint, or {@code null} while its owner is unloaded
     * @throws IllegalStateException if called off the server thread
     */
    public static ITradeEndpoint resolve(GlobalPos identity)
    {
        requireServerThread();
        return STATE.resolve(identity);
    }

    /**
     * Returns a stable snapshot of durably known endpoint identities for route discovery.
     *
     * @return registered adapter identities; modifying the returned list does not affect the registry
     * @throws IllegalStateException if called off the server thread
     */
    public static List<GlobalPos> getDiscoverableEndpoints()
    {
        requireServerThread();
        List<GlobalPos> identities = new ArrayList<>();
        for (TradeEndpointDescriptor descriptor :
            TradeEndpointCatalog.get(ServerLifecycleHooks.getCurrentServer()).descriptors())
        {
            identities.add(descriptor.identity());
        }
        return List.copyOf(identities);
    }

    /**
     * Returns the durable descriptor for a known endpoint.
     *
     * @param identity endpoint identity
     * @return descriptor, or {@code null} when the endpoint is unknown
     */
    public static TradeEndpointDescriptor getDescriptor(GlobalPos identity)
    {
        requireServerThread();
        return TradeEndpointCatalog.get(ServerLifecycleHooks.getCurrentServer()).get(identity);
    }

    /**
     * Loads an endpoint identity chunk and removes a catalog entry positively confirmed to have no endpoint block entity.
     *
     * @param identity endpoint identity to validate
     * @return {@code true} when an endpoint block entity remains present
     */
    @SuppressWarnings("null")
    public static boolean validateKnownEndpoint(GlobalPos identity)
    {
        requireServerThread();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server.getLevel(identity.dimension());
        if (level == null)
        {
            return true;
        }
        level.getChunkAt(identity.pos());
        BlockEntity blockEntity = level.getBlockEntity(identity.pos());
        if (blockEntity instanceof ITradeEndpoint)
        {
            return true;
        }
        StationData station = StationData.forRegisteredEndpoint(identity);
        if (!TradeEndpointAttachmentManager.withdraw(station))
        {
            return true;
        }
        STATE.remove(identity);
        TradeEndpointCatalog.get(server).remove(identity);
        return false;
    }

    /**
     * Refreshes synchronized offer snapshots on native stations attached to an endpoint.
     *
     * @param endpoint registered endpoint whose offers changed
     * @throws IllegalStateException if called off-thread or by an endpoint that does not own its registration
     */
    public static void markOffersDirty(ITradeEndpoint endpoint)
    {
        requireServerThread();
        if (!STATE.owns(endpoint))
        {
            throw new IllegalStateException("Only the registered endpoint may mark its offers dirty.");
        }
        TradeEndpointAttachmentManager.markOffersDirty(StationData.forRegisteredEndpoint(endpoint.getTradeEndpointIdentity()));
    }

    /**
     * Refreshes attached station views when wake eligibility or availability changes.
     * Works while the endpoint is unloaded and ignores unknown or withdrawn identities.
     *
     * @param identity durable registered endpoint identity
     * @throws IllegalStateException if called off the server thread
     */
    public static void markWakeStateDirty(@Nonnull GlobalPos identity)
    {
        if (getDescriptor(identity) != null)
        {
            TradeEndpointAttachmentManager.markOffersDirty(StationData.forRegisteredEndpoint(identity));
        }
    }

    /**
     * Clears all live registrations during server shutdown.
     *
     * @param server stopping server whose thread is performing cleanup
     * @throws IllegalStateException if called off the server thread
     */
    public static void clear(MinecraftServer server)
    {
        if (server == null || !server.isSameThread())
        {
            throw new IllegalStateException("Trade endpoints may only be cleared on the stopping server thread.");
        }
        STATE.clear();
    }

    private static void requireServerThread()
    {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isSameThread())
        {
            throw new IllegalStateException("Trade endpoints may only be accessed on the active server thread.");
        }
    }

    private static boolean hasNativeEndpoint(GlobalPos identity)
    {
        IColony colony = IColonyManager.getInstance().getColonyByPosFromDim(identity.dimension(), identity.pos());
        return colony != null && colony.getServerBuildingManager().getBuilding(identity.pos()) instanceof ITradeCapable;
    }
}
