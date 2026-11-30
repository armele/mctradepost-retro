package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointConnectionState;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;

/** Internal coordinator for permanent adapter endpoint withdrawal. */
public final class TradeEndpointAttachmentManager
{
    private TradeEndpointAttachmentManager()
    {
    }

    /**
     * Removes an adapter identity from every native station when all affected shipments can be cancelled safely.
     *
     * @param endpoint endpoint identity being permanently withdrawn
     * @return {@code true} when all attachments were removed, or {@code false} when accepted cargo still requires settlement
     */
    public static boolean withdraw(@Nonnull StationData endpoint)
    {
        for (IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            for (IBuilding colonyBuilding : colony.getServerBuildingManager().getBuildings().values())
            {
                if (colonyBuilding instanceof BuildingStation station && station.hasStationAt(endpoint)
                    && !station.canWithdrawAdapterEndpoint(endpoint))
                {
                    return false;
                }
            }
        }
        for (IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            for (IBuilding colonyBuilding : colony.getServerBuildingManager().getBuildings().values())
            {
                if (colonyBuilding instanceof BuildingStation station && station.hasStationAt(endpoint))
                {
                    ITradeEndpoint liveEndpoint = endpoint.getEndpoint();
                    if (liveEndpoint != null)
                    {
                        liveEndpoint.onConnectionUpdated(new StationData(station), TradeEndpointConnectionState.REMOVED);
                    }
                    station.withdrawAdapterEndpoint(endpoint);
                }
            }
        }
        return true;
    }

    /**
     * Marks only native stations attached to an adapter endpoint dirty.
     *
     * @param endpoint adapter identity whose offers changed
     */
    public static void markOffersDirty(@Nonnull StationData endpoint)
    {
        for (IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            for (IBuilding colonyBuilding : colony.getServerBuildingManager().getBuildings().values())
            {
                if (colonyBuilding instanceof BuildingStation station && station.hasStationAt(endpoint))
                {
                    station.markTradesDirty();
                }
            }
        }
    }

}
