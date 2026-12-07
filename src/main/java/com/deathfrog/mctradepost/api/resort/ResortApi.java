package com.deathfrog.mctradepost.api.resort;

import java.util.UUID;

import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingResort;
import com.minecolonies.api.colony.buildings.IBuilding;

/** Public entry point for creating and controlling external resort visits. */
public final class ResortApi
{
    private ResortApi()
    {
    }

    /**
     * Attempts to reserve capacity in a specific resort.
     *
     * @param building target resort building
     * @param reservation immutable reservation request
     * @return reservation result and visit ID
     */
    public static ResortReservationResult reserve(final IBuilding building, final ResortReservation reservation)
    {
        if (!(building instanceof BuildingResort resort))
        {
            return new ResortReservationResult(ResortReservationResult.Status.INVALID_REQUEST, java.util.Optional.empty());
        }
        return resort.reserveExternalVisitor(reservation);
    }

    /**
     * Queries an active external or logical visit without changing it. Completed and cancelled visits are removed and therefore return
     * {@link ResortVisitQueryResult.Status#VISIT_NOT_FOUND}.
     *
     * @param building Resort expected to own the visit
     * @param visitId visit ID
     * @return three-way query result containing a defensive snapshot when found
     */
    public static ResortVisitQueryResult getVisit(final IBuilding building, final UUID visitId)
    {
        if (!(building instanceof BuildingResort resort))
        {
            return new ResortVisitQueryResult(ResortVisitQueryResult.Status.INVALID_RESORT, java.util.Optional.empty());
        }
        return resort.getExternalVisit(visitId);
    }

    /**
     * Assigns an exclusive relaxation spot without checking the visitor in.
     *
     * @param building target resort
     * @param visitId visit ID
     * @return assigned spot or failure reason
     */
    public static RelaxationSpotResult acquireRelaxationSpot(final IBuilding building, final UUID visitId)
    {
        if (!(building instanceof BuildingResort resort))
        {
            return new RelaxationSpotResult(ResortOperationResult.VISIT_NOT_FOUND, java.util.Optional.empty());
        }
        return resort.acquireRelaxationSpot(visitId);
    }

    /**
     * Releases a spot without ending or checking out the vacation.
     *
     * @param building target resort
     * @param visitId visit ID
     * @return operation result
     */
    public static ResortOperationResult releaseRelaxationSpot(final IBuilding building, final UUID visitId)
    {
        if (!(building instanceof BuildingResort resort))
        {
            return ResortOperationResult.VISIT_NOT_FOUND;
        }
        return resort.releaseRelaxationSpot(visitId);
    }

    /**
     * Explicitly checks a visitor in. Physical visitors must be near their assigned spot; logical visitors use the resort hut position.
     *
     * @param building target resort
     * @param visitId visit ID
     * @return operation result
     */
    public static ResortOperationResult checkIn(final IBuilding building, final UUID visitId)
    {
        if (!(building instanceof BuildingResort resort))
        {
            return ResortOperationResult.VISIT_NOT_FOUND;
        }
        return resort.checkInExternalVisitor(visitId);
    }

    /**
     * Cancels an unfinished visit and notifies its provider.
     *
     * @param building target resort
     * @param visitId visit ID
     * @return operation result
     */
    public static ResortOperationResult cancel(final IBuilding building, final UUID visitId)
    {
        if (!(building instanceof BuildingResort resort))
        {
            return ResortOperationResult.VISIT_NOT_FOUND;
        }
        return resort.cancelExternalVisit(visitId);
    }

    /**
     * Summons a loaded physical visitor to a safe position near the resort. Cross-dimensional summoning is not supported.
     *
     * @param building target resort
     * @param visitId visit ID
     * @return operation result
     */
    public static ResortOperationResult summon(final IBuilding building, final UUID visitId)
    {
        if (!(building instanceof BuildingResort resort))
        {
            return ResortOperationResult.VISIT_NOT_FOUND;
        }
        return resort.summonExternalVisitor(visitId);
    }
}
