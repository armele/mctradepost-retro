package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.deathfrog.mctradepost.api.util.MCTPInventoryUtils;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingMarketplace;
import com.minecolonies.api.crafting.ItemStorage;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Persisted idempotency ledger for native MineColonies trade endpoints.
 */
public final class NativeTradeTransactionLedger
{
    private static final int RETENTION_DAYS = 7;
    private static final int MAXIMUM_TERMINAL_ENTRIES = 512;
    /** Building NBT key containing the native trade transaction ledger. */
    public static final String NBT_TAG = "trade_transactions";
    static final String TAG_ENTRIES = "entries";
    static final String TAG_ID = "id";
    static final String TAG_PRICE = "price";
    static final String TAG_PAYMENT_STATE = "paymentState";
    static final String TAG_CARGO_ACCEPTED = "cargoAccepted";
    static final String TAG_TERMINAL_DAY = "terminalDay";

    private final Map<UUID, Entry> entries = new HashMap<UUID, Entry>();

    /** Payment lifecycle state recorded by a native endpoint. */
    enum PaymentState
    {
        RESERVED,
        COMMITTED,
        RELEASED
    }

    /**
     * Reserves payment exactly once for a transaction.
     *
     * @param owner native endpoint that owns the funds
     * @param transactionId transaction identifier
     * @param price requested price
     * @return {@code true} if payment is or was reserved
     */
    public boolean reservePayment(ITradeCapable owner, UUID transactionId, int price)
    {
        Entry existing = entries.get(transactionId);
        if (existing != null)
        {
            return existing.price == price && existing.paymentState != PaymentState.RELEASED;
        }
        if (price > 0 && !MCTPInventoryUtils.combinedInventoryRemoval(owner,
            new ItemStorage(BuildingMarketplace.tradeCurrency()), price))
        {
            return false;
        }
        entries.put(transactionId, new Entry(price, PaymentState.RESERVED, false, -1));
        owner.markTradesDirty();
        return true;
    }

    /**
     * Adopts payment removed by the pre-ledger shipment implementation during save migration.
     *
     * @param owner native endpoint that owns the migrated payment
     * @param transactionId migrated shipment identifier
     * @param price migrated price
     */
    public void adoptLegacyReservation(ITradeCapable owner, UUID transactionId, int price)
    {
        if (!entries.containsKey(transactionId))
        {
            entries.put(transactionId, new Entry(price, PaymentState.RESERVED, false, -1));
            owner.markTradesDirty();
        }
    }

    /**
     * Commits a reservation exactly once.
     *
     * @param owner native endpoint that owns the ledger
     * @param transactionId transaction identifier
     * @param price expected price
     * @return {@code true} if payment is committed
     */
    public boolean commitPayment(ITradeCapable owner, UUID transactionId, int price)
    {
        Entry entry = entries.get(transactionId);
        if (entry == null || entry.price != price || entry.paymentState == PaymentState.RELEASED)
        {
            return false;
        }
        if (entry.paymentState == PaymentState.RESERVED)
        {
            entry.paymentState = PaymentState.COMMITTED;
            owner.markTradesDirty();
        }
        return true;
    }

    /**
     * Releases a reservation at most once.
     *
     * @param owner native endpoint that owns the funds
     * @param transactionId transaction identifier
     * @param price expected price
     */
    public void releasePayment(ITradeCapable owner, UUID transactionId, int price)
    {
        Entry entry = entries.get(transactionId);
        if (entry == null || entry.price != price || entry.paymentState != PaymentState.RESERVED)
        {
            return;
        }
        if (price > 0)
        {
            MCTPInventoryUtils.insertOrDropByQuantity(owner,
                new ItemStorage(BuildingMarketplace.tradeCurrency(), price));
        }
        entry.paymentState = PaymentState.RELEASED;
        entry.terminalDay = owner.getColony().getDay();
        prune(owner.getColony().getDay());
        owner.markTradesDirty();
    }

    /**
     * Accepts cargo at most once.
     *
     * @param owner native endpoint receiving the cargo
     * @param transactionId transaction identifier
     * @param item delivered cargo
     * @return {@code true} when cargo is accepted
     */
    public boolean acceptShipment(ITradeCapable owner, UUID transactionId, ItemStorage item)
    {
        Entry entry = entries.get(transactionId);
        if (entry == null || entry.paymentState == PaymentState.RELEASED)
        {
            return false;
        }
        if (!entry.cargoAccepted)
        {
            MCTPInventoryUtils.insertOrDropByQuantity(owner, item);
            entry.cargoAccepted = true;
            owner.markTradesDirty();
        }
        return true;
    }

    /**
     * Marks a transaction delivered and prunes expired terminal tombstones.
     *
     * @param owner native endpoint that owns the ledger
     * @param transactionId delivered transaction identifier
     */
    public void complete(ITradeCapable owner, UUID transactionId)
    {
        Entry entry = entries.get(transactionId);
        if (entry != null && entry.terminalDay < 0)
        {
            entry.terminalDay = owner.getColony().getDay();
            prune(owner.getColony().getDay());
            owner.markTradesDirty();
        }
    }

    /**
     * Serializes this ledger.
     *
     * @return ledger NBT
     */
    @SuppressWarnings("null")
    public CompoundTag serializeNBT()
    {
        CompoundTag compound = new CompoundTag();
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Entry> mapEntry : entries.entrySet())
        {
            Entry entry = mapEntry.getValue();
            CompoundTag entryTag = new CompoundTag();
            entryTag.putUUID(TAG_ID, mapEntry.getKey());
            entryTag.putInt(TAG_PRICE, entry.price);
            entryTag.putString(TAG_PAYMENT_STATE, entry.paymentState.name());
            entryTag.putBoolean(TAG_CARGO_ACCEPTED, entry.cargoAccepted);
            entryTag.putInt(TAG_TERMINAL_DAY, entry.terminalDay);
            list.add(entryTag);
        }
        compound.put(TAG_ENTRIES, list);
        return compound;
    }

    /**
     * Restores this ledger from NBT.
     *
     * @param compound ledger NBT
     * @param currentDay current colony day used for retention pruning
     */
    public void deserializeNBT(CompoundTag compound, int currentDay)
    {
        entries.clear();
        ListTag list = compound.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entryTag = list.getCompound(i);
            if (!entryTag.hasUUID(TAG_ID))
            {
                continue;
            }
            try
            {
                PaymentState state = PaymentState.valueOf(entryTag.getString(TAG_PAYMENT_STATE));
                entries.put(entryTag.getUUID(TAG_ID), new Entry(entryTag.getInt(TAG_PRICE), state,
                    entryTag.getBoolean(TAG_CARGO_ACCEPTED), entryTag.getInt(TAG_TERMINAL_DAY)));
            }
            catch (IllegalArgumentException ignored)
            {
                // Ignore data written by an unknown future state.
            }
        }
        prune(currentDay);
    }

    private void prune(int currentDay)
    {
        entries.entrySet().removeIf(entry -> entry.getValue().terminalDay >= 0
            && currentDay - entry.getValue().terminalDay > RETENTION_DAYS);

        List<Map.Entry<UUID, Entry>> terminalEntries = new ArrayList<Map.Entry<UUID, Entry>>();
        for (Map.Entry<UUID, Entry> entry : entries.entrySet())
        {
            if (entry.getValue().terminalDay >= 0)
            {
                terminalEntries.add(entry);
            }
        }
        terminalEntries.sort(Comparator.comparingInt(entry -> entry.getValue().terminalDay));
        int excess = terminalEntries.size() - MAXIMUM_TERMINAL_ENTRIES;
        for (int i = 0; i < excess; i++)
        {
            entries.remove(terminalEntries.get(i).getKey());
        }
    }

    private static final class Entry
    {
        private final int price;
        private PaymentState paymentState;
        private boolean cargoAccepted;
        private int terminalDay;

        private Entry(int price, PaymentState paymentState, boolean cargoAccepted, int terminalDay)
        {
            this.price = price;
            this.paymentState = paymentState;
            this.cargoAccepted = cargoAccepted;
            this.terminalDay = terminalDay;
        }
    }
}
