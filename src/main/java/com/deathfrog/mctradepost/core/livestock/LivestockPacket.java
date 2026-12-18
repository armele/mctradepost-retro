package com.deathfrog.mctradepost.core.livestock;

import java.util.List;

import com.deathfrog.mctradepost.MCTradePostMod;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Full server snapshot, including an empty list when all livestock is disabled.
 *
 * @param offers validated livestock in procurement order
 */
public record LivestockPacket(List<TrainingOffer> offers) implements CustomPacketPayload
{
    @SuppressWarnings("null")
    public static final Type<LivestockPacket> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "sync_livestock"));

    @SuppressWarnings("null")
    private static final StreamCodec<RegistryFriendlyByteBuf, TrainingOffer> OFFER = StreamCodec.composite(
        ByteBufCodecs.registry(Registries.ENTITY_TYPE), TrainingOffer::entityType,
        ByteBufCodecs.registry(Registries.ITEM), TrainingOffer::item,
        ByteBufCodecs.VAR_INT, TrainingOffer::count,
        ByteBufCodecs.VAR_INT, TrainingOffer::coinCost,
        ByteBufCodecs.VAR_INT, TrainingOffer::exoticLevel,
        (entity, item, count, cost, level) -> new TrainingOffer(entity, item, count, cost, level, false));

    @SuppressWarnings("null")
    public static final StreamCodec<RegistryFriendlyByteBuf, LivestockPacket> CODEC =
        OFFER.apply(ByteBufCodecs.list()).map(LivestockPacket::new, LivestockPacket::offers);

    private static List<TrainingOffer> clientOffers = List.of();

    /**
     * @return the clientbound payload type
     */
    @Override
    public Type<LivestockPacket> type()
    {
        return TYPE;
    }

    /**
     * Replaces the client snapshot on the client thread, independently of an integrated server.
     */
    public void apply()
    {
        clientOffers = List.copyOf(offers);
    }

    /**
     * @return the most recent immutable client snapshot
     */
    public static List<TrainingOffer> clientOffers()
    {
        return clientOffers;
    }
}
