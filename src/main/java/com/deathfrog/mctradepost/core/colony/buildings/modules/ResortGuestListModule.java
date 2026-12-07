package com.deathfrog.mctradepost.core.colony.buildings.modules;

import java.util.List;

import org.jetbrains.annotations.NotNull;

import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingResort;
import com.deathfrog.mctradepost.core.entity.ai.workers.minimal.Vacationer;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IPersistentModule;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.util.Utils;
import com.deathfrog.mctradepost.api.colony.buildings.moduleviews.ExternalResortGuestView;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;

public class ResortGuestListModule extends AbstractBuildingModule implements IPersistentModule
{
    /**
     * Serializes the trade list to the given RegistryFriendlyByteBuf for
     * transmission to the client. 
     *
     * @param buf the buffer to serialize the trade list to.
     */
    @SuppressWarnings("null")
    @Override
    public void serializeToView(@NotNull final RegistryFriendlyByteBuf buf)
    {
        if (!(building instanceof BuildingResort resort))
        {
            buf.writeInt(0);
            buf.writeInt(0);
            return;
        }

        buf.writeInt(resort.getGuests().size());

        for (Vacationer vacationer : resort.getGuests())
        {
            buf.writeInt(vacationer.getCivilianId());
            buf.writeInt(vacationer.getState().ordinal());

            Skill skill = vacationer.getBurntSkill();
            List<ItemStorage> remedyList = vacationer.getRemedyItems();

            buf.writeBoolean(skill != null);
            if (skill != null)
            {
                String name = skill.name();

                if (name == null)
                {
                    name = "Unknown";
                }

                buf.writeUtf(name);
            }

            buf.writeInt(remedyList.size());

            for (ItemStorage remedy : remedyList)
            {
                Utils.serializeCodecMess(buf, remedy.getItemStack());
            }

            buf.writeInt(vacationer.getTargetLevel());
            buf.writeBoolean(vacationer.isCurrentlyAtResort());
        }

        List<ExternalResortGuestView> externalGuests = resort.getExternalGuestViews();
        buf.writeInt(externalGuests.size());

        for (ExternalResortGuestView guest : externalGuests)
        {
            buf.writeUUID(guest.visitId());
            ComponentSerialization.STREAM_CODEC.encode(buf, guest.displayName());
            buf.writeInt(guest.state().ordinal());
            buf.writeBoolean(guest.physical());
            buf.writeInt(guest.demands().size());
            for (net.minecraft.world.item.ItemStack demand : guest.demands())
            {
                Utils.serializeCodecMess(buf, demand);
            }
        }
    }
}
