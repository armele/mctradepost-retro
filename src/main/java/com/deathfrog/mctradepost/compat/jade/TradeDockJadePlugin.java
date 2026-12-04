package com.deathfrog.mctradepost.compat.jade;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.core.blocks.BlockTradeDock;
import com.deathfrog.mctradepost.core.blocks.blockentity.TradeDockBlockEntity;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.WaterRouteRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/** Adds linked Trade Dock destinations to Jade's block overlay. */
@WailaPlugin
public class TradeDockJadePlugin implements IWailaPlugin
{
    private static final ResourceLocation LINKED_DOCKS = ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "linked_trade_docks");

    /** Registers the server-side provider that supplies authoritative dock link data. */
    @Override
    public void register(IWailaCommonRegistration registration)
    {
        registration.registerBlockDataProvider(LinkedDocksProvider.INSTANCE, TradeDockBlockEntity.class);
    }

    /** Registers the client-side component rendered for Trade Dock blocks. */
    @Override
    public void registerClient(IWailaClientRegistration registration)
    {
        registration.registerBlockComponent(LinkedDocksProvider.INSTANCE, BlockTradeDock.class);
    }

    private enum LinkedDocksProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor>
    {
        INSTANCE;

        private static final String DESTINATIONS_TAG = "Destinations";
        private static final String X_TAG = "X";
        private static final String Y_TAG = "Y";
        private static final String Z_TAG = "Z";

        /** Adds each linked dock coordinate supplied by the server to the overlay. */
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config)
        {
            ListTag destinations = accessor.getServerData().getList(DESTINATIONS_TAG, Tag.TAG_COMPOUND);
            if (destinations.isEmpty())
            {
                return;
            }

            tooltip.add(Component.translatable("jade.mctradepost.trade_dock.linked").withStyle(ChatFormatting.GRAY));
            for (Tag destinationTag : destinations)
            {
                CompoundTag destination = (CompoundTag) destinationTag;
                BlockPos position = new BlockPos(destination.getInt(X_TAG), destination.getInt(Y_TAG), destination.getInt(Z_TAG));
                tooltip.add(Component.translatable("jade.mctradepost.trade_dock.destination", position.toShortString())
                    .withStyle(ChatFormatting.GRAY));
            }
        }

        /** Collects all persistent water-route destinations linked to the targeted dock. */
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor)
        {
            if (!(accessor.getBlockEntity() instanceof TradeDockBlockEntity dock))
            {
                return;
            }

            ListTag destinations = new ListTag();
            BlockPos dockPosition = dock.getBlockPos();
            for (WaterRouteRegistry.WaterLink link : dock.links())
            {
                BlockPos destinationPosition = link.other(dockPosition);
                CompoundTag destination = new CompoundTag();
                destination.putInt(X_TAG, destinationPosition.getX());
                destination.putInt(Y_TAG, destinationPosition.getY());
                destination.putInt(Z_TAG, destinationPosition.getZ());
                destinations.add(destination);
            }
            data.put(DESTINATIONS_TAG, destinations);
        }

        /** Returns the stable identifier used by Jade for data transport and user configuration. */
        @Override
        public ResourceLocation getUid()
        {
            return LINKED_DOCKS;
        }
    }
}
