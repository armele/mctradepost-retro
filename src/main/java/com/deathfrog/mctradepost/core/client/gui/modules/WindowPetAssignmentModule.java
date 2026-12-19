package com.deathfrog.mctradepost.core.client.gui.modules;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.colony.buildings.moduleviews.PetAssignmentModuleView;
import com.deathfrog.mctradepost.api.colony.buildings.moduleviews.PetAssignmentModuleView.PetWorkingLocationData;
import com.deathfrog.mctradepost.api.colony.buildings.views.PetshopView;
import com.deathfrog.mctradepost.api.entity.pets.PetData;
import com.deathfrog.mctradepost.api.util.TraceUtils;
import com.deathfrog.mctradepost.core.client.gui.modules.PetAssignmentState.Row;
import com.deathfrog.mctradepost.core.colony.buildings.modules.PetMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.PetMessage.PetAction;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneBuilders;
import com.ldtteam.blockui.controls.AbstractTextBuilder;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.ButtonImage;
import com.ldtteam.blockui.controls.EntityIcon;
import com.ldtteam.blockui.controls.Image;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.controls.Tooltip;
import com.ldtteam.blockui.views.DropDownList;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.core.client.gui.AbstractModuleWindow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nonnull;

import static com.minecolonies.api.util.constant.WindowConstants.*;

public class WindowPetAssignmentModule extends AbstractModuleWindow<PetAssignmentModuleView>
{
    private static final String RESOURCE_STRING = "gui/layouthuts/layoutpetassignment.xml";
    private static final String LABEL_HOWTO = "howto";
    private static final String WORK_TOOLTIP = "com.minecolonies.coremod.gui.petstore.worklocations.hover";
    private static final String IMAGE_HELP = "help";
    private static final String LABEL_PET_COUNT = "petcount";
    private static final String PET_COUNT_TOOLTIP = "com.minecolonies.coremod.gui.petstore.petcount.hover";
    private static final String LABEL_TYPE = "pettype";
    private static final String LABEL_OOR = "entityoor";
    private static final String BUILDING_SELECTION_ID = "buildings";
    private final PetAssignmentState assignments = new PetAssignmentState();
    private final Map<Button, Row> buttonRows = new WeakHashMap<>();
    private final Map<DropDownList, Binding> bindings = new WeakHashMap<>();
    private List<PetData<?>> pets = List.of();
    private List<PetWorkingLocationData> locations = List.of();
    private int lastCount = -1;
    private int lastCapacity = -1;
    private long tick;

    /**
     * Resource scrolling list.
     */
    private final ScrollingList petList;
    private final PetPortraits portraits = new PetPortraits();

    public static String TAG_BUTTON_SUMMONPET = "summonPet";
    public static String TAG_BUTTON_FREEPET = "freePet";

    /**
     * Creates the pet assignment window.
     *
     * @param moduleView synchronized assignment module
     */
    public WindowPetAssignmentModule(final PetAssignmentModuleView moduleView)
    {
        super(moduleView, ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, RESOURCE_STRING));

        registerButton(TAG_BUTTON_SUMMONPET, button -> sendAction(button, PetAction.SUMMON));
        registerButton(TAG_BUTTON_FREEPET, button -> sendAction(button, PetAction.FREE));

        petList = this.window.findPaneOfTypeByID("petlist", ScrollingList.class);

    }

    /**
     * Requests fresh server data and binds the list to the currently available snapshot.
     */
    @Override
    public void onOpened()
    {
        super.onOpened();
        
        new PetMessage(buildingView, PetAction.QUERY, null).sendToServer();

        final Text howto = findPaneOfTypeByID(LABEL_HOWTO, Text.class);
        final AbstractTextBuilder.TooltipBuilder howtoTipBuilder = PaneBuilders.tooltipBuilder().hoverPane(howto);
        howtoTipBuilder.append(Component.translatable(WORK_TOOLTIP));
        howtoTipBuilder.build();

        final Image help = findPaneOfTypeByID(IMAGE_HELP, Image.class);
        final AbstractTextBuilder.TooltipBuilder helpTipBuilder = PaneBuilders.tooltipBuilder().hoverPane(help);
        helpTipBuilder.append(Component.translatable(WORK_TOOLTIP));
        helpTipBuilder.build();

        refreshRoster();
        updatePetAssignmentList();
    }

    /** Refreshes the roster before BlockUI measures and binds its rows. */
    @Override
    public void onUpdate()
    {
        ++tick;
        refreshRoster();
        super.onUpdate();
    }

    private Row rowFor(final PetData<?> pet)
    {
        return new Row(pet.getEntityUuid(), pet.getWorkLocation());
    }

    private List<Row> roster(final List<PetData<?>> pets)
    {
        final List<Row> rows = new ArrayList<>(pets.size());
        for (final PetData<?> pet : pets)
        {
            rows.add(rowFor(pet));
        }
        return rows;
    }

    private List<PetData<?>> currentPets()
    {
        final List<PetData<?>> pets = new ArrayList<>();
        for (final PetData<?> pet : ((PetshopView) buildingView).getPets())
        {
            pets.add(pet);
        }
        return pets;
    }

    private void refreshRoster()
    {
        pets = currentPets();
        final List<Row> rows = roster(pets);
        assignments.reconcile(rows, tick);
        // BlockUI places open menus outside their row. Close them even if the row disappears.
        bindings.entrySet().removeIf(entry ->
        {
            final Binding binding = entry.getValue();
            if (binding.row().matches(rows, binding.index()))
            {
                return false;
            }
            entry.getKey().setHandler(null);
            entry.getKey().close();
            return true;
        });
        locations = getSortedWorkLocations();
        final int capacity = ((PetshopView) buildingView).getMaxPets();
        if (lastCount != pets.size() || lastCapacity != capacity)
        {
            lastCount = pets.size();
            lastCapacity = capacity;
            final Text label = findPaneOfTypeByID(LABEL_PET_COUNT, Text.class);
            label.setText(Component.literal(lastCount + " / " + capacity));
            final Tooltip tooltip = label.getHoverPane() instanceof Tooltip existing ? existing : PaneBuilders.tooltipBuilder().hoverPane(label).build();
            tooltip.setText(Component.translatable(PET_COUNT_TOOLTIP, lastCount, capacity));
        }
    }

    private void updatePetAssignmentList()
    {
        petList.enable();
        petList.show();
        petList.setDataProvider(new ScrollingList.DataProvider()
        {
            /** @return number of pets in this refresh */
            @Override
            public int getElementCount()
            {
                return pets.size();
            }

            /**
             * Binds a reusable pane to one pet in the current snapshot.
             *
             * @param index snapshot row
             * @param rowPane reusable row controls
             */
            @Override
            public void updateElement(final int index, @NotNull final Pane rowPane)
            {
                final ClientLevel level = Minecraft.getInstance().level;
                if (level == null || index < 0 || index >= pets.size())
                {
                    return;
                }
                final PetData<?> pet = pets.get(index);
                final Row row = rowFor(pet);
                rowPane.findPaneOfTypeByID(LABEL_TYPE, Text.class).setText(Component.literal(pet.getAnimalType()));
                final EntityIcon icon = rowPane.findPaneOfTypeByID(ENTITY_ICON, EntityIcon.class);
                portraits.update(level, pet, icon, rowPane.findPaneOfTypeByID(LABEL_OOR, Text.class));
                bindButton(rowPane.findPaneOfTypeByID(TAG_BUTTON_SUMMONPET, ButtonImage.class), row, "com.minecolonies.coremod.gui.petstore.summon");
                bindButton(rowPane.findPaneOfTypeByID(TAG_BUTTON_FREEPET, Button.class), row, "com.minecolonies.coremod.gui.petstore.setfree");
                bindDropdown(rowPane.findPaneOfTypeByID(BUILDING_SELECTION_ID, DropDownList.class), index, row);
            }
        });
    }

    private void bindButton(final Button button, final Row row, final @Nonnull String tooltip)
    {
        if (buttonRows.put(button, row) == null)
        {
            PaneBuilders.tooltipBuilder().hoverPane(button).build().setText(Component.translatable(tooltip));
        }
    }

    private record Binding(int index, Row row, List<PetWorkingLocationData> locations, BlockPos displayed)
    {
    }

    private void bindDropdown(final DropDownList dropdown, final int index, final Row row)
    {
        final BlockPos displayed = assignments.displayed(row);
        final Binding binding = new Binding(index, row, locations, displayed);
        final Binding previous = bindings.get(dropdown);
        if (binding.equals(previous))
        {
            return;
        }
        dropdown.setHandler(null);
        if (previous != null && (!previous.row().equals(row) || !previous.locations().equals(locations)))
        {
            dropdown.close();
        }
        bindings.put(dropdown, binding);
        final List<BlockPos> choices = new ArrayList<>();
        choices.add(BlockPos.ZERO);
        for (final PetWorkingLocationData location : locations)
        {
            choices.add(location.workLocation);
        }
        // Preserve unresolved assignments as a display-only entry after the valid choices.
        final boolean missing = !choices.contains(displayed);
        dropdown.setDataProvider(new DropDownList.DataProvider()
        {
            /** @return number of visible choices including any unresolved assignment */
            @Override
            public int getElementCount()
            {
                return choices.size() + (missing ? 1 : 0);
            }

            /**
             * @param choice dropdown index
             * @return localized label or an empty component for an invalid index
             */
            @SuppressWarnings("null")
            @Override
            public MutableComponent getLabel(final int choice)
            {
                if (choice == 0)
                {
                    return Component.translatable("mctradepost.pet.unassigned");
                }
                if (missing && choice == choices.size())
                {
                    return Component.translatable("mctradepost.pet.missing", displayed.toShortString());
                }
                if (choice < 0 || choice >= choices.size())
                {
                    return Component.empty();
                }
                final PetWorkingLocationData location = binding.locations().get(choice - 1);
                final BlockPos hut = buildingView.getPosition();
                final int distance = (int) BlockPosUtil.getDistance(hut, location.workLocation);
                return Component.translatableEscape(location.name + "")
                    .append(Component.literal(" - " + distance + "m "))
                    .append(BlockPosUtil.calcDirection(hut, location.workLocation).getShortText());
            }
        });
        dropdown.setSelectedIndex(missing ? choices.size() : choices.indexOf(displayed));
        updateSelectedLocationTooltip(dropdown, displayed);
        dropdown.setHandler(control -> selectLocation(control, binding, choices));
    }

    private void selectLocation(final DropDownList dropdown, final Binding binding, final List<BlockPos> choices)
    {
        // Rebind next tick even when an invalid or duplicate click is ignored.
        if (!bindings.remove(dropdown, binding) || !binding.locations().equals(getSortedWorkLocations()))
        {
            return;
        }
        final Row row = binding.row();
        final BlockPos target = assignments.select(row, binding.index(), roster(currentPets()), choices, dropdown.getSelectedIndex(), tick);
        if (target != null)
        {
            TraceUtils.dynamicTrace(TraceUtils.TRACE_PETASSIGNMENT, () ->
                MCTradePostMod.LOGGER.info("Assigning pet {} to {}", row.uuid(), target));
            final PetMessage message = new PetMessage(buildingView, PetAction.ASSIGN, row.uuid());
            message.setWorkLocation(target);
            message.sendToServer();
        }
    }

    /**
     * Returns the available work locations in deterministic nearest-first order.
     */
    private List<PetWorkingLocationData> getSortedWorkLocations()
    {
        final BlockPos hutPosition = buildingView.getPosition();
        final List<PetWorkingLocationData> workLocations = new ArrayList<>(moduleView.getPetWorkLocations());
        workLocations.sort(Comparator
            .comparingLong((PetWorkingLocationData location) -> BlockPosUtil.getDistanceSquared(hutPosition, location.workLocation))
            .thenComparingInt(location -> location.workLocation.getX())
            .thenComparingInt(location -> location.workLocation.getY())
            .thenComparingInt(location -> location.workLocation.getZ()));
        return workLocations;
    }

    /**
     * Shows the exact position for the value displayed by the collapsed dropdown.
     */
    private void updateSelectedLocationTooltip(final DropDownList dropDownList, final BlockPos workLocation)
    {
        final Button selectionButton = dropDownList.findFirstPaneByType(Button.class);
        selectionButton.setHoverPane(null);
        if (workLocation != null && !BlockPos.ZERO.equals(workLocation))
        {
            PaneBuilders.tooltipBuilder()
                .hoverPane(selectionButton)
                .append(Component.literal(workLocation.toShortString() + ""))
                .build();
        }
    }

    private void sendAction(final Button button, final PetAction action)
    {
        final Row row = buttonRows.get(button);
        final int index = petList.getListElementIndexByPane(button);
        if (row != null && row.matches(roster(currentPets()), index))
        {
            new PetMessage(buildingView, action, row.uuid()).sendToServer();
        }
    }
}
