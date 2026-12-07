package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Pure reconciliation logic for making durable external endpoints visible to a native station. */
public final class RegisteredEndpointReconciler
{
    private RegisteredEndpointReconciler()
    {
    }

    /**
     * Adds missing same-dimension external identities to a station's known destination map.
     *
     * @param knownStations station destination map to update
     * @param stationDimension dimension containing the native station
     * @param endpointIdentities durable external endpoint identities
     * @return number of newly added endpoint identities
     */
    public static int reconcile(Map<DimPos, StationData> knownStations, ResourceKey<Level> stationDimension,
        Iterable<GlobalPos> endpointIdentities)
    {
        int added = 0;
        for (GlobalPos identity : endpointIdentities)
        {
            if (identity == null || BlockPos.ZERO.equals(identity.pos())
                || !stationDimension.equals(identity.dimension()))
            {
                continue;
            }
            StationData endpoint = StationData.forRegisteredEndpoint(identity);
            if (knownStations.putIfAbsent(endpoint.getDimensionalPosition(), endpoint) == null)
            {
                added++;
            }
        }
        return added;
    }
}
