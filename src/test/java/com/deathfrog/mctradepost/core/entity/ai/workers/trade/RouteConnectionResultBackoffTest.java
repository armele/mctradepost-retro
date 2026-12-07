package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RouteConnectionResultBackoffTest
{
    private static final long BASE_DELAY = 6_000L;

    @Test
    void failedDiscoveryUsesCappedFibonacciBackoff()
    {
        RouteConnectionResult previous = null;
        long[] expectedDelays = {BASE_DELAY, BASE_DELAY, BASE_DELAY * 2, BASE_DELAY * 3, BASE_DELAY * 5, BASE_DELAY * 5};

        for (int i = 0; i < expectedDelays.length; i++)
        {
            RouteConnectionResult result = disconnected();
            result.recordDiscoveryOutcome(previous);
            assertEquals(i + 1, result.getConsecutiveDiscoveryFailures());
            assertEquals(expectedDelays[i], result.retryDelay(BASE_DELAY));
            previous = result;
        }
    }

    @Test
    void successfulDiscoveryResetsFailureStreak()
    {
        RouteConnectionResult previous = disconnected();
        previous.setConsecutiveDiscoveryFailures(5);
        RouteConnectionResult connected = new RouteConnectionResult(true, null, null, 0L);

        connected.recordDiscoveryOutcome(previous);

        assertEquals(0, connected.getConsecutiveDiscoveryFailures());
        assertEquals(BASE_DELAY, connected.retryDelay(BASE_DELAY));
    }

    @Test
    void retryDelaySaturatesOnOverflow()
    {
        RouteConnectionResult result = disconnected();
        result.setConsecutiveDiscoveryFailures(5);

        assertEquals(Long.MAX_VALUE, result.retryDelay(Long.MAX_VALUE));
    }

    private static RouteConnectionResult disconnected()
    {
        return new RouteConnectionResult(false, null, null, 0L);
    }
}
