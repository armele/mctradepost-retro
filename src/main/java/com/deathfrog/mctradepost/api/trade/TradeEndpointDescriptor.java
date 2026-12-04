package com.deathfrog.mctradepost.api.trade;

import javax.annotation.Nonnull;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;

/** Durable discovery metadata for a block-backed external trade endpoint. */
public record TradeEndpointDescriptor(@Nonnull GlobalPos identity, @Nonnull BlockPos routeAnchor,
    @Nonnull String displayName, @Nonnull ResourceLocation endpointType)
{
    /** Generic endpoint type used by implementations that do not provide a more specific identifier. */
    public static final ResourceLocation GENERIC_TYPE = ResourceLocation.fromNamespaceAndPath("mctradepost", "generic");

    /**
     * Creates a normalized immutable descriptor.
     *
     * @param identity dimension-qualified block entity position
     * @param routeAnchor physical route-search endpoint
     * @param displayName player-visible endpoint name
     * @param endpointType stable adapter-defined endpoint type
     */
    @SuppressWarnings("null")
    public TradeEndpointDescriptor
    {
        identity = GlobalPos.of(identity.dimension(), identity.pos().immutable());
        routeAnchor = routeAnchor.immutable();
    }
}
