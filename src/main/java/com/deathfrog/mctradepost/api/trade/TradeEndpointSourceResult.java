package com.deathfrog.mctradepost.api.trade;

/** Result of an idempotent external-source transaction operation. */
public enum TradeEndpointSourceResult
{
    SUCCESS(true, false),
    ALREADY_APPLIED(true, false),
    INCOMPATIBLE_TRANSACTION(false, false),
    UNAVAILABLE_STOCK(false, false),
    STALE_OFFER(false, false),
    TEMPORARILY_UNAVAILABLE(false, true),
    UNSUPPORTED(false, false),
    PERMANENTLY_REJECTED(false, false);

    private final boolean successful;
    private final boolean retryable;

    TradeEndpointSourceResult(boolean successful, boolean retryable)
    {
        this.successful = successful;
        this.retryable = retryable;
    }

    /**
     * Reports whether the requested transition is complete.
     *
     * @return true for a new or previously applied success
     */
    public boolean isSuccessful()
    {
        return successful;
    }

    /**
     * Reports whether the same terms may be retried without refreshing the offer.
     *
     * @return true for a temporary failure
     */
    public boolean isRetryable()
    {
        return retryable;
    }
}
