package com.deathfrog.mctradepost.api.wishingwell;

/** Outcome of one server-side attempt. Trade Post owns all payment and retry handling. */
public enum RitualResult
{
    /** Commit the effect and consume the payment, including any escrow. */
    COMPLETED,
    /** Reserve payment once and schedule another attempt, subject to the attempt limit. */
    PENDING,
    /** Stop execution and eject the offering or refund escrow. */
    FAILED
}
