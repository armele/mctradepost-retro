package com.deathfrog.mctradepost.core.commands;

import java.util.ArrayList;
import java.util.List;

import com.deathfrog.mctradepost.api.trade.TradeEndpointDescriptor;

/** Pure text formatting for the external trade registry diagnostic command. */
final class TradeRegistryListFormatter
{
    private static final String YES = "yes";
    private static final String NO = "no";
    private static final String NONE = "none";
    private static final String UNKNOWN = "unknown";

    private TradeRegistryListFormatter()
    {
    }

    static List<String> format(int index, TradeRegistryEndpointSnapshot snapshot)
    {
        TradeEndpointDescriptor descriptor = snapshot.descriptor();
        List<String> lines = new ArrayList<>();
        lines.add("[" + index + "] " + descriptor.displayName() + " [" + descriptor.endpointType() + "]");
        lines.add("    identity=" + descriptor.identity().dimension().location() + " "
            + descriptor.identity().pos().toShortString());
        lines.add("    routeAnchor=" + descriptor.routeAnchor().toShortString());
        lines.add("    live=" + yesNo(snapshot.live()) + " dimensionAvailable=" + yesNo(snapshot.dimensionAvailable())
            + " chunkLoaded=" + yesNo(snapshot.chunkLoaded()));
        if (snapshot.chunkLoaded())
        {
            lines.add("    blockEntity=" + value(snapshot.blockEntityClass()) + " endpointBlock="
                + yesNo(snapshot.endpointBlock()));
        }
        if (snapshot.live())
        {
            lines.add("    implementation=" + value(snapshot.implementationClass()) + " open="
                + yesNo(snapshot.open()));
        }
        else
        {
            lines.add("    implementation=" + NONE + " open=" + UNKNOWN);
        }
        return List.copyOf(lines);
    }

    private static String yesNo(boolean value)
    {
        return value ? YES : NO;
    }

    private static String value(String value)
    {
        return value == null || value.isBlank() ? NONE : value;
    }
}

record TradeRegistryEndpointSnapshot(TradeEndpointDescriptor descriptor, boolean live, boolean dimensionAvailable,
    boolean chunkLoaded, String blockEntityClass, boolean endpointBlock, String implementationClass, boolean open)
{
}
