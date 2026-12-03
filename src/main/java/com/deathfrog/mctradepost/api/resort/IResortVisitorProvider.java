package com.deathfrog.mctradepost.api.resort;

import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nonnull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/**
 * Integration implemented by a mod that sends visitors to Trade Post resorts.
 *
 * <p>Callbacks execute on the server thread. Implementations must not retain mutable callback arguments and should make
 * {@link #onSatisfied(ResortVisitContext)} idempotent using the visit UUID.</p>
 */
public interface IResortVisitorProvider
{
    /**
     * Resolves a physical visitor. Logical visitors do not call this method.
     *
     * @param level level in which the resort and visitor must reside
     * @param entityId entity UUID supplied at reservation time
     * @param context immutable visit context
     * @return loaded living entity, or empty when it is currently unavailable
     */
    Optional<LivingEntity> resolveEntity(@Nonnull ServerLevel level, @Nonnull UUID entityId, ResortVisitContext context);

    /**
     * Accepts an item extracted by Guest Services. Ownership transfers only if this method returns normally.
     *
     * @param context supplied-demand context
     */
    void onDemandSupplied(DemandSuppliedContext context);

    /**
     * Applies the provider-specific benefit after every demand has been delivered.
     *
     * @param context immutable visit context
     */
    void onSatisfied(ResortVisitContext context);

    /**
     * Notifies the provider that an unfinished visit was cancelled.
     *
     * @param context immutable visit context
     */
    void onCancelled(ResortVisitContext context);

    /**
     * Notifies the provider once when a physical visitor can no longer maintain an active check-in. The Resort has already returned the
     * visit to {@link ResortVisitState#RESERVED} and released its relaxation spot when this callback runs.
     *
     * <p>This default implementation preserves compatibility for providers that do not need an immediate notification. Such providers
     * may recover by querying the visit through {@link ResortApi#getVisit(com.minecolonies.api.colony.buildings.IBuilding, UUID)}.</p>
     *
     * @param context check-in-loss context, including the released spot
     */
    default void onCheckInLost(final CheckInLostContext context)
    {
    }

    /**
     * Notifies the provider after a physical visitor has been summoned to a safe position near the Resort.
     *
     * <p>This default implementation preserves compatibility for providers that do not need to react to summoning.</p>
     *
     * @param context immutable visit context
     */
    default void onSummoned(final ResortVisitContext context)
    {
    }
}
