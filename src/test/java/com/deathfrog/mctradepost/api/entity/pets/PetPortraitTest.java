package com.deathfrog.mctradepost.api.entity.pets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

class PetPortraitTest
{
    private static final String PORTRAIT = "portrait";
    private static final String COAT = "coat";
    private static final String HEALTH = "health";
    private static final String LAST_KNOWN = "mctradepost.pet.last_known";
    private static final BlockPos POSITION = new BlockPos(-89, 70, 122);

    private static ITradePostPet petWith(final InvocationHandler handler)
    {
        return (ITradePostPet) Proxy.newProxyInstance(ITradePostPet.class.getClassLoader(), new Class<?>[] {ITradePostPet.class}, handler);
    }

    @Test
    void defaultHooksLeaveAppearanceEmpty()
    {
        final ITradePostPet pet = petWith((proxy, method, args) -> InvocationHandler.invokeDefault(proxy, method, args));
        final CompoundTag snapshot = new CompoundTag();
        PetPortrait.writeAppearance(snapshot, pet);
        pet.readPortraitData(snapshot);
        assertTrue(snapshot.isEmpty());
    }

    @Test
    void customAppearanceIsDetachedFromCommonFields()
    {
        final CompoundTag snapshot = new CompoundTag();
        snapshot.putFloat(HEALTH, 10);
        PetPortrait.writeAppearance(snapshot, petWith((proxy, method, args) ->
        {
            ((CompoundTag) args[0]).putInt(COAT, 7);
            return null;
        }));
        final CompoundTag record = new CompoundTag();
        record.put(PORTRAIT, snapshot);
        final PetPortrait portrait = new PetPortrait(record);
        final CompoundTag appearance = portrait.appearance();
        assertEquals(1, appearance.size());
        appearance.remove(COAT);
        assertEquals(7, portrait.appearance().getInt(COAT));
        assertEquals(10, portrait.health());
    }

    @Test
    void failedWriterDiscardsPartialAppearance()
    {
        final CompoundTag snapshot = new CompoundTag();
        PetPortrait.writeAppearance(snapshot, petWith((proxy, method, args) ->
        {
            ((CompoundTag) args[0]).putInt(COAT, 1);
            throw new IllegalStateException("Simulated add-on failure");
        }));
        assertTrue(snapshot.isEmpty());
    }

    @Test
    void flatSnapshotsExposeOnlyLegacyAppearanceFields()
    {
        final CompoundTag snapshot = new CompoundTag();
        snapshot.putInt(PetPortrait.VARIANT, 3);
        snapshot.putInt(PetPortrait.HIDDEN, 4);
        snapshot.putFloat(HEALTH, 9);
        final CompoundTag record = new CompoundTag();
        record.put(PORTRAIT, snapshot);
        final CompoundTag appearance = new PetPortrait(record).appearance();
        assertEquals(2, appearance.size());
        assertEquals(3, appearance.getInt(PetPortrait.VARIANT));
        assertEquals(4, appearance.getInt(PetPortrait.HIDDEN));
    }

    @Test
    void legacyRecordsDoNotInventANameHealthOrLocation()
    {
        final CompoundTag record = new CompoundTag();
        PetPortrait.rememberPosition(record, BlockPos.ZERO);
        final PetPortrait portrait = new PetPortrait(record);
        assertNull(portrait.position());
        assertEquals("", portrait.name());
        assertEquals(0, portrait.maxHealth());
        assertEquals(-1, portrait.gameTime());
        assertEquals("com.minecolonies.coremod.gui.petstore.outofrange", portrait.statusKey(-1));
    }

    @Test
    void managerPositionAloneIsLastKnown()
    {
        final CompoundTag record = new CompoundTag();
        PetPortrait.rememberPosition(record, POSITION);
        final PetPortrait portrait = new PetPortrait(record);
        assertEquals(POSITION, portrait.position());
        assertEquals(LAST_KNOWN, portrait.statusKey(-1));
    }

    @Test
    void cachedSnapshotRetainsValuesWithoutClaimingServerPresence()
    {
        final CompoundTag record = new CompoundTag();
        final CompoundTag snapshot = new CompoundTag();
        final String name = "Pip";
        snapshot.putString("name", name);
        snapshot.putLong("gameTime", 0);
        snapshot.putFloat(HEALTH, 6.5F);
        snapshot.putFloat("maxHealth", 10);
        record.put(PORTRAIT, snapshot);
        PetPortrait.rememberPosition(record, POSITION);
        final PetPortrait portrait = new PetPortrait(record.copy());
        assertEquals(name, portrait.name());
        assertEquals(6.5F, portrait.health());
        assertEquals(10, portrait.maxHealth());
        assertEquals(POSITION, portrait.position());
        assertEquals("mctradepost.pet.server_loaded", portrait.statusKey(42));
        assertEquals(LAST_KNOWN, portrait.statusKey(-1));
    }
}
