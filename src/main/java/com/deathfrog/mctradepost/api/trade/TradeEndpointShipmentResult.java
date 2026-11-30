package com.deathfrog.mctradepost.api.trade;

import java.util.UUID;

import javax.annotation.Nullable;

/**
 * Result returned when an external-source shipment is submitted to Trade Post.
 *
 * @param status submission status
 * @param transactionId stable transaction identifier
 * @param reason optional diagnostic reason
 */
public record TradeEndpointShipmentResult(Status status, UUID transactionId, @Nullable String reason)
{
    /** Submission disposition. */
    public enum Status
    {
        ACCEPTED,
        ALREADY_ACCEPTED,
        TEMPORARILY_UNAVAILABLE,
        PERMANENTLY_REJECTED
    }
}
