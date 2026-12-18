package com.deathfrog.mctradepost.core.client.gui.modules;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.colony.buildings.moduleviews.PetTrainingItemsModuleView;
import com.deathfrog.mctradepost.core.livestock.LivestockPacket;
import com.deathfrog.mctradepost.core.livestock.TrainingOffer;
import com.deathfrog.mctradepost.api.research.MCTPResearchConstants;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingMarketplace;
import com.ldtteam.blockui.Color;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneBuilders;
import com.ldtteam.blockui.controls.AbstractTextBuilder;
import com.ldtteam.blockui.controls.EntityIcon;
import com.ldtteam.blockui.controls.Image;
import com.ldtteam.blockui.controls.ItemIcon;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.core.client.gui.AbstractModuleWindow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import static com.minecolonies.api.util.constant.WindowConstants.*;

public class WindowPetTrainingItemsModule extends AbstractModuleWindow<PetTrainingItemsModuleView>
{
    @SuppressWarnings("unused")
    private Logger LOGGER = Logger.getLogger(MCTradePostMod.MODID);
    
    /**
     * The resource string.
     */
    private static final String RESOURCE_STRING = "gui/layouthuts/layoutpettrainingitems.xml";

    private static final String IMAGE_HELP = "help";
    private static final String LABEL_PETLIST = "petlist";
    private static final String LABEL_TYPE = "pettype";
    private static final String LABEL_TRAINING_ITEM = "trainingitem";
    private static final String LABEL_COIN_ITEM = "coinitem";
    private static final String LABEL_HOWTO = "howto";
    private static final String LABEL_TITLE = "title";
    private static final String LABEL_RESEARCH_REQUIRED = "researchrequired";

    /**
     * Resource scrolling list.
     */
    private final ScrollingList petList;
    private final Map<TrainingOffer, Entity> previewEntities = new HashMap<>();
    protected final int husbandryResearch;
    protected final int exoticLevelResearch;


    /**
     * Constructor for the minimum stock window view.
     *
     * @param building   class extending
     * @param moduleView the module view.
     */
    public WindowPetTrainingItemsModule(final PetTrainingItemsModuleView moduleView)
    {
        super(moduleView, ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, RESOURCE_STRING));
        husbandryResearch = (int) moduleView.getColony().getResearchManager().getResearchEffects().getEffectStrength(MCTPResearchConstants.HUSBANDRY);  
        exoticLevelResearch = (int) moduleView.getColony().getResearchManager().getResearchEffects().getEffectStrength(MCTPResearchConstants.EXOTIC); 

        petList = this.window.findPaneOfTypeByID(LABEL_PETLIST, ScrollingList.class);

    }

    /**
     * Called when the window is opened.
     * 
     * @see AbstractModuleWindow#onOpened()
     */
    @Override
    public void onOpened()
    {
        super.onOpened();

        final Text howto = findPaneOfTypeByID(LABEL_HOWTO, Text.class);
        final AbstractTextBuilder.TooltipBuilder howtoTipBuilder = PaneBuilders.tooltipBuilder().hoverPane(howto);
        howtoTipBuilder.append(moduleView.getItemsTooltip());
        howtoTipBuilder.build();
    
        final Image help = findPaneOfTypeByID(IMAGE_HELP, Image.class);
        final AbstractTextBuilder.TooltipBuilder helpTipBuilder = PaneBuilders.tooltipBuilder().hoverPane(help);
        helpTipBuilder.append(moduleView.getItemsTooltip());
        helpTipBuilder.build();

        findPaneOfTypeByID(LABEL_TITLE, Text.class).setText(moduleView.getDesc());
        if (moduleView.requiresHusbandryResearch() && husbandryResearch <= 0)
        {
            howto.hide();
            help.hide();
        }
        updatePetTrainingList();
    }

    /**
     * Updates the resource list in the GUI with the info we need.
     */
    private void updatePetTrainingList()
    {
        final Text researchRequired = findPaneOfTypeByID(LABEL_RESEARCH_REQUIRED, Text.class);
        if (moduleView.requiresHusbandryResearch() && husbandryResearch <= 0)
        {
            petList.hide();
            researchRequired.show();
            return;
        }

        researchRequired.hide();
        petList.enable();
        petList.show();
        petList.setDataProvider(new ScrollingList.DataProvider()
        {
            private final List<TrainingOffer> activePetTypes = new ArrayList<>();
            private final List<TrainingOffer> pets = TrainingOffer.pets();
            private List<TrainingOffer> displayed;

            /**
             * The number of rows of the list.
             * 
             * @return the number.
             */
            @Override
            public int getElementCount()
            {

                List<TrainingOffer> offers = moduleView.displaysPets() ? pets : LivestockPacket.clientOffers();
                if (displayed != offers)
                {
                    displayed = offers;
                    activePetTypes.clear();
                    previewEntities.clear();
                    for (TrainingOffer offer : offers)
                    {
                        if (offer.exoticLevel() <= exoticLevelResearch)
                        {
                            activePetTypes.add(offer);
                        }
                    }
                }
                return activePetTypes.size();
            }

            /**
             * Inserts the elements into each row.
             * 
             * @param index   the index of the row/list element.
             * @param rowPane the parent Pane for the row, containing the elements to update.
             */
            @SuppressWarnings("null")
            @Override
            public void updateElement(final int index, @NotNull final Pane rowPane)
            {
                ClientLevel level = Minecraft.getInstance().level;

                if (level == null)
                {
                    return;
                }

                final EntityIcon entityIcon = rowPane.findPaneOfTypeByID(ENTITY_ICON, EntityIcon.class);

                TrainingOffer petTypeEntry = activePetTypes.get(index);
                // Keep one preview entity per type for the lifetime of this screen. PetCat
                // randomizes its variant when constructed, so recreating it on every list
                // refresh caused the displayed coat to flash rapidly between variants.
                Entity previewEntity = previewEntities.computeIfAbsent(petTypeEntry,
                    type -> type.entityType().create(level));
                
                if (previewEntity != null)
                {
                    entityIcon.setEntity(previewEntity);
                    final AbstractTextBuilder.TooltipBuilder hoverPaneBuilder = PaneBuilders.tooltipBuilder().hoverPane(entityIcon);
                    hoverPaneBuilder.append(previewEntity.getName());
                    hoverPaneBuilder.build();
                    entityIcon.show();
                    final Text petType = rowPane.findPaneOfTypeByID(LABEL_TYPE, Text.class);
                    Component type = petTypeEntry.entityType().getDescription();
                    String typeText = type.getString();
                    petType.setText(Component.literal(typeText));       // If we use the component directly it comes out white for some reason
                    petType.setColors(Color.getByName("black", 0));
                }
                else
                {
                    entityIcon.hide();
                }

                final ItemIcon trainingStackDisplay = rowPane.findPaneOfTypeByID(LABEL_TRAINING_ITEM, ItemIcon.class);
                if (!petTypeEntry.trainingStack().isEmpty())
                {
                    trainingStackDisplay.setVisible(true);
                    trainingStackDisplay.setItem(petTypeEntry.trainingStack());
                }

                final ItemIcon coinStackDisplay = rowPane.findPaneOfTypeByID(LABEL_COIN_ITEM, ItemIcon.class);
                if (petTypeEntry.coinCost() > 0)
                {
                    coinStackDisplay.setVisible(true);
                    coinStackDisplay.setItem(new ItemStack(NullnessBridge.assumeNonnull(BuildingMarketplace.tradeCurrency()), petTypeEntry.coinCost()));
                }
            }

        });
    }

}
