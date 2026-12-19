package com.deathfrog.mctradepost.core.client.gui.modules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.entity.pets.ITradePostPet;
import com.deathfrog.mctradepost.api.entity.pets.PetData;
import com.deathfrog.mctradepost.api.entity.pets.PetPortrait;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.ldtteam.blockui.PaneBuilders;
import com.ldtteam.blockui.controls.EntityIcon;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.controls.Tooltip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;

/** Window-local portrait cache. BlockUI updates visible rows every tick. */
final class PetPortraits
{
    private static final int REFRESH_TICKS = 20;
    private static final String HEALTH = "mctradepost.pet.health";
    private final Map<UUID, Animal> tracked = new HashMap<>();
    private final Map<PetData<?>, Animal> previews = new WeakHashMap<>();
    private final Map<EntityIcon, Binding> bindings = new WeakHashMap<>();
    private long nextScan = Long.MIN_VALUE;

    private record Binding(PetData<?> pet, Animal live, long refreshAt)
    {
    }

    void update(final ClientLevel level, final PetData<?> pet, final EntityIcon icon, final Text unavailable)
    {
        final Animal live = resolve(level, pet);
        final Binding previous = bindings.get(icon);
        if (previous != null && previous.pet() == pet && previous.live() == live && level.getGameTime() < previous.refreshAt())
        {
            return;
        }
        
        bindings.put(icon, new Binding(pet, live, level.getGameTime() + REFRESH_TICKS));
        final PetPortrait snapshot = pet.getPortrait();
        TraceUtils.dynamicTrace(TraceUtils.TRACE_PETASSIGNMENT, () ->
        {
            final LocalPlayer player = Minecraft.getInstance().player;
            final BlockPos position = live == null ? snapshot.position() : live.blockPosition();
            final Double distance = player == null || position == null ? null : Math.sqrt(player.blockPosition().distSqr(position));
            MCTradePostMod.LOGGER.info("Pet {} server ID {} client ID {} position {} distance {} snapshot tick {}",
                pet.getEntityUuid(), pet.getEntityId(), live == null ? null : live.getId(), position, distance, snapshot.gameTime());
        });

        if (live == null && !previews.containsKey(pet))
        {
            Animal preview = null;
            try
            {
                preview = snapshot.preview(level, pet.getPetDefinition());
            }
            catch (final RuntimeException exception)
            {
                MCTradePostMod.LOGGER.warn("Cannot create pet preview for {}", pet.getEntityUuid(), exception);
            }
            previews.put(pet, preview);
        }

        final Animal display = live == null ? previews.get(pet) : live;
        if (display == null)
        {
            icon.resetEntity();
            icon.hide();
            unavailable.show();
            return;
        }

        unavailable.hide();
        icon.setEntity(display);
        icon.show();
        final Tooltip tooltip = icon.getHoverPane() instanceof Tooltip existing ? existing : PaneBuilders.tooltipBuilder().hoverPane(icon).build();
        final List<MutableComponent> lines = new ArrayList<>();
        if (live != null)
        {
            lines.add(live.getName().copy());
            lines.add(Component.literal(live.blockPosition().toShortString() + ""));
            lines.add(Component.translatable(HEALTH, (int) live.getHealth(), (int) live.getMaxHealth()));
        }
        else
        {
            lines.add(Component.literal(snapshot.name().isEmpty() ? pet.getAnimalType() + "" : snapshot.name() + ""));
            final BlockPos position = snapshot.position();
            lines.add(Component.translatable(snapshot.statusKey(pet.getEntityId()) + ""));
            if (position != null)
            {
                lines.add(Component.literal(position.toShortString() + ""));
            }

            if (snapshot.maxHealth() > 0)
            {
                lines.add(Component.translatable(HEALTH, (int) snapshot.health(), (int) snapshot.maxHealth()));
            }

            if (snapshot.gameTime() >= 0)
            {
                final long age = Math.max(0, level.getGameTime() - snapshot.gameTime()) / REFRESH_TICKS;
                lines.add(Component.translatable("mctradepost.pet.snapshot", age));
            }
        }

        tooltip.setText(lines);
    }

    private Animal resolve(final ClientLevel level, final PetData<?> pet)
    {
        final UUID uuid = pet.getEntityUuid();
        if (uuid == null)
        {
            return null;
        }

        final Entity candidate = level.getEntity(pet.getEntityId());
        if (candidate instanceof Animal animal && !animal.isRemoved() && uuid.equals(animal.getUUID()))
        {
            return animal;
        }

        // Share a single scan across all rows with absent or stale runtime IDs.
        if (level.getGameTime() >= nextScan)
        {
            nextScan = level.getGameTime() + REFRESH_TICKS;
            tracked.clear();
            for (final Entity entity : level.entitiesForRendering())
            {
                if (entity instanceof Animal animal && animal instanceof ITradePostPet)
                {
                    tracked.put(animal.getUUID(), animal);
                }
            }
        }

        final Animal match = tracked.get(uuid);
        return match != null && !match.isRemoved() && match.level() == level ? match : null;
    }
}
