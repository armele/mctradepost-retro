package com.deathfrog.mctradepost.api.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import javax.annotation.Nonnull;

import org.junit.jupiter.api.Test;

import com.minecolonies.api.crafting.ItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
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
        TestEndpoint endpoint = new TestEndpoint(identity(new BlockPos(4, 64, 4)));

        assertEquals(TradeEndpointRegistrationResult.REGISTERED, state.register(endpoint));

        assertSame(endpoint, state.resolve(endpoint.getTradeEndpointIdentity()));
        assertEquals(1, state.identities().size());
        assertTrue(state.unregister(endpoint));
        assertFalse(state.unregister(endpoint));
    }

    @Test
    void distinguishesRepeatedAndConflictingRegistrations()
    {
        TradeEndpointRegistryState state = new TradeEndpointRegistryState();
        GlobalPos adapterIdentity = identity(new BlockPos(5, 64, 5));
        TestEndpoint endpoint = new TestEndpoint(adapterIdentity);

        assertEquals(TradeEndpointRegistrationResult.REGISTERED, state.register(endpoint));
        assertEquals(TradeEndpointRegistrationResult.ALREADY_REGISTERED, state.register(endpoint));
        assertEquals(TradeEndpointRegistrationResult.REGISTERED_ENDPOINT_CONFLICT,
            state.register(new TestEndpoint(adapterIdentity)));
    }

    @Test
    void defaultDescriptorCapturesDurableDiscoveryMetadata()
    {
        GlobalPos adapterIdentity = identity(new BlockPos(6, 64, 6));
        TestEndpoint endpoint = new TestEndpoint(adapterIdentity);

        TradeEndpointDescriptor descriptor = endpoint.getTradeEndpointDescriptor();

        assertEquals(adapterIdentity, descriptor.identity());
        assertEquals(adapterIdentity.pos(), descriptor.routeAnchor());
        assertEquals(TradeEndpointDescriptor.GENERIC_TYPE, descriptor.endpointType());
        assertTrue(descriptor.displayName().contains(adapterIdentity.pos().toShortString()));
    }

    @Test
    void removesLiveRegistrationByDurableIdentity()
    {
        TradeEndpointRegistryState state = new TradeEndpointRegistryState();
        TestEndpoint endpoint = new TestEndpoint(identity(new BlockPos(8, 64, 8)));
        state.register(endpoint);

        state.remove(endpoint.getTradeEndpointIdentity());

        assertFalse(state.identities().contains(endpoint.getTradeEndpointIdentity()));
    }

    @Test
    void destinationOnlyEndpointHasSafeSourceDefaults()
    {
        TestEndpoint endpoint = new TestEndpoint(identity(new BlockPos(7, 64, 7)));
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

    private static GlobalPos identity(@Nonnull BlockPos position)
    {
        @SuppressWarnings("null")
        @Nonnull ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("test", "registry"));

        return GlobalPos.of(dimension, position);
    }

    private static final class TestEndpoint implements ITradeEndpoint
    {
        private final GlobalPos identity;

        private TestEndpoint(GlobalPos identity)
        {
            this.identity = identity;
        }

        @SuppressWarnings("null")
        @Override
        public @Nonnull GlobalPos getTradeEndpointIdentity()
        {
            return identity;
        }

        @Override
        public BlockPos getRouteStartPosition()
        {
            return identity.pos();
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
        public boolean acceptShipment(TradeEndpointShipment shipment)
        {
            return true;
        }

        @Override
        public void onShipmentDelivered(TradeEndpointShipment shipment)
        {
        }

        @Override
        public void markTradesDirty()
        {
        }
    }
}
