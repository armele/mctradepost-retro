package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nonnull;

import org.junit.jupiter.api.Test;

import com.minecolonies.api.colony.IColony;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

class NativeTradeTransactionLedgerTest
{
    @Test
    void zeroPriceReservationAndCommitAreIdempotent()
    {
        NativeTradeTransactionLedger ledger = new NativeTradeTransactionLedger();
        ITradeCapable owner = ownerAtDay(12);
        UUID transactionId = UUID.randomUUID();

        assertTrue(ledger.reservePayment(owner, transactionId, 0));
        assertTrue(ledger.reservePayment(owner, transactionId, 0));
        assertTrue(ledger.commitPayment(owner, transactionId, 0));
        assertTrue(ledger.commitPayment(owner, transactionId, 0));

        NativeTradeTransactionLedger restored = new NativeTradeTransactionLedger();
        restored.deserializeNBT(ledger.serializeNBT(), 12);
        assertTrue(restored.commitPayment(owner, transactionId, 0));
    }

    @Test
    void releasedReservationCannotBeReservedOrCommittedAgain()
    {
        NativeTradeTransactionLedger ledger = new NativeTradeTransactionLedger();
        ITradeCapable owner = ownerAtDay(4);
        UUID transactionId = UUID.randomUUID();

        assertTrue(ledger.reservePayment(owner, transactionId, 0));
        ledger.releasePayment(owner, transactionId, 0);
        ledger.releasePayment(owner, transactionId, 0);

        assertFalse(ledger.reservePayment(owner, transactionId, 0));
        assertFalse(ledger.commitPayment(owner, transactionId, 0));
    }

    @SuppressWarnings("null")
    @Test
    void removesTerminalTransactionsOlderThanSevenDays()
    {
        UUID expiredId = UUID.randomUUID();
        UUID retainedId = UUID.randomUUID();
        CompoundTag source = ledgerTag(entryTag(expiredId, 10,
            NativeTradeTransactionLedger.PaymentState.COMMITTED, true, 2),
            entryTag(retainedId, 10, NativeTradeTransactionLedger.PaymentState.COMMITTED, true, 3));

        NativeTradeTransactionLedger ledger = new NativeTradeTransactionLedger();
        ledger.deserializeNBT(source, 10);

        Set<UUID> retainedIds = readIds(ledger.serializeNBT());
        assertEquals(1, retainedIds.size());
        assertTrue(retainedIds.contains(retainedId));
    }

    @SuppressWarnings("null")
    @Test
    void capsTerminalTombstonesButRetainsActiveTransactions()
    {
        ListTag entries = new ListTag();
        UUID activeId = UUID.randomUUID();
        entries.add(entryTag(activeId, 5, NativeTradeTransactionLedger.PaymentState.RESERVED, false, -1));
        for (int i = 0; i < 514; i++)
        {
            entries.add(entryTag(UUID.randomUUID(), 5,
                NativeTradeTransactionLedger.PaymentState.COMMITTED, true, 100));
        }
        CompoundTag source = new CompoundTag();
        source.put(NativeTradeTransactionLedger.TAG_ENTRIES, entries);

        NativeTradeTransactionLedger ledger = new NativeTradeTransactionLedger();
        ledger.deserializeNBT(source, 100);

        Set<UUID> retainedIds = readIds(ledger.serializeNBT());
        assertEquals(513, retainedIds.size());
        assertTrue(retainedIds.contains(activeId));
    }

    private static CompoundTag ledgerTag(CompoundTag... entries)
    {
        CompoundTag ledger = new CompoundTag();
        ListTag list = new ListTag();
        for (CompoundTag entry : entries)
        {
            list.add(entry);
        }
        ledger.put(NativeTradeTransactionLedger.TAG_ENTRIES, list);
        return ledger;
    }

    @SuppressWarnings("null")
    private static CompoundTag entryTag(@Nonnull UUID id, int price,
        NativeTradeTransactionLedger.PaymentState paymentState, boolean cargoAccepted, int terminalDay)
    {
        CompoundTag entry = new CompoundTag();
        entry.putUUID(NativeTradeTransactionLedger.TAG_ID, id);
        entry.putInt(NativeTradeTransactionLedger.TAG_PRICE, price);
        entry.putString(NativeTradeTransactionLedger.TAG_PAYMENT_STATE, paymentState.name());
        entry.putBoolean(NativeTradeTransactionLedger.TAG_CARGO_ACCEPTED, cargoAccepted);
        entry.putInt(NativeTradeTransactionLedger.TAG_TERMINAL_DAY, terminalDay);
        return entry;
    }

    private static Set<UUID> readIds(CompoundTag ledger)
    {
        Set<UUID> ids = new HashSet<UUID>();
        ListTag entries = ledger.getList(NativeTradeTransactionLedger.TAG_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++)
        {
            ids.add(entries.getCompound(i).getUUID(NativeTradeTransactionLedger.TAG_ID));
        }
        return ids;
    }

    private static ITradeCapable ownerAtDay(int day)
    {
        IColony colony = (IColony) Proxy.newProxyInstance(IColony.class.getClassLoader(),
            new Class<?>[] {IColony.class}, (proxy, method, arguments) -> {
                if (method.getName().equals("getDay"))
                {
                    return day;
                }
                return defaultValue(method.getReturnType());
            });
        return (ITradeCapable) Proxy.newProxyInstance(ITradeCapable.class.getClassLoader(),
            new Class<?>[] {ITradeCapable.class}, (proxy, method, arguments) -> {
                if (method.getName().equals("getColony"))
                {
                    return colony;
                }
                return defaultValue(method.getReturnType());
            });
    }

    private static Object defaultValue(Class<?> type)
    {
        if (!type.isPrimitive())
        {
            return null;
        }
        if (type == boolean.class)
        {
            return false;
        }
        if (type == char.class)
        {
            return '\0';
        }
        if (type == byte.class)
        {
            return (byte) 0;
        }
        if (type == short.class)
        {
            return (short) 0;
        }
        if (type == int.class)
        {
            return 0;
        }
        if (type == long.class)
        {
            return 0L;
        }
        if (type == float.class)
        {
            return 0.0F;
        }
        return 0.0D;
    }
}
