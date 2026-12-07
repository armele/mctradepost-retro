package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;

/** Result of discovering or validating a complete multimodal trade route. */
public class RouteConnectionResult
{
    private static final int MAX_RETRY_MULTIPLIER = 5;

    /** Broad reason why route discovery stopped before reaching its destination. */
    public enum FailureKind
    {
        PATH_ENDED,
        ROUTE_BROKEN,
        SEARCH_LIMIT_REACHED,
        MISSING_DESTINATION,
        NO_VALID_LINKAGE
    }

    /**
     * Compact, dimension-aware description of the most useful failed-search frontier.
     *
     * @param position furthest useful position proven reachable from the source
     * @param attemptedMode transport mode being searched beyond that position
     * @param reason broad reason the search stopped
     */
    public record RouteFailureDiagnostic(DimPos position, TradeRoute.SegmentType attemptedMode, FailureKind reason) { }

    public boolean connected;
    public @Nullable BlockPos closestPoint;
    public @Nullable TradeRoute route;
    public long lastChecked;
    public @Nullable RouteFailureDiagnostic failureDiagnostic;
    /** In-memory detail from the most recent cached physical validation. */
    public @Nullable String validationRejection;
    /** External destination anchor associated with the reusable physical route, when known. */
    public @Nullable BlockPos externalAdmissionAnchor;
    private int consecutiveDiscoveryFailures;

    /**
     * Creates a route result.
     *
     * @param connected whether the destination was reached
     * @param closestPoint most useful reached position, or {@code null}
     * @param route canonical segmented route, or {@code null} when disconnected
     * @param now game time at which discovery completed
     */
    public RouteConnectionResult(boolean connected, @Nullable BlockPos closestPoint, @Nullable TradeRoute route, long now)
    {
        this(connected, closestPoint, route, now, null);
    }

    /**
     * Creates a route result with an optional failure diagnostic.
     *
     * @param connected whether the destination was reached
     * @param closestPoint most useful reached position, or {@code null}
     * @param route canonical segmented route, or {@code null} when disconnected
     * @param now game time at which discovery completed
     * @param failureDiagnostic failed-search frontier, or {@code null}
     */
    public RouteConnectionResult(boolean connected,
        @Nullable BlockPos closestPoint,
        @Nullable TradeRoute route,
        long now,
        @Nullable RouteFailureDiagnostic failureDiagnostic)
    {
        this.connected = connected;
        this.closestPoint = closestPoint;
        this.route = route;
        this.lastChecked = now;
        this.failureDiagnostic = failureDiagnostic;
    }

    /**
     * Records the outcome of a completed route-discovery attempt, carrying forward the prior failure streak.
     * Cached-route invalidation is deliberately not counted as a discovery failure.
     *
     * @param previousResult result that existed before discovery, or {@code null} for a new or manually refreshed route
     */
    public void recordDiscoveryOutcome(@Nullable RouteConnectionResult previousResult)
    {
        if (connected)
        {
            consecutiveDiscoveryFailures = 0;
            return;
        }
        int previousFailures = previousResult == null ? 0 : previousResult.consecutiveDiscoveryFailures;
        consecutiveDiscoveryFailures = previousFailures == Integer.MAX_VALUE ? Integer.MAX_VALUE : previousFailures + 1;
    }

    /**
     * Restores the persisted consecutive discovery-failure count.
     *
     * @param failures persisted non-negative failure count
     */
    public void setConsecutiveDiscoveryFailures(int failures)
    {
        consecutiveDiscoveryFailures = Math.max(0, failures);
    }

    /** @return number of consecutive route-discovery failures */
    public int getConsecutiveDiscoveryFailures()
    {
        return consecutiveDiscoveryFailures;
    }

    /**
     * Calculates the retry delay using Fibonacci multipliers {@code 1, 1, 2, 3, 5}, capped at five times the base delay.
     *
     * @param baseDelay normal validation delay in ticks
     * @return retry delay in ticks, saturated at {@link Long#MAX_VALUE}
     */
    public long retryDelay(long baseDelay)
    {
        int multiplier = fibonacciRetryMultiplier(consecutiveDiscoveryFailures);
        if (baseDelay <= 0)
        {
            return 0;
        }
        if (baseDelay > Long.MAX_VALUE / multiplier)
        {
            return Long.MAX_VALUE;
        }
        return baseDelay * multiplier;
    }

    private static int fibonacciRetryMultiplier(int failureCount)
    {
        if (failureCount <= 2)
        {
            return 1;
        }
        if (failureCount == 3)
        {
            return 2;
        }
        if (failureCount == 4)
        {
            return 3;
        }
        return MAX_RETRY_MULTIPLIER;
    }

    /** @param connected whether the cached route remains connected */
    public void setConnected(boolean connected)
    {
        this.connected = connected;
    }

    /** @return whether the destination was reached */
    public boolean isConnected()
    {
        return connected;
    }

    /** @return canonical segmented route, or {@code null} when disconnected */
    public @Nullable TradeRoute getRoute()
    {
        return route;
    }

    /** @return whether this result contains reusable route data */
    public boolean hasUsableRouteData()
    {
        return route != null && !route.segments().isEmpty();
    }

    /** @return total physical route distance */
    public int getRouteDistance()
    {
        return route == null ? 0 : route.totalDistance();
    }

    /**
     * Calculates the age of the last check.
     *
     * @param now current game time
     * @return elapsed game ticks
     */
    public long ageOfCheck(long now)
    {
        return now - lastChecked;
    }
}
