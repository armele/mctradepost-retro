package com.deathfrog.mctradepost.api.wishingwell;

import net.minecraft.resources.ResourceLocation;

/**
 * A shared handler for one or more namespaced effects. Keep per-well data in
 * {@link RitualContext#data()}. Execution and cancellation run on the logical server thread.
 * Validation may run during resource loading without a world. See the package example.
 */
@FunctionalInterface
public interface IRitualHandler
{
    /**
     * Applies an effect after Trade Post checks the well, companion and payment.
     * Do not remove offerings or schedule retries. Make pending work safe to resume after
     * restart. Trade Post cannot roll back world changes on failure or an exception.
     *
     * @param context current attempt, valid only during this call
     * @return a non-null outcome controlling payment and further attempts
     */
    RitualResult execute(RitualContext context);

    /**
     * Checks handler-specific configuration without changing the world.
     *
     * @param id ritual definition ID
     * @param definition decoded configuration
     * @throws IllegalArgumentException if this definition should be rejected
     */
    default void validate(ResourceLocation id, IRitualDefinition definition)
    {
    }

    /**
     * Releases temporary resources of a pending ritual. Cleanup failures do not prevent refunds.
     * No callback is possible if the implementing mod was removed.
     *
     * @param context original configuration and saved state at the last attempt
     * @param reason why execution stopped
     */
    default void onCancelled(RitualContext context, RitualCancellationReason reason)
    {
    }

    /** @return total attempts including the first, clamped to 1 through 100 on initial execution */
    default int maxAttempts()
    {
        return 6;
    }

    /** @return minimum game ticks between attempts (0 through 72000), checked on normal well scans */
    default int retryIntervalTicks()
    {
        return 0;
    }
}
