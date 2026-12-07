package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class RoundRobinValidationQueueTest
{
    private static final String NATIVE_ONE = "native-one";
    private static final String EXTERNAL = "external";
    private static final String NATIVE_TWO = "native-two";
    private static final String FRESH = "fresh";
    private static final String STALE = "stale";
    private static final String FIRST = "first";
    private static final String REFRESHED = "refreshed";
    private static final String LAST = "last";
    private static final String SURVIVOR = "survivor";
    private static final String NEW = "new";

    @Test
    void rotatesNativeAndExternalCandidatesFairly()
    {
        RoundRobinValidationQueue<String> queue = new RoundRobinValidationQueue<>();
        queue.reconcile(List.of(NATIVE_ONE, EXTERNAL, NATIVE_TWO));

        assertEquals(NATIVE_ONE, queue.poll(candidate -> true));
        assertEquals(EXTERNAL, queue.poll(candidate -> true));
        assertEquals(NATIVE_TWO, queue.poll(candidate -> true));
        assertEquals(NATIVE_ONE, queue.poll(candidate -> true));
    }

    @Test
    void skipsCandidatesThatAreNotDueWithoutBlockingLaterCandidates()
    {
        RoundRobinValidationQueue<String> queue = new RoundRobinValidationQueue<>();
        queue.reconcile(List.of(FRESH, STALE));

        assertEquals(STALE, queue.poll(STALE::equals));
        assertEquals(STALE, queue.poll(STALE::equals));
        assertNull(queue.poll(candidate -> false));
    }

    @Test
    void prioritizationMovesExistingCandidateToFrontWithoutDuplication()
    {
        RoundRobinValidationQueue<String> queue = new RoundRobinValidationQueue<>();
        queue.reconcile(List.of(FIRST, REFRESHED, LAST));
        queue.prioritize(REFRESHED);
        queue.prioritize(REFRESHED);

        assertEquals(REFRESHED, queue.poll(candidate -> true));
        assertEquals(FIRST, queue.poll(candidate -> true));
        assertEquals(LAST, queue.poll(candidate -> true));
        assertEquals(REFRESHED, queue.poll(candidate -> true));
    }

    @Test
    void reconciliationRemovesIneligibleCandidatesAndAppendsNewOnes()
    {
        RoundRobinValidationQueue<String> queue = new RoundRobinValidationQueue<>();
        queue.reconcile(List.of("removed", SURVIVOR));
        queue.reconcile(List.of(SURVIVOR, NEW));

        assertEquals(SURVIVOR, queue.poll(candidate -> true));
        assertEquals(NEW, queue.poll(candidate -> true));
    }
}
