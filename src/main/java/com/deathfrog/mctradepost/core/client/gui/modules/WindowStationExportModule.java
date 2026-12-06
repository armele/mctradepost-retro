package com.deathfrog.mctradepost.core.client.gui.modules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.NotNull;

import com.deathfrog.mctradepost.MCTradePostMod;
import com.deathfrog.mctradepost.api.colony.buildings.moduleviews.BuildingStationExportModuleView;
import com.deathfrog.mctradepost.api.colony.buildings.views.StationView;
import com.deathfrog.mctradepost.api.util.GuiUtil;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.api.trade.TradeEndpointImportOffer;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ExportData;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ExportData.TradeDefinition;
import com.deathfrog.mctradepost.core.colony.buildings.modules.TradeMessage.TradeType;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingMarketplace;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MCTPBuildingModules;
import com.deathfrog.mctradepost.core.colony.buildings.modules.TradeMessage;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DimPos;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData.RouteConnectionStatus;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneBuilders;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.ButtonImage;
import com.ldtteam.blockui.controls.ItemIcon;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.Box;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.client.gui.AbstractModuleWindow;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class WindowStationExportModule extends AbstractModuleWindow<BuildingStationExportModuleView>
{
    private static final String PANE_STATIONS = "stations";
    private static final String STATION_EXPORT_WINDOW_RESOURCE_SUFFIX = "gui/layouthuts/layoutstationexport.xml";
    IBuildingView buildingView = null;

    List<ExportGui> potentialExportMap = new ArrayList<>();
 
    /**
     * Scrollinglist of the resources.
     */
    protected ScrollingList exportDisplayList;

    public static String TAG_BUTTON_TAKETRADE = "takeTrade";

    /**
     * Texture of the assign button when it's on.
     */
    private static final String TEXTURE_ASSIGN_ON_NORMAL = "minecolonies:textures/gui/builderhut/builder_button_mini_check.png";

    /**
     * Texture of the assign button when it's on and disabled.
     */
    private static final String TEXTURE_ASSIGN_ON_DISABLED = "minecolonies:textures/gui/builderhut/builder_button_mini_disabled_check.png";

    /**
     * Texture of the assign button when it's off.
     */
    private static final String TEXTURE_ASSIGN_OFF_NORMAL = "minecolonies:textures/gui/builderhut/builder_button_mini.png";

    /**
     * Texture of the assign button when it's off and disabled.
     */
    private static final String TEXTURE_ASSIGN_OFF_DISABLED = "minecolonies:textures/gui/builderhut/builder_button_mini_disabled.png";

    public class ExportGui
    {
        private StationData destinationStation = null;
        private boolean selected = false;
        private ItemStorage itemStorage = null;
        private Integer cost = null;
        private Integer quantity = null;
        private int shipDistance = -1;
        private int routeDistance = -1;
        private int lastShipDay = -1;
        private boolean nsf = false;

        ExportGui(StationData destinationStation, boolean selected, ItemStorage itemStorage, Integer cost, Integer quantity)
        {
            this.destinationStation = destinationStation;
            this.selected = selected;
            this.itemStorage = itemStorage;
            this.cost = cost;
            this.quantity = quantity;
        }

        /**
         * Checks if the export could be picked for trade configuration.
         * 
         * @return true if the destination station is not null and is connected, false otherwise.
         */
        public boolean isEnabled()
        {
            return destinationStation != null && ((StationView) buildingView).stationConnectionStatus(destinationStation) == RouteConnectionStatus.CONNECTED;
        }

        /**
         * Checks if the current export configuration is selected.
         *
         * @return true if the export configuration is selected, false otherwise.
         */
        public boolean isSelected()
        {
            return selected;
        }

        /**
         * Sets whether the export configuration is selected or not.
         * 
         * @param selected true if the export configuration is selected, false otherwise.
         */
        public void setSelected(boolean selected)
        {
            this.selected = selected;
        }

        /**
         * Retrieves the destination station of this export configuration.
         * 
         * @return the destination station of this export configuration.
         */
        public StationData getDestinationStation()
        {
            return destinationStation;
        }

        /**
         * Retrieves the item storage of this export configuration.
         * 
         * @return the item storage of this export configuration.
         */
        public ItemStorage getItemStorage()
        {
            return itemStorage;
        }

        /**
         * Retrieves the cost of this export configuration.
         * 
         * @return the cost of this export configuration.
         */
        public Integer getCost()
        {
            return cost;
        } 

        /**
         * Retrieves the quantity of this export configuration.
         * 
         * @return the quantity of this export configuration.
         */
        public Integer getQuantity()
        {
            return quantity;
        }
    }

    public WindowStationExportModule(IBuildingView buildingView, BuildingStationExportModuleView moduleView)
    {
        super(moduleView, ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, STATION_EXPORT_WINDOW_RESOURCE_SUFFIX));
        this.buildingView = buildingView;

        registerButton(TAG_BUTTON_TAKETRADE, this::takeTradeClicked);

        // MCTradePostMod.LOGGER.info("Configuring exports module window with {} connected stations.", stations.size());


        exportDisplayList = findPaneOfTypeByID(PANE_STATIONS, ScrollingList.class);
    }

    /**
     * Asks the server to mark all stations as dirty. This is necessary because the station window
     * needs to know which stations are available to send resources to, and the station window is opened on the client
     * so we need to communicate to the server which stations we have.
     */
    protected void signalForStationData()
    {       
        new TradeMessage(buildingView, TradeType.QUERY).sendToServer();
    }

    
    /**
     * Called when the window is opened, this updates the list of potential exports based on the connected stations.
     */
    @Override
    public void onOpened()
    {
        super.onOpened();
        signalForStationData();
        updatePotentialExports();
    }

    /**
     * Updates the display for the stations in the gui.
     * 
     * @see {@link ScrollingList.DataProvider}
     */
    protected void updatePotentialExports()
    {
        exportDisplayList.setDataProvider(new ScrollingList.DataProvider()
        {
            @Override
            public int getElementCount()
            {
                refreshExportData();
                return potentialExportMap.size();
            }

            @Override
            public void updateElement(final int index, final Pane rowPane)
            {
                refreshExportData();
                Pane helpPane = findPaneOfTypeByID("tabHelp", Text.class);

                if (potentialExportMap == null || potentialExportMap.isEmpty())
                {

                    helpPane.setVisible(true);
                    exportDisplayList.setVisible(false);
                    return;
                }


                if (index < 0 || index >= potentialExportMap.size())
                {
                    return;
                }

                final ExportGui export = potentialExportMap.get(index);
                final StationData destinationStation = export.getDestinationStation();

                if (destinationStation == null) return;

                helpPane.setVisible(false);
                exportDisplayList.setVisible(true);

                final Box wrapperBox = rowPane.findPaneOfTypeByID("stationx", Box.class);
                wrapperBox.setPosition(wrapperBox.getX(), wrapperBox.getY());
                wrapperBox.setSize(wrapperBox.getParent().getWidth(), wrapperBox.getHeight());

                final Text location = wrapperBox.findPaneOfTypeByID("location", Text.class);

                location.setText(((StationView) buildingView).getEndpointDisplayName(destinationStation));

                /*
                final Text quantity = wrapperBox.findPaneOfTypeByID("quantity", Text.class);
                quantity.setText(Component.literal(export.getQuantity().toString()));
                PaneBuilders.tooltipBuilder().hoverPane(quantity).build().setText(Component.literal("Quantity: " + export.getQuantity().toString()));
                */

                final ItemIcon outputStackDisplay = rowPane.findPaneOfTypeByID("wantedItemStack", ItemIcon.class);
                outputStackDisplay.setVisible(true);
                ItemStack stackDisplay = export.getItemStorage().getItemStack().copy();
                stackDisplay.setCount(export.getQuantity());
                outputStackDisplay.setItem(stackDisplay);

                final ItemIcon costStackDisplay = rowPane.findPaneOfTypeByID("costStack", ItemIcon.class);
                costStackDisplay.setVisible(true);
                ItemStack stack = new ItemStack(NullnessBridge.assumeNonnull(BuildingMarketplace.tradeCurrency()));
                stack.setCount(export.getCost());
                costStackDisplay.setItem(stack);

                final ButtonImage takeTradeButton = rowPane.findPaneOfTypeByID(TAG_BUTTON_TAKETRADE, ButtonImage.class);
                takeTradeButton.setVisible(true);
                takeTradeButton.setImage(export.isSelected() ? ResourceLocation.parse(TEXTURE_ASSIGN_ON_NORMAL) : ResourceLocation.parse(TEXTURE_ASSIGN_OFF_NORMAL));
                takeTradeButton.setImageDisabled(export.isSelected() ? ResourceLocation.parse(TEXTURE_ASSIGN_ON_DISABLED) : ResourceLocation.parse(TEXTURE_ASSIGN_OFF_DISABLED));
                
                if (export.shipDistance >= 0)
                {
                    takeTradeButton.setEnabled(false);  // Can't change the status of a shipment in progress.
                    PaneBuilders.tooltipBuilder().hoverPane(takeTradeButton).build().setText(Component.literal("Cannot alter shipment in progress."));
                }
                else
                {
                    takeTradeButton.setEnabled(export.isEnabled());
                    PaneBuilders.tooltipBuilder().hoverPane(takeTradeButton).build().setText(Component.literal("Toggle exporting this remote need."));
                }

                final Box progressBar = rowPane.findPaneOfTypeByID(GuiUtil.PROGRESS_BAR, Box.class);
                final Text exportSpecificHelp = rowPane.findPaneOfTypeByID("exportSpecificHelp", Text.class);

                if (export.shipDistance >= 0) 
                {
                    progressBar.setVisible(true);
                    exportSpecificHelp.setVisible(false);
                    GuiUtil.drawProgressBar(wrapperBox, progressBar, export.shipDistance, export.routeDistance, 1);
                }
                else
                {
                    progressBar.setVisible(false);
                    exportSpecificHelp.setVisible(true);

                    if (export.isSelected())
                    {

                        exportSpecificHelp.setText(Component.literal("No shipment in progress."));

                        // MCTradePostMod.LOGGER.warn("Ship distance is less than 0: {} Last ship day: {} Current day: {} Insufficient funds: {}", export.shipDistance, export.lastShipDay, buildingView.getColony().getDay(), export.nsf);
                        if (export.lastShipDay == buildingView.getColony().getDay())
                        {
                            exportSpecificHelp.setText(Component.literal("Already shipped today."));
                        } else if (export.nsf)
                        {
                            exportSpecificHelp.setText(Component.literal("Insufficient funds at destination."));
                        }
                    } 
                    else
                    {
                        exportSpecificHelp.setText(Component.literal("Check box to take offer."));
                    }
                }
            }

            /**
             * Updates the list of stations that can be exported to and their associated costs and selection status.
             */
            protected void refreshExportData() 
            {
                if (buildingView == null)
                {
                    MCTradePostMod.LOGGER.warn("Building view is null.");
                    return;
                }

                StationView stationView = (StationView) buildingView;
                Map<DimPos, StationData> stations = stationView.getStations();
                potentialExportMap.clear();

                for (StationData station : stations.values())
                {
                    if (station == null) continue;

                    if (!stationView.shouldAttemptConnection(station))
                    {
                        continue;
                    }
                    
                    if (station.isAdapterEndpoint())
                    {
                        for (TradeEndpointImportOffer offer : stationView.getEndpointOffers(station))
                        {
                            potentialExportMap.add(new ExportGui(station, false, offer.item(), offer.price(), offer.quantity()));
                        }
                    }
                    else
                    {
                        IBuildingView remoteStationView = IColonyManager.getInstance().getBuildingView(station.getDimension(), station.getBuildingPosition());
                        if (remoteStationView != null && remoteStationView.hasModuleView(MCTPBuildingModules.IMPORTS))
                        {
                            List<TradeDefinition> imports = remoteStationView.getModuleView(MCTPBuildingModules.IMPORTS).getImports();
                            for (TradeDefinition importEntry : imports)
                            {
                                potentialExportMap.add(new ExportGui(station, false, importEntry.tradeItem(), importEntry.price(), importEntry.quantity()));
                            }
                        }
                    }
                }

                for (ExportGui exportGui : potentialExportMap)
                {
                    // Selection reflects configured exports, independent of the current route status.
                    // Connectivity only controls whether the player can toggle the row.
                    for (ExportData export : moduleView.getExportList())
                    {
                        Item item = exportGui.getItemStorage().getItem();

                        if (item == null)
                        {
                            continue;
                        }

                        if (export.getDestinationStationData().equals(exportGui.getDestinationStation()) &&
                            export.getTradeItem().getItemStack().is(item) &&
                            exportGui.cost.equals(export.getCost()) &&
                            exportGui.quantity.equals(export.getQuantity()))
                        {
                            exportGui.selected = true;
                            exportGui.shipDistance = export.getShipDistance();
                            exportGui.routeDistance = export.getRouteDistance();
                            exportGui.lastShipDay = export.getLastShipDay();
                            exportGui.nsf = export.isInsufficientFunds();
                            break;
                        }
                    }
                }

                potentialExportMap.sort((first, second) -> Boolean.compare(second.isSelected(), first.isSelected()));
            }

        });
    }

    /**
     * On click select the clicked work order.
     *
     * @param button the clicked button.
     */
    private void takeTradeClicked(@NotNull final Button button)
    {
        final int row = exportDisplayList.getListElementIndexByPane(button);
        ExportGui selectedTrade = potentialExportMap.get(row);
        selectedTrade.setSelected(!selectedTrade.isSelected());

        TradeMessage exportTrade = new TradeMessage(buildingView, 
            selectedTrade.isSelected() ? TradeMessage.TradeAction.ADD : TradeMessage.TradeAction.REMOVE, 
            TradeMessage.TradeType.EXPORT, 
            selectedTrade.getDestinationStation(), 
            selectedTrade.getItemStorage().getItemStack(), 
            selectedTrade.getCost(),
            selectedTrade.getQuantity());

        exportTrade.sendToServer();

        updatePotentialExports();
    }
}
