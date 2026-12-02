package com.deathfrog.mctradepost.core.colony.buildings.modules;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.minecolonies.api.crafting.ItemStorage;

/** Verifies transaction identity changes for recurring export dispatch attempts. */
class ExportDataTransactionTest
{
    /** A released pre-launch attempt receives a fresh identity and clears all transient transaction state. */
    @Test
    void abortUnlaunchedTransactionRotatesIdentityAndClearsState()
    {
        ExportData exportData = new ExportData(null, StationData.EMPTY, (ItemStorage) null, 5, false);
        UUID originalTransactionId = exportData.getTransactionId();
        exportData.setPaymentReserved(true);
        exportData.setShipmentAccepted(true);
        exportData.setPaymentSettled(true);
        exportData.setLegacyPaymentDebited(true);

        exportData.abortUnlaunchedTransaction();

        assertNotEquals(originalTransactionId, exportData.getTransactionId());
        assertFalse(exportData.isPaymentReserved());
        assertFalse(exportData.isShipmentAccepted());
        assertFalse(exportData.isPaymentSettled());
        assertFalse(exportData.isLegacyPaymentDebited());
    }

    /** A non-temporary seller-payment failure is reported only once by each runtime shipment instance. */
    @Test
    void sellerPaymentFailureWarningIsClaimedOnce()
    {
        ExportData exportData = new ExportData(null, StationData.EMPTY, (ItemStorage) null, 5, false);

        assertTrue(exportData.markSellerPaymentFailureWarned());
        assertFalse(exportData.markSellerPaymentFailureWarned());
    }
}
