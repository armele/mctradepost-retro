package com.deathfrog.mctradepost.core.client.gui.modules;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;

/** Window-local requests. The server's roster and work locations remain authoritative. */
final class PetAssignmentState
{
    // A rejected request may receive no reply. Allow a retry after five seconds.
    private static final int RETRY_TICKS = 100;
    private final Map<UUID, Pending> pending = new HashMap<>();

    record Row(UUID uuid, BlockPos location)
    {
        Row
        {
            if (location == null)
            {
                location = BlockPos.ZERO;
            }
        }

        boolean matches(final List<Row> roster, final int index)
        {
            return uuid != null && index >= 0 && index < roster.size() && uuid.equals(roster.get(index).uuid());
        }
    }

    private record Pending(BlockPos original, BlockPos target, long expires)
    {
    }

    void reconcile(final List<Row> roster, final long tick)
    {
        if (pending.isEmpty())
        {
            return;
        }
        final Map<UUID, BlockPos> current = new HashMap<>();
        for (final Row row : roster)
        {
            current.put(row.uuid(), row.location());
        }
        pending.entrySet().removeIf(entry -> tick >= entry.getValue().expires()
            || !entry.getValue().original().equals(current.get(entry.getKey())));
    }

    BlockPos displayed(final Row row)
    {
        final Pending request = pending.get(row.uuid());
        return request == null ? row.location() : request.target();
    }

    BlockPos select(final Row row, final int index, final List<Row> roster, final List<BlockPos> choices,
        final int selection, final long tick)
    {
        if (!row.matches(roster, index) || !row.equals(roster.get(index)) || pending.containsKey(row.uuid())
            || selection < 0 || selection >= choices.size())
        {
            return null;
        }
        final BlockPos target = choices.get(selection);
        if (target.equals(row.location()))
        {
            return null;
        }
        pending.put(row.uuid(), new Pending(row.location(), target, tick + RETRY_TICKS));
        return target;
    }
}
