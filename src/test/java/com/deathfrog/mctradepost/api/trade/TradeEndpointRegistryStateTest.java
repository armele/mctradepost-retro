package com.deathfrog.mctradepost.api.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import javax.annotation.Nonnull;

import org.junit.jupiter.api.Test;

import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.minecolonies.api.crafting.ItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

class TradeEndpointRegistryStateTest
{
    @Test
    void registersResolvesSnapshotsAndUnregistersAdapter()
    {
        TradeEndpointRegistryState state = new TradeEndpointRegistryState();
        TestEndpoint endpoint = new TestEndpoint(identity(-2, new BlockPos(4, 64, 4)));

        state.register(endpoint);

        assertSame(endpoint, state.resolve(endpoint.getTradeEndpointIdentity()));
        assertEquals(1, state.identities().size());
        assertTrue(state.unregister(endpoint));
        assertFalse(state.unregister(endpoint));
    }

    @Test
    void rejectsDuplicateAndNativeIdentities()
    {
        TradeEndpointRegistryState state = new TradeEndpointRegistryState();
        StationData adapterIdentity = identity(-2, new BlockPos(5, 64, 5));
        state.register(new TestEndpoint(adapterIdentity));

        assertThrows(IllegalStateException.class, () -> state.register(new TestEndpoint(adapterIdentity)));
        assertThrows(IllegalArgumentException.class,
            () -> state.register(new TestEndpoint(identity(3, new BlockPos(6, 64, 6)))));
    }

    @Test
    void destinationOnlyEndpointHasSafeSourceDefaults()
    {
        TestEndpoint endpoint = new TestEndpoint(identity(-2, new BlockPos(7, 64, 7)));
        UUID transactionId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();

        assertTrue(endpoint.getExportOffers().isEmpty());
        assertEquals(TradeEndpointSourceResult.UNSUPPORTED,
            endpoint.validateExportOffer(offerId, 1, null, 2));
        assertEquals(TradeEndpointSourceResult.UNSUPPORTED,
            endpoint.reserveExportCargo(transactionId, offerId, 1, null, 2));
        assertEquals(TradeEndpointSourceResult.UNSUPPORTED,
            endpoint.commitExportCargo(transactionId, offerId, 1, null, 2));
        assertEquals(TradeEndpointSourceResult.UNSUPPORTED,
            endpoint.releaseExportCargo(transactionId, offerId, 1, null, 2));
        assertEquals(TradeEndpointSourceResult.UNSUPPORTED, endpoint.settleExportPayment(transactionId, 2));
    }

    @Test
    void exportOfferBatchSizeIsBoundedByAvailabilityAndStackSize()
    {
        assertEquals(10, TradeEndpointExportOffer.calculateBatchSize(64, 10));
        assertEquals(64, TradeEndpointExportOffer.calculateBatchSize(64, 100));
        assertEquals(0, TradeEndpointExportOffer.calculateBatchSize(64, 0));
    }

    private static StationData identity(int endpointId, @Nonnull BlockPos position)
    {
        @SuppressWarnings("null")
        @Nonnull ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "registry"));

        return new StationData(dimension, endpointId, position);
    }

    private static final class TestEndpoint implements ITradeEndpoint
    {
        private final StationData identity;

        private TestEndpoint(StationData identity)
        {
            this.identity = identity;
        }

        @Override
        public StationData getTradeEndpointIdentity()
        {
            return identity;
        }

        @Override
        public ResourceKey<Level> getTradeEndpointDimension()
        {
            return identity.getDimension();
        }

        @Override
        public BlockPos getTradeEndpointPosition()
        {
            return identity.getBuildingPosition();
        }

        @Override
        public BlockPos getRailStartPosition()
        {
            return identity.getBuildingPosition();
        }

        @Override
        public boolean isOpenForTrade()
        {
            return true;
        }

        @Override
        public boolean acceptsImport(ItemStorage item, int price)
        {
            return true;
        }

        @Override
        public boolean reservePayment(UUID transactionId, int price)
        {
            return true;
        }

        @Override
        public boolean commitPayment(UUID transactionId, int price)
        {
            return true;
        }

        @Override
        public void releasePayment(UUID transactionId, int price)
        {
        }

        @Override
        public boolean acceptShipment(UUID transactionId, ItemStorage item)
        {
            return true;
        }

        @Override
        public void onShipmentDelivered(UUID transactionId)
        {
        }

        @Override
        public void markTradesDirty()
        {
        }
    }
}
