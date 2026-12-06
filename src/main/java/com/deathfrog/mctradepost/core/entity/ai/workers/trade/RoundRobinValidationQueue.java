package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import javax.annotation.Nullable;

/**
 * Maintains a duplicate-free round-robin queue whose order is intentionally transient.
 *
 * @param <T> candidate identity type
 */
public final class RoundRobinValidationQueue<T>
{
    private final ArrayDeque<T> candidates = new ArrayDeque<>();
    private final Set<T> membership = new HashSet<>();

    /**
     * Reconciles the queue with the complete set of currently eligible candidates, preserving the relative order of survivors.
     *
     * @param eligibleCandidates complete collection of eligible candidates
     */
    public void reconcile(Collection<T> eligibleCandidates)
    {
        Set<T> eligible = new HashSet<>(eligibleCandidates);
        candidates.removeIf(candidate -> !eligible.contains(candidate));
        membership.retainAll(eligible);

        for (T candidate : eligibleCandidates)
        {
            if (candidate != null && membership.add(candidate))
            {
                candidates.addLast(candidate);
            }
        }
    }

    /**
     * Returns the next candidate accepted by the supplied predicate after inspecting at most one complete rotation.
     * Every inspected candidate is moved to the tail, including the selected candidate.
     *
     * @param eligibleNow predicate deciding whether a candidate is ready now
     * @return next ready candidate, or {@code null} when none is ready
     */
    public @Nullable T poll(Predicate<T> eligibleNow)
    {
        int candidatesToInspect = candidates.size();
        for (int i = 0; i < candidatesToInspect; i++)
        {
            T candidate = candidates.removeFirst();
            candidates.addLast(candidate);
            if (eligibleNow.test(candidate))
            {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Places a candidate at the front without creating a duplicate entry.
     *
     * @param candidate candidate that should be considered next
     */
    public void prioritize(T candidate)
    {
        if (candidate == null)
        {
            return;
        }
        if (membership.add(candidate))
        {
            candidates.addFirst(candidate);
            return;
        }
        candidates.remove(candidate);
        candidates.addFirst(candidate);
    }

    /**
     * Removes a candidate from the queue.
     *
     * @param candidate candidate to remove
     */
    public void remove(T candidate)
    {
        if (membership.remove(candidate))
        {
            candidates.remove(candidate);
        }
    }

    /** Clears all transient queue state. */
    public void clear()
    {
        candidates.clear();
        membership.clear();
    }
}
