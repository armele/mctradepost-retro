package com.deathfrog.mctradepost.api.trade;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Optional server-side activation policy for a registered endpoint type, including unloaded endpoints. */
public interface TradeEndpointWakeProvider
{
    /**
     * Checks whether the station should offer activation. This query must be cheap and must not load chunks.
     *
     * @param server active server
     * @param endpoint durable endpoint descriptor
     * @param station requesting station identity
     * @return whether the endpoint opts in and currently permits an activation request from the station
     */
    boolean mayWake(MinecraftServer server, TradeEndpointDescriptor endpoint, StationData station);

    /**
     * Requests a bounded activation on the server thread. Recheck authorization and resource limits here.
     * Implementations own ticket acquisition, readiness, expiry and cleanup. Duplicate requests must reuse
     * an existing activation without extending it. Use {@link TradeEndpointRegistry#markWakeStateDirty} to refresh
     * attached station views on readiness, expiry, or other eligibility changes. Acceptance does not guarantee
     * readiness, which is reported separately through endpoint availability.
     *
     * @param endpoint durable endpoint descriptor
     * @param station requesting station identity
     * @param player authenticated requesting player
     * @return the non-null immediate request result
     */
    TradeEndpointWakeResult requestWake(TradeEndpointDescriptor endpoint, StationData station, ServerPlayer player);
}
