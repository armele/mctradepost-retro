package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DiagnosticEndpointTicketManagerTest
{
    @Test
    void expiresAtConfiguredTickButNotBefore()
    {
        long expiration = 25000L;

        assertFalse(DiagnosticEndpointTicketManager.isExpired(expiration - 1L, expiration));
        assertTrue(DiagnosticEndpointTicketManager.isExpired(expiration, expiration));
        assertTrue(DiagnosticEndpointTicketManager.isExpired(expiration + 1L, expiration));
    }
}
