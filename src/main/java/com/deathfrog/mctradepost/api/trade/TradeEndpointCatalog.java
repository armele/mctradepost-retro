package com.deathfrog.mctradepost.api.trade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.util.NullnessBridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** World-persistent catalog of external endpoints available for station discovery. */
final class TradeEndpointCatalog extends SavedData
{
    private static final String DATA_NAME = MCTradePostMod.MODID + "_trade_endpoints";
    private static final String TAG_ENDPOINTS = "endpoints";
    private static final String TAG_DIMENSION = "dimension";
    private static final String TAG_IDENTITY = "identity";
    private static final String TAG_ROUTE_ANCHOR = "routeAnchor";
    private static final String TAG_DISPLAY_NAME = "displayName";
    private static final String TAG_ENDPOINT_TYPE = "endpointType";
    private static final @Nonnull Factory<TradeEndpointCatalog> FACTORY =
        new Factory<>(TradeEndpointCatalog::new, TradeEndpointCatalog::load);
    private final Map<GlobalPos, TradeEndpointDescriptor> endpoints = new HashMap<>();

    static TradeEndpointCatalog get(MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    void put(TradeEndpointDescriptor descriptor)
    {
        TradeEndpointDescriptor previous = endpoints.put(descriptor.identity(), descriptor);
        if (!descriptor.equals(previous))
        {
            setDirty();
        }
    }

    boolean remove(GlobalPos identity)
    {
        boolean removed = endpoints.remove(identity) != null;
        if (removed)
        {
            setDirty();
        }
        return removed;
    }

    TradeEndpointDescriptor get(GlobalPos identity)
    {
        return endpoints.get(identity);
    }

    List<TradeEndpointDescriptor> descriptors()
    {
        return Collections.unmodifiableList(new ArrayList<>(endpoints.values()));
    }

    static TradeEndpointCatalog load(CompoundTag tag, HolderLookup.Provider provider)
    {
        TradeEndpointCatalog catalog = new TradeEndpointCatalog();
        ListTag entries = tag.getList(TAG_ENDPOINTS, Tag.TAG_COMPOUND);

        for (int index = 0; index < entries.size(); index++)
        {
            CompoundTag entry = entries.getCompound(index);
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString(TAG_DIMENSION) + "");
            ResourceLocation endpointType = ResourceLocation.tryParse(entry.getString(TAG_ENDPOINT_TYPE) + "");
            if (dimension == null || endpointType == null || !entry.contains(TAG_IDENTITY, Tag.TAG_LONG)
                || !entry.contains(TAG_ROUTE_ANCHOR, Tag.TAG_LONG))
            {
                continue;
            }

            ResourceKey<Level> dimensionKey = ResourceKey.create(
                NullnessBridge.assumeNonnull(Registries.DIMENSION), dimension);
            @SuppressWarnings("null")
            GlobalPos identity = GlobalPos.of(dimensionKey, BlockPos.of(entry.getLong(TAG_IDENTITY)));
            TradeEndpointDescriptor descriptor = new TradeEndpointDescriptor(identity,
                BlockPos.of(entry.getLong(TAG_ROUTE_ANCHOR)), entry.getString(TAG_DISPLAY_NAME), endpointType);
            catalog.endpoints.put(identity, descriptor);
        }

        return catalog;
    }

    /** {@inheritDoc} */
    @Override
    public @Nonnull CompoundTag save(@Nonnull CompoundTag tag, @Nonnull HolderLookup.Provider provider)
    {
        ListTag entries = new ListTag();
        for (TradeEndpointDescriptor descriptor : endpoints.values())
        {
            CompoundTag entry = new CompoundTag();
            entry.putString(TAG_DIMENSION, descriptor.identity().dimension().location().toString() + "");
            entry.putLong(TAG_IDENTITY, descriptor.identity().pos().asLong());
            entry.putLong(TAG_ROUTE_ANCHOR, descriptor.routeAnchor().asLong());
            entry.putString(TAG_DISPLAY_NAME, descriptor.displayName());
            entry.putString(TAG_ENDPOINT_TYPE, descriptor.endpointType().toString() + "");
            entries.add(entry);
        }
        tag.put(TAG_ENDPOINTS, entries);
        return tag;
    }
}
