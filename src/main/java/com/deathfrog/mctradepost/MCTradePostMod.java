package com.deathfrog.mctradepost;

import java.io.IOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.annotation.Nonnull;

import org.slf4j.Logger;

import com.deathfrog.mctradepost.api.advancements.MCTPAdvancementTriggers;
import com.deathfrog.mctradepost.api.entity.AirshipEntity;
import com.deathfrog.mctradepost.api.entity.GhostCartEntity;
import com.deathfrog.mctradepost.api.entity.GhostBoatEntity;
import com.deathfrog.mctradepost.api.entity.WagonEntity;
import com.deathfrog.mctradepost.api.entity.pets.ITradePostPet;
import com.deathfrog.mctradepost.api.entity.pets.PetAxolotl;
import com.deathfrog.mctradepost.api.entity.pets.PetCat;
import com.deathfrog.mctradepost.api.entity.pets.PetTypeRegistry;
import com.deathfrog.mctradepost.api.entity.pets.PetFox;
import com.deathfrog.mctradepost.api.entity.pets.PetDragon;
import com.deathfrog.mctradepost.api.entity.pets.PetParrot;
import com.deathfrog.mctradepost.api.entity.pets.PetPanda;
import com.deathfrog.mctradepost.core.livestock.LivestockManager;
import com.deathfrog.mctradepost.core.livestock.LivestockPacket;
import com.deathfrog.mctradepost.api.entity.pets.PetWolf;
import com.deathfrog.mctradepost.api.items.MCTPModDataComponents;
import com.deathfrog.mctradepost.api.items.datacomponent.DimensionalLinkageRecord;
import com.deathfrog.mctradepost.api.items.datacomponent.NavigationChartRecord;
import com.deathfrog.mctradepost.api.sounds.MCTPModSoundEvents;
import com.deathfrog.mctradepost.api.tileentities.MCTradePostTileEntities;
import com.deathfrog.mctradepost.api.util.ItemValueManager;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.api.util.PetRegistryUtil;
import com.deathfrog.mctradepost.apiimp.initializer.MCTPCraftingSetup;
import com.deathfrog.mctradepost.apiimp.initializer.MCTPInteractionInitializer;
import com.deathfrog.mctradepost.apiimp.initializer.ModBlocksInitializer;
import com.deathfrog.mctradepost.apiimp.initializer.ModBuildingsInitializer;
import com.deathfrog.mctradepost.apiimp.initializer.ModJobsInitializer;
import com.deathfrog.mctradepost.apiimp.initializer.ModModelTypeInitializer;
import com.deathfrog.mctradepost.apiimp.initializer.TileEntityInitializer;
import com.deathfrog.mctradepost.core.ModTags;
import com.deathfrog.mctradepost.core.blocks.AbstractBlockPetWorkingLocation;
import com.deathfrog.mctradepost.core.blocks.BlockCheckerboard;
import com.deathfrog.mctradepost.core.blocks.BlockDistressed;
import com.deathfrog.mctradepost.core.blocks.BlockDredger;
import com.deathfrog.mctradepost.core.blocks.BlockFeeder;
import com.deathfrog.mctradepost.core.blocks.BlockGlazed;
import com.deathfrog.mctradepost.core.blocks.BlockHauler;
import com.deathfrog.mctradepost.core.blocks.BlockLamp;
import com.deathfrog.mctradepost.core.blocks.BlockMixedStone;
import com.deathfrog.mctradepost.core.blocks.BlockMooringBay;
import com.deathfrog.mctradepost.core.blocks.BlockGasifier;
import com.deathfrog.mctradepost.core.fluids.MCTPFluids;
import com.deathfrog.mctradepost.core.blocks.BlockOutpostMarker;
import com.deathfrog.mctradepost.core.blocks.BlockSideSlab;
import com.deathfrog.mctradepost.core.blocks.BlockSideSlabInterleaved;
import com.deathfrog.mctradepost.core.blocks.BlockStackedSlab;
import com.deathfrog.mctradepost.core.blocks.BlockTrough;
import com.deathfrog.mctradepost.core.blocks.BlockTradeDock;
import com.deathfrog.mctradepost.core.blocks.BlockTradeInterchange;
import com.deathfrog.mctradepost.core.blocks.StewpotBlock;
import com.deathfrog.mctradepost.core.blocks.BlockScavenge;
import com.deathfrog.mctradepost.core.blocks.huts.BlockHutMarketplace;
import com.deathfrog.mctradepost.core.blocks.huts.BlockHutPetShop;
import com.deathfrog.mctradepost.core.blocks.huts.BlockHutRecycling;
import com.deathfrog.mctradepost.core.blocks.huts.BlockHutResort;
import com.deathfrog.mctradepost.core.blocks.huts.BlockHutStation;
import com.deathfrog.mctradepost.core.blocks.huts.BlockHutOutpost;
import com.deathfrog.mctradepost.core.blocks.huts.MCTPBaseBlockHut;
import com.deathfrog.mctradepost.core.client.render.AirshipRenderer;
import com.deathfrog.mctradepost.core.client.render.AdvancedClipBoardDecorator;
import com.deathfrog.mctradepost.core.client.render.GhostCartRenderer;
import com.deathfrog.mctradepost.core.client.render.GhostBoatRenderer;
import com.deathfrog.mctradepost.core.client.render.PetDragonRenderer;
import com.deathfrog.mctradepost.core.client.render.WagonRenderer;
import com.deathfrog.mctradepost.core.client.render.souvenir.SouvenirItemExtension;
import com.deathfrog.mctradepost.core.client.render.souvenir.SouvenirLoader;
import com.deathfrog.mctradepost.core.colony.buildings.modules.BuildingStationConnectionModule;
import com.deathfrog.mctradepost.core.colony.buildings.modules.CancelRecyclingMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MCTPBuildingModules;
import com.deathfrog.mctradepost.core.colony.buildings.modules.PetMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ResortGuestMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.StationLinkageMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.StationConnectionAttemptMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.StationWakeEndpointMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.StationRouteDiagnosticMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.StationRouteRefreshMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.StewIngredientMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.ThriftShopMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.MarketplaceSourcingMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.TradeMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.WithdrawMessage;
import com.deathfrog.mctradepost.core.colony.buildings.modules.settings.MCTPSettingsFactory;
import com.deathfrog.mctradepost.core.colony.requestsystem.resolvers.OutpostRequestResolverFactory;
import com.deathfrog.mctradepost.core.colony.requestsystem.resolvers.TrainDeliveryResolverFactory;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingOutpost;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.deathfrog.mctradepost.core.event.ModelRegistryHandler;
import com.deathfrog.mctradepost.core.event.burnout.BurnoutRemedyManager;
import com.deathfrog.mctradepost.core.event.wishingwell.resurrection.BurialEventHandler;
import com.deathfrog.mctradepost.core.recycling.blacklist.RecyclingBlacklistManager;
import com.deathfrog.mctradepost.core.rarefinds.blacklist.RareFindBlacklistManager;
import com.deathfrog.mctradepost.network.RareFindBlacklistSyncPacket;
import com.deathfrog.mctradepost.core.event.wishingwell.ritual.RitualManager;
import com.deathfrog.mctradepost.core.event.wishingwell.ritual.RitualPacket;
import com.deathfrog.mctradepost.core.entity.pets.scavenge.PetForagingJeiSyncPacket;
import com.deathfrog.mctradepost.core.entity.pets.scavenge.FocusedForagingIndex;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DimPos;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.StationData;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.RouteConnectionResult;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.TradeRoute;
import com.deathfrog.mctradepost.core.loot.ModLootModifiers;
import com.deathfrog.mctradepost.core.network.messages.OutpostAssignMessage;
import com.deathfrog.mctradepost.core.placementhandlers.OutpostPlacementHandler;
import com.deathfrog.mctradepost.item.AdvancedClipboardItem;
import com.deathfrog.mctradepost.item.BlockCheckerboardItem;
import com.deathfrog.mctradepost.item.BlockDistressedItem;
import com.deathfrog.mctradepost.item.BlockGlazedItem;
import com.deathfrog.mctradepost.item.BlockSideSlabInterleavedItem;
import com.deathfrog.mctradepost.item.BlockSideSlabItem;
import com.deathfrog.mctradepost.item.BlockStackedSlabItem;
import com.deathfrog.mctradepost.item.CoinItem;
import com.deathfrog.mctradepost.item.CompanionStaffItem;
import com.deathfrog.mctradepost.item.CurrencyExchangeItem;
import com.deathfrog.mctradepost.item.DimensionalLinkageItem;
import com.deathfrog.mctradepost.item.RouteSurveyItem;
import com.deathfrog.mctradepost.item.NavigationChartItem;
import com.deathfrog.mctradepost.item.LiftingGasBucketItem;
import com.deathfrog.mctradepost.item.ImmersionBlenderItem;
import com.deathfrog.mctradepost.item.OutpostClaimMarkerItem;
import com.deathfrog.mctradepost.item.SouvenirItem;
import com.deathfrog.mctradepost.item.ScrapPileItem;
import com.deathfrog.mctradepost.item.SouvenirItem.SouvenirRecord;
import com.deathfrog.mctradepost.item.WishGatheringItem;
import com.deathfrog.mctradepost.item.WishResurrectionItem;
import com.deathfrog.mctradepost.item.WishSowingItem;
import com.deathfrog.mctradepost.network.ConfigurationPacket;
import com.deathfrog.mctradepost.network.ItemValueSyncPacket;
import com.deathfrog.mctradepost.recipe.DeconstructionRecipe;
import com.deathfrog.mctradepost.recipe.PotionShapelessRecipe;
import com.deathfrog.mctradepost.recipe.UniqueTagShapelessRecipe;
import com.deathfrog.mctradepost.recipe.GasifierRecipe;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import com.ldtteam.structurize.placement.handlers.placement.PlacementHandlers;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.eventbus.events.colony.citizens.CitizenBuriedModEvent;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.compatibility.Compatibility;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.util.IItemHandlerCapProvider;
import com.minecolonies.api.util.constant.EquipmentLevelConstants;
import com.minecolonies.core.items.ItemFood;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.AxolotlRenderer;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.FoxRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.ParrotRenderer;
import net.minecraft.client.renderer.entity.PandaRenderer;
import net.minecraft.client.renderer.entity.WolfRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.Panda;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.core.entity.ai.workers.trade.DiagnosticEndpointTicketManager;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.RegisterEvent;
import com.deathfrog.mctradepost.core.entity.CoinEntity;
import com.deathfrog.mctradepost.core.entity.CoinRenderer;

@Mod(MCTradePostMod.MODID)
public class MCTradePostMod
{
    // Define mod id in a common place for everything to reference
    public static final String MODID = "mctradepost";

    // Directly reference a slf4j logger
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final java.util.concurrent.atomic.AtomicBoolean FACTORIES_REGISTERED = new AtomicBoolean(false);

    // Create a Gson instance
    public static final Gson GSON = new GsonBuilder()
        .registerTypeAdapter(ResourceLocation.class, new TypeAdapter<ResourceLocation>() 
        {
            @Override
            public void write(JsonWriter out, ResourceLocation value) throws IOException {
                out.value(value.toString());
            }

            @Override
            public ResourceLocation read(JsonReader in) throws IOException 
            {
                String nextString = in.nextString();

                if (nextString == null) 
                {
                    return null;
                }

                return ResourceLocation.parse(nextString);
            }
        })
        .setPrettyPrinting()
        .create();

    // Create a Deferred Register to hold Blocks which will all be registered under the "mctradepost" namespace
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);

    // Create a Deferred Register to hold Items which will all be registered under the "mctradepost" namespace
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    // Create a Deferred Register for armor materials.
    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
        DeferredRegister.create(NullnessBridge.assumeNonnull(Registries.ARMOR_MATERIAL), MODID);

    // Create a Deferred Register to hold Entities which will all be registered under the "mctradepost" namespace
    @SuppressWarnings("null")
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MCTradePostMod.MODID);
    
    @SuppressWarnings("null")
    public static final DeferredRegister<RecipeType<?>> RECIPES = DeferredRegister.create(BuiltInRegistries.RECIPE_TYPE, MCTradePostMod.MODID);

    @SuppressWarnings("null")
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(BuiltInRegistries.RECIPE_SERIALIZER, MCTradePostMod.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(NullnessBridge.assumeNonnull(Registries.MENU), MCTradePostMod.MODID);
    public static final DeferredHolder<MenuType<?>, MenuType<com.deathfrog.mctradepost.core.inventory.PetWorkingMenu>> PET_WORKING_MENU =
        MENUS.register("pet_working", () -> IMenuTypeExtension.create(com.deathfrog.mctradepost.core.inventory.PetWorkingMenu::new));

    @SuppressWarnings("null")
    public static final DeferredHolder<MenuType<?>, MenuType<com.deathfrog.mctradepost.core.inventory.MooringBayMenu>> MOORING_BAY_MENU =
        MENUS.register("mooring_bay", () -> IMenuTypeExtension.create((id, inv, data) -> {
            BlockPos pos = data.readBlockPos();
            net.minecraft.world.level.block.entity.BlockEntity be = inv.player.level().getBlockEntity(pos);
            if (be instanceof com.deathfrog.mctradepost.core.blocks.blockentity.MooringBayBlockEntity bay)
                return (com.deathfrog.mctradepost.core.inventory.MooringBayMenu) bay.createMenu(id, inv, inv.player);
            throw new IllegalStateException("Missing Mooring Bay at " + pos);
        }));
    
    @SuppressWarnings("null")
    public static final DeferredHolder<MenuType<?>, MenuType<com.deathfrog.mctradepost.core.inventory.GasifierMenu>> GASIFIER_MENU =
        MENUS.register("gasifier", () -> IMenuTypeExtension.create((id, inv, data) -> {
            BlockPos pos = data.readBlockPos();
            net.minecraft.world.level.block.entity.BlockEntity be = inv.player.level().getBlockEntity(pos);
            if (be instanceof com.deathfrog.mctradepost.core.blocks.blockentity.GasifierBlockEntity gasifier)
                return (com.deathfrog.mctradepost.core.inventory.GasifierMenu) gasifier.createMenu(id, inv, inv.player);
            throw new IllegalStateException("Missing Gasifier at " + pos);
        }));

    public static final DeferredHolder<MenuType<?>, MenuType<com.deathfrog.mctradepost.core.inventory.TradeDockMenu>> TRADE_DOCK_MENU =
        MENUS.register(BlockTradeDock.ID, () -> IMenuTypeExtension.create(com.deathfrog.mctradepost.core.inventory.TradeDockMenu::new));

    public static final String CREATIVE_TRADEPOST_TABNAME = "tradepost";

    /*
     * Items (Non-Block)
     */
    public static final DeferredItem<AdvancedClipboardItem> ADVANCED_CLIPBOARD = ITEMS.register("advanced_clipboard",
        () -> new AdvancedClipboardItem(new Item.Properties().stacksTo(1)));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> ICECREAM = ITEMS.register("icecream",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> DAIQUIRI = ITEMS.register("daiquiri",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).usingConvertsTo(Items.GLASS_BOTTLE).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> VEGGIE_JUICE = ITEMS.register("veggie_juice",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> FRUIT_JUICE = ITEMS.register("fruit_juice",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> PROTIEN_SHAKE = ITEMS.register("protien_shake",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> SMETANA = ITEMS.register("smetana",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> DUMPLINGS_AND_CREAM = ITEMS.register("dumplings_and_cream",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(4).saturationModifier(1.1F).build()), 2));
    
    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> BAR_NUTS = ITEMS.register("bar_nuts",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).usingConvertsTo(Items.BOWL).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> COLD_BREW = ITEMS.register("cold_brew",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).usingConvertsTo(Items.GLASS_BOTTLE).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> MYSTIC_TEA = ITEMS.register("mystic_tea",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> VANILLA_MILKSHAKE = ITEMS.register("vanilla_milkshake",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> ENERGY_SHAKE = ITEMS.register("energy_shake",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> PERPETUAL_STEW = ITEMS.register("perpetual_stew",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(6).usingConvertsTo(Items.BOWL).saturationModifier(3.0F).alwaysEdible().build()), 1));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> HEARTY_PERPETUAL_STEW = ITEMS.register("hearty_perpetual_stew",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(9).usingConvertsTo(Items.BOWL).saturationModifier(3.0F).alwaysEdible().build()), 2));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> GOURMET_PERPETUAL_STEW = ITEMS.register("gourmet_perpetual_stew",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(13).usingConvertsTo(Items.BOWL).saturationModifier(3.0F).alwaysEdible().build()), 3));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> CHICKPEA_STROGANOFF = ITEMS.register("chickpea_stroganoff",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(7).saturationModifier(2.0F).build()), 2));

    @SuppressWarnings("null")
    public static final DeferredItem<ItemFood> STIR_FRY = ITEMS.register("stir_fry",
        () -> new ItemFood((new Item.Properties()).food(new FoodProperties.Builder().nutrition(7).saturationModifier(2.0F).build()), 2));

    public static final DeferredItem<Item> COPPER_NUGGET = ITEMS.register("copper_nugget",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> REINFORCED_LEATHER = ITEMS.register("reinforced_leather",
        () -> new Item(new Item.Properties()));

    /**
     * Reinforced leather is intentionally stronger than leather while remaining
     * a level-one MineColonies guard armor. Durability is specified per piece
     * below so the set lasts approximately twice as long as leather.
     */
    @SuppressWarnings("null")
    public static final Holder<ArmorMaterial> REINFORCED_LEATHER_ARMOR_MATERIAL =
        ARMOR_MATERIALS.register("reinforced_leather", () -> new ArmorMaterial(
            Util.make(new EnumMap<>(ArmorItem.Type.class), defense -> {
                defense.put(ArmorItem.Type.BOOTS, 2);
                defense.put(ArmorItem.Type.LEGGINGS, 3);
                defense.put(ArmorItem.Type.CHESTPLATE, 4);
                defense.put(ArmorItem.Type.HELMET, 2);
            }),
            15,
            SoundEvents.ARMOR_EQUIP_LEATHER,
            () -> Ingredient.of(REINFORCED_LEATHER.get()),
            List.of(new ArmorMaterial.Layer(
                ResourceLocation.fromNamespaceAndPath(MODID, "reinforced_leather"),
                "",
                false)),
            0.0F,
            0.0F));

    @SuppressWarnings("null")
    public static final DeferredItem<ArmorItem> REINFORCED_LEATHER_HELMET =
        ITEMS.register("reinforced_leather_helmet",
            () -> new ArmorItem(REINFORCED_LEATHER_ARMOR_MATERIAL, ArmorItem.Type.HELMET,
                new Item.Properties().durability(110)));

    @SuppressWarnings("null")
    public static final DeferredItem<ArmorItem> REINFORCED_LEATHER_CHESTPLATE =
        ITEMS.register("reinforced_leather_chestplate",
            () -> new ArmorItem(REINFORCED_LEATHER_ARMOR_MATERIAL, ArmorItem.Type.CHESTPLATE,
                new Item.Properties().durability(160)));

    @SuppressWarnings("null")
    public static final DeferredItem<ArmorItem> REINFORCED_LEATHER_LEGGINGS =
        ITEMS.register("reinforced_leather_leggings",
            () -> new ArmorItem(REINFORCED_LEATHER_ARMOR_MATERIAL, ArmorItem.Type.LEGGINGS,
                new Item.Properties().durability(150)));

    @SuppressWarnings("null")
    public static final DeferredItem<ArmorItem> REINFORCED_LEATHER_BOOTS =
        ITEMS.register("reinforced_leather_boots",
            () -> new ArmorItem(REINFORCED_LEATHER_ARMOR_MATERIAL, ArmorItem.Type.BOOTS,
                new Item.Properties().durability(130)));

    public static final DeferredItem<Item> NAPKIN = ITEMS.register("napkin",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<ScrapPileItem> SCRAP_PILE = ITEMS.register("scrap_pile",
        () -> new ScrapPileItem(new Item.Properties()));

    public static final DeferredItem<Item> KIBBLE = ITEMS.register("kibble",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> PET_WASTE = ITEMS.register("pet_waste",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> END_MORTAR = ITEMS.register("end_mortar",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> PRISMARINE_MORTAR = ITEMS.register("prismarine_mortar",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> QUARTZ_MORTAR = ITEMS.register("quartz_mortar",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> STEW_SEASONING = ITEMS.register("stew_seasoning",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> WISH_PLENTY = ITEMS.register("wish_plenty",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> WISH_HEALTH = ITEMS.register("wish_health",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> WISH_KNOWLEDGE = ITEMS.register("wish_knowledge",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> WISH_MOON = ITEMS.register("wish_moon",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<WishGatheringItem> WISH_GATHERING_COW = ITEMS.register("wish_gathering_cow",
        () -> new WishGatheringItem(new Item.Properties()));
        
    public static final DeferredItem<WishGatheringItem> WISH_GATHERING_PIG = ITEMS.register("wish_gathering_pig",
        () -> new WishGatheringItem(new Item.Properties()));

    public static final DeferredItem<WishGatheringItem> WISH_GATHERING_CHICKEN = ITEMS.register("wish_gathering_chicken",
        () -> new WishGatheringItem(new Item.Properties()));

    public static final DeferredItem<WishGatheringItem> WISH_GATHERING_SHEEP = ITEMS.register("wish_gathering_sheep",
        () -> new WishGatheringItem(new Item.Properties()));

    public static final DeferredItem<WishGatheringItem> WISH_GATHERING_HORSE = ITEMS.register("wish_gathering_horse",
        () -> new WishGatheringItem(new Item.Properties()));

    public static final DeferredItem<Item> WISH_SHELTER = ITEMS.register("wish_shelter",
        () -> new Item(new Item.Properties()));

    public static final DeferredItem<WishSowingItem> WISH_SOWING = ITEMS.register("wish_sowing",
        () -> new WishSowingItem(new Item.Properties()));

    public static final DeferredItem<WishResurrectionItem> WISH_RESURRECTION = ITEMS.register("wish_resurrection",
        () -> new WishResurrectionItem(new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<ImmersionBlenderItem> IMMERSION_BLENDER = ITEMS.register("immersion_blender",
        () -> new ImmersionBlenderItem(new Item.Properties().durability(100).setNoRepair()));

    @SuppressWarnings("null")
    public static final DeferredItem<CurrencyExchangeItem> CURRENCY_EXCHANGE = ITEMS.register("currency_exchange",
        () -> new CurrencyExchangeItem(new Item.Properties().durability(100).setNoRepair()));

    @SuppressWarnings("null")
    public static final DeferredItem<SouvenirItem> SOUVENIR = ITEMS.register("souvenir",
        () -> new SouvenirItem(new Item.Properties().component(MCTPModDataComponents.SOUVENIR_COMPONENT.get(), new SouvenirRecord("empty", 0))));

    @SuppressWarnings("null")
    public static final DeferredItem<DimensionalLinkageItem> DIMENSIONAL_LINKAGE = ITEMS.register("dimensional_linkage",
        () -> new DimensionalLinkageItem(new Item.Properties().stacksTo(1)
            .component(MCTPModDataComponents.DIMENSIONAL_LINKAGE.get(), DimensionalLinkageRecord.uninitialized())));

    @SuppressWarnings("null")
    public static final DeferredItem<CompanionStaffItem> COMPANION_STAFF = ITEMS.register(CompanionStaffItem.ID,
        () -> new CompanionStaffItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
            
    @SuppressWarnings("null")
    public static final DeferredItem<RouteSurveyItem> ROUTE_SURVEY = ITEMS.register("route_survey",
        () -> new RouteSurveyItem(new Item.Properties().stacksTo(1)));

    @SuppressWarnings("null")
    public static final DeferredItem<NavigationChartItem> NAVIGATION_CHART = ITEMS.register(NavigationChartItem.ID,
        () -> new NavigationChartItem(new Item.Properties().stacksTo(1)
            .component(MCTPModDataComponents.NAVIGATION_CHART.get(), NavigationChartRecord.empty())));
        
    @SuppressWarnings("null")
    public static final DeferredItem<LiftingGasBucketItem> LIFTING_GAS_BUCKET = ITEMS.register("lifting_gas_bucket",
        () -> new LiftingGasBucketItem(new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    
    @SuppressWarnings("null")
    public static final DeferredItem<CoinItem> MCTP_COIN_ITEM = ITEMS.register("mctp_coin", 
        () -> new CoinItem(new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON)));

    @SuppressWarnings("null")
    public static final DeferredItem<CoinItem> MCTP_COIN_GOLD = ITEMS.register("mctp_coin_gold", 
        () -> new CoinItem(new Item.Properties().stacksTo(64).rarity(Rarity.RARE)));

    @SuppressWarnings("null")
    public static final DeferredItem<CoinItem> MCTP_COIN_DIAMOND = ITEMS.register("mctp_coin_diamond", 
        () -> new CoinItem(new Item.Properties().stacksTo(64).rarity(Rarity.EPIC)));

    public static final DeferredItem<OutpostClaimMarkerItem> OUTPOST_CLAIM = ITEMS.register("outpost_claim",
        () -> new OutpostClaimMarkerItem(new Item.Properties()));

    /*
    * ENTITIES 
    */
    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<CoinEntity>> COIN_ENTITY_TYPE = ENTITIES.register("coin_entity",
        () -> EntityType.Builder.<CoinEntity>of(CoinEntity::new, MobCategory.MISC)
            .sized(0.20f, 0.20f)    // Size of the entity (like an ItemEntity)
            .clientTrackingRange(8) // Reasonable for item-like entities
            .updateInterval(10)     // Sync rate
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "coin_entity").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<GhostCartEntity>> GHOST_CART = ENTITIES.register("ghost_cart",
        () -> EntityType.Builder.<GhostCartEntity>of(
            GhostCartEntity::new, MobCategory.MISC)
            .sized(0.98f, 0.7f)          // same hitbox as normal cart
            .clientTrackingRange(128)
            .updateInterval(1)            // send pos every tick
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "ghost_cart").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<GhostBoatEntity>> GHOST_BOAT = ENTITIES.register("ghost_boat",
        () -> EntityType.Builder.<GhostBoatEntity>of(GhostBoatEntity::new, MobCategory.MISC)
            .sized(1.375F, 0.7F).clientTrackingRange(128).updateInterval(1)
            .build(ResourceLocation.fromNamespaceAndPath(MODID, "ghost_boat").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<WagonEntity>> WAGON = ENTITIES.register("wagon",
        () -> EntityType.Builder.<WagonEntity>of(WagonEntity::new, MobCategory.MISC)
            .sized(1.2F, 1.0F).clientTrackingRange(128).updateInterval(1)
            .build(ResourceLocation.fromNamespaceAndPath(MODID, "wagon").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<AirshipEntity>> AIRSHIP = ENTITIES.register("airship",
        () -> EntityType.Builder.<AirshipEntity>of(AirshipEntity::new, MobCategory.MISC)
            .sized(1.875F, 2.6875F).clientTrackingRange(128).updateInterval(1)
            .build(ResourceLocation.fromNamespaceAndPath(MODID, "airship").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<PetWolf>> PET_WOLF = ENTITIES.register("pet_wolf",
        () -> EntityType.Builder.of(PetWolf::new, MobCategory.CREATURE)
            .sized(EntityType.WOLF.getDimensions().width(), EntityType.WOLF.getDimensions().height())
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "pet_wolf").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<PetFox>> PET_FOX = ENTITIES.register("pet_fox",
        () -> EntityType.Builder.of(PetFox::new, MobCategory.CREATURE)
            .sized(EntityType.FOX.getDimensions().width(), EntityType.FOX.getDimensions().height())
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "pet_fox").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<PetAxolotl>> PET_AXOLOTL = ENTITIES.register("pet_axolotl",
        () -> EntityType.Builder.of(PetAxolotl::new, MobCategory.CREATURE)
            .sized(EntityType.AXOLOTL.getDimensions().width(), EntityType.AXOLOTL.getDimensions().height())
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "pet_axolotl").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<PetParrot>> PET_PARROT = ENTITIES.register("pet_parrot",
        () -> EntityType.Builder.of(PetParrot::new, MobCategory.CREATURE)
            .sized(EntityType.PARROT.getDimensions().width(), EntityType.PARROT.getDimensions().height())
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "pet_parrot").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<PetCat>> PET_CAT = ENTITIES.register("pet_cat",
        () -> EntityType.Builder.of(PetCat::new, MobCategory.CREATURE)
            .sized(EntityType.CAT.getDimensions().width(), EntityType.CAT.getDimensions().height())
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "pet_cat").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<PetPanda>> PET_PANDA = ENTITIES.register("pet_panda",
        () -> EntityType.Builder.of(PetPanda::new, MobCategory.CREATURE)
            .sized(0.9f, EntityType.PANDA.getDimensions().height())
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "pet_panda").toString()));

    @SuppressWarnings("null")
    public static final DeferredHolder<EntityType<?>, EntityType<PetDragon>> PET_DRAGON = ENTITIES.register("pet_dragon",
        () -> EntityType.Builder.of(PetDragon::new, MobCategory.CREATURE)
            .sized(0.8F, 1.8F)
            .eyeHeight(1.62F)
            .clientTrackingRange(10)
            .build(ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, "pet_dragon").toString()));

    /*
    * BLOCKS
    */
    public static final DeferredBlock<MCTPBaseBlockHut> blockHutMarketplace = BLOCKS.register(BlockHutMarketplace.HUT_NAME, () -> new BlockHutMarketplace());
    public static final DeferredBlock<MCTPBaseBlockHut> blockHutResort = BLOCKS.register(BlockHutResort.HUT_NAME, () -> new BlockHutResort());
    public static final DeferredBlock<MCTPBaseBlockHut> blockHutRecycling = BLOCKS.register(BlockHutRecycling.HUT_NAME, () -> new BlockHutRecycling());
    public static final DeferredBlock<MCTPBaseBlockHut> blockHutStation = BLOCKS.register(BlockHutStation.HUT_NAME, () -> new BlockHutStation());
    public static final DeferredBlock<MCTPBaseBlockHut> blockHutPetShop = BLOCKS.register(BlockHutPetShop.HUT_NAME, () -> new BlockHutPetShop());
    public static final DeferredBlock<MCTPBaseBlockHut> blockHutOutpost = BLOCKS.register(BlockHutOutpost.HUT_NAME, () -> new BlockHutOutpost());

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockMixedStone> MIXED_STONE = BLOCKS.register(BlockMixedStone.MIXED_STONE_ID, () -> new BlockMixedStone(Properties.of()
            .mapColor(NullnessBridge.assumeNonnull(MapColor.STONE))
            .strength(2.0f, 6.0f)
            .sound(NullnessBridge.assumeNonnull(SoundType.STONE))));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockTradeDock> TRADE_DOCK = BLOCKS.register(BlockTradeDock.ID,
        () -> new BlockTradeDock(Properties.of().mapColor(MapColor.WOOD).strength(2.0F, 3.0F).sound(SoundType.WOOD)));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockTradeInterchange> TRADE_INTERCHANGE = BLOCKS.register(BlockTradeInterchange.ID,
        () -> new BlockTradeInterchange(Properties.of().mapColor(MapColor.STONE).strength(2.0F, 6.0F).sound(SoundType.STONE)));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockMooringBay> MOORING_BAY = BLOCKS.register(BlockMooringBay.ID,
        () -> new BlockMooringBay(Properties.of().mapColor(MapColor.WOOD).strength(2.0F, 3.0F).sound(SoundType.WOOD)));
        
    @SuppressWarnings("null")
    public static final DeferredBlock<BlockGasifier> GASIFIER = BLOCKS.register(BlockGasifier.ID,
        () -> new BlockGasifier(Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL)));
            
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> MIXED_STONE_STAIRS =
        BLOCKS.register(BlockMixedStone.MIXED_STONE_STAIRS_ID,
            () -> new StairBlock(MIXED_STONE.get().defaultBlockState(),  // base block state supplier
                MIXED_STONE.get().properties()                           // reuse base block's properties
            ));

    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> MIXED_STONE_WALL = BLOCKS.register(BlockMixedStone.MIXED_STONE_WALL_ID, () -> new WallBlock(Block.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f, 6.0f)
            .sound(SoundType.STONE)));

    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> MIXED_STONE_SLAB = BLOCKS.register(BlockMixedStone.MIXED_STONE_SLAB_ID, () -> new SlabBlock(Block.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f, 6.0f)
            .sound(SoundType.STONE)));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> MIXED_STONE_BRICK = BLOCKS.register(ModBlocksInitializer.MIXED_STONE_BRICK_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> MIXED_STONE_BRICK_STAIRS = BLOCKS.register(ModBlocksInitializer.MIXED_STONE_BRICK_STAIRS_NAME,
        () -> new StairBlock(MIXED_STONE_BRICK.get().defaultBlockState(), MIXED_STONE_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> MIXED_STONE_BRICK_WALL =
        BLOCKS.register(ModBlocksInitializer.MIXED_STONE_BRICK_WALL_NAME, () -> new WallBlock(MIXED_STONE_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> MIXED_STONE_BRICK_SLAB =
        BLOCKS.register(ModBlocksInitializer.MIXED_STONE_BRICK_SLAB_NAME, () -> new SlabBlock(MIXED_STONE_BRICK.get().properties()));


    public static final DeferredBlock<BlockDistressed> DISTRESSED = BLOCKS.register(BlockDistressed.DISTRESSED_ID, () -> new BlockDistressed());
    public static final DeferredBlock<BlockStackedSlab> STACKED_SLAB = BLOCKS.register(BlockStackedSlab.STACKED_SLAB_ID, () -> new BlockStackedSlab());
    public static final DeferredBlock<BlockSideSlab> SIDE_SLAB = BLOCKS.register(BlockSideSlab.SIDE_SLAB_ID, () -> new BlockSideSlab());
    public static final DeferredBlock<BlockSideSlabInterleaved> SIDE_SLAB_INTERLEAVED = BLOCKS.register(BlockSideSlabInterleaved.SIDE_SLAB_INTERLEAVED_ID, () -> new BlockSideSlabInterleaved());
    public static final DeferredBlock<BlockGlazed> GLAZED = BLOCKS.register(BlockGlazed.GLAZED_ID, () -> new BlockGlazed());
    public static final DeferredBlock<BlockCheckerboard> CHECKERBOARD = BLOCKS.register(BlockCheckerboard.CHECKERBOARD_ID, () -> new BlockCheckerboard());

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> THATCH = BLOCKS.register(ModBlocksInitializer.THATCH_NAME, () -> new Block(Blocks.HAY_BLOCK.properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> THATCH_STAIRS =
        BLOCKS.register(ModBlocksInitializer.THATCH_STAIRS_NAME,
            () -> new StairBlock(THATCH.get().defaultBlockState(),  // base block state supplier
                THATCH.get().properties()                           // reuse base block's properties
            ));

    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> THATCH_WALL = BLOCKS.register(ModBlocksInitializer.THATCH_WALL_NAME, () -> new WallBlock(THATCH.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> THATCH_SLAB = BLOCKS.register(ModBlocksInitializer.THATCH_SLAB_NAME, () -> new SlabBlock(THATCH.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> PLASTER = BLOCKS.register(ModBlocksInitializer.PLASTER_NAME, () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
            .mapColor(MapColor.TERRACOTTA_WHITE)
            .sound(SoundType.BAMBOO_WOOD)));


    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> PLASTER_STAIRS =
        BLOCKS.register(ModBlocksInitializer.PLASTER_STAIRS_NAME,
            () -> new StairBlock(PLASTER.get().defaultBlockState(),
                PLASTER.get().properties()
            ));

    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> PLASTER_WALL = BLOCKS.register(ModBlocksInitializer.PLASTER_WALL_NAME, () -> new WallBlock(PLASTER.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> PLASTER_SLAB = BLOCKS.register(ModBlocksInitializer.PLASTER_SLAB_NAME, () -> new SlabBlock(PLASTER.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> QUARTZ_PLASTER = BLOCKS.register(ModBlocksInitializer.QUARTZ_PLASTER_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> QUARTZ_PLASTER_STAIRS = BLOCKS.register(ModBlocksInitializer.QUARTZ_PLASTER_STAIRS_NAME,
        () -> new StairBlock(QUARTZ_PLASTER.get().defaultBlockState(), QUARTZ_PLASTER.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> QUARTZ_PLASTER_WALL =
        BLOCKS.register(ModBlocksInitializer.QUARTZ_PLASTER_WALL_NAME, () -> new WallBlock(QUARTZ_PLASTER.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> QUARTZ_PLASTER_SLAB =
        BLOCKS.register(ModBlocksInitializer.QUARTZ_PLASTER_SLAB_NAME, () -> new SlabBlock(QUARTZ_PLASTER.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> ROUGH_STONE = BLOCKS.register(ModBlocksInitializer.ROUGH_STONE_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> ROUGH_STONE_STAIRS = BLOCKS.register(ModBlocksInitializer.ROUGH_STONE_STAIRS_NAME,
        () -> new StairBlock(ROUGH_STONE.get().defaultBlockState(), ROUGH_STONE.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> ROUGH_STONE_WALL =
        BLOCKS.register(ModBlocksInitializer.ROUGH_STONE_WALL_NAME, () -> new WallBlock(ROUGH_STONE.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> ROUGH_STONE_SLAB =
        BLOCKS.register(ModBlocksInitializer.ROUGH_STONE_SLAB_NAME, () -> new SlabBlock(ROUGH_STONE.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> ROUGH_BRICK = BLOCKS.register(ModBlocksInitializer.ROUGH_BRICK_NAME, () -> new Block(Block.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(1.5f, 2.0f)
            .sound(SoundType.STONE)));


    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> ROUGH_BRICK_STAIRS =
        BLOCKS.register(ModBlocksInitializer.ROUGH_BRICK_STAIRS_NAME,
            () -> new StairBlock(ROUGH_BRICK.get().defaultBlockState(),  // base block state supplier
                ROUGH_BRICK.get().properties()                           // reuse base block's properties
            ));

    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> ROUGH_BRICK_WALL = BLOCKS.register(ModBlocksInitializer.ROUGH_BRICK_WALL_NAME, () -> new WallBlock(ROUGH_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> ROUGH_BRICK_SLAB = BLOCKS.register(ModBlocksInitializer.ROUGH_BRICK_SLAB_NAME, () -> new SlabBlock(ROUGH_BRICK.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> DIAGONAL_BRICK = BLOCKS.register(ModBlocksInitializer.DIAGONAL_BRICK_NAME, () -> new Block(Block.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(1.5f, 2.0f)
            .sound(SoundType.STONE)));


    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> DIAGONAL_BRICK_STAIRS =
        BLOCKS.register(ModBlocksInitializer.DIAGONAL_BRICK_STAIRS_NAME,
            () -> new StairBlock(DIAGONAL_BRICK.get().defaultBlockState(),  // base block state supplier
                DIAGONAL_BRICK.get().properties()                           // reuse base block's properties
            ));

    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> DIAGONAL_BRICK_WALL = BLOCKS.register(ModBlocksInitializer.DIAGONAL_BRICK_WALL_NAME, () -> new WallBlock(DIAGONAL_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> DIAGONAL_BRICK_SLAB = BLOCKS.register(ModBlocksInitializer.DIAGONAL_BRICK_SLAB_NAME, () -> new SlabBlock(DIAGONAL_BRICK.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MIXED_STONE_ITEM =
        ITEMS.register(BlockMixedStone.MIXED_STONE_ID, () -> new BlockItem(MIXED_STONE.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> TRADE_DOCK_ITEM =
        ITEMS.register(BlockTradeDock.ID, () -> new BlockItem(TRADE_DOCK.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> TRADE_INTERCHANGE_ITEM =
        ITEMS.register(BlockTradeInterchange.ID, () -> new BlockItem(TRADE_INTERCHANGE.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MOORING_BAY_ITEM =
        ITEMS.register(BlockMooringBay.ID, () -> new BlockItem(MOORING_BAY.get(), new Item.Properties()));
        
    @SuppressWarnings("null")
    public static final DeferredItem<Item> GASIFIER_ITEM =
        ITEMS.register(BlockGasifier.ID, () -> new BlockItem(GASIFIER.get(), new Item.Properties()));
    
    @SuppressWarnings("null")
    public static final DeferredItem<Item> MIXED_STONE_STAIRS_ITEM =
        ITEMS.register(BlockMixedStone.MIXED_STONE_STAIRS_ID, () -> new BlockItem(MIXED_STONE_STAIRS.get(), new Item.Properties()));
        
    @SuppressWarnings("null")
    public static final DeferredItem<Item> MIXED_STONE_WALL_ITEM =
        ITEMS.register(BlockMixedStone.MIXED_STONE_WALL_ID, () -> new BlockItem(MIXED_STONE_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MIXED_STONE_SLAB_ITEM =
        ITEMS.register(BlockMixedStone.MIXED_STONE_SLAB_ID, () -> new BlockItem(MIXED_STONE_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MIXED_STONE_BRICK_ITEM =
        ITEMS.register(ModBlocksInitializer.MIXED_STONE_BRICK_NAME, () -> new BlockItem(MIXED_STONE_BRICK.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MIXED_STONE_BRICK_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.MIXED_STONE_BRICK_STAIRS_NAME, () -> new BlockItem(MIXED_STONE_BRICK_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MIXED_STONE_BRICK_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.MIXED_STONE_BRICK_WALL_NAME, () -> new BlockItem(MIXED_STONE_BRICK_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MIXED_STONE_BRICK_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.MIXED_STONE_BRICK_SLAB_NAME, () -> new BlockItem(MIXED_STONE_BRICK_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<BlockDistressedItem> DISTRESSED_ITEM =
        ITEMS.register(BlockDistressed.DISTRESSED_ID, () -> new BlockDistressedItem(DISTRESSED.get(), new BlockDistressedItem.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<BlockStackedSlabItem> STACKED_SLAB_ITEM =
        ITEMS.register(BlockStackedSlab.STACKED_SLAB_ID, () -> new BlockStackedSlabItem(STACKED_SLAB.get(), new BlockStackedSlabItem.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<BlockSideSlabItem> SIDE_SLAB_ITEM =
        ITEMS.register(BlockSideSlab.SIDE_SLAB_ID, () -> new BlockSideSlabItem(SIDE_SLAB.get(), new BlockSideSlabItem.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<BlockSideSlabInterleavedItem> SIDE_SLAB_INTERLEAVED_ITEM =
        ITEMS.register(BlockSideSlabInterleaved.SIDE_SLAB_INTERLEAVED_ID, () -> new BlockSideSlabInterleavedItem(SIDE_SLAB_INTERLEAVED.get(), new BlockSideSlabInterleavedItem.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<BlockGlazedItem> GLAZED_ITEM =
        ITEMS.register(BlockGlazed.GLAZED_ID, () -> new BlockGlazedItem(GLAZED.get(), new BlockItem.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<BlockCheckerboardItem> CHECKERBOARD_ITEM =
        ITEMS.register(BlockCheckerboard.CHECKERBOARD_ID, () -> new BlockCheckerboardItem(CHECKERBOARD.get(), new BlockItem.Properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> ENDETHYST = BLOCKS.register(ModBlocksInitializer.ENDETHYST_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(2.5f, 3.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> ENDETHYST_STAIRS = BLOCKS.register(ModBlocksInitializer.ENDETHYST_STAIRS_NAME,
        () -> new StairBlock(ENDETHYST.get().defaultBlockState(), ENDETHYST.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> ENDETHYST_WALL =
        BLOCKS.register(ModBlocksInitializer.ENDETHYST_WALL_NAME, () -> new WallBlock(ENDETHYST.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> ENDETHYST_SLAB =
        BLOCKS.register(ModBlocksInitializer.ENDETHYST_SLAB_NAME, () -> new SlabBlock(ENDETHYST.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> ENDETHYST_BRICK = BLOCKS.register(ModBlocksInitializer.ENDETHYST_BRICK_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> ENDETHYST_BRICK_STAIRS = BLOCKS.register(ModBlocksInitializer.ENDETHYST_BRICK_STAIRS_NAME,
        () -> new StairBlock(ENDETHYST_BRICK.get().defaultBlockState(), ENDETHYST_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> ENDETHYST_BRICK_WALL =
        BLOCKS.register(ModBlocksInitializer.ENDETHYST_BRICK_WALL_NAME, () -> new WallBlock(ENDETHYST_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> ENDETHYST_BRICK_SLAB =
        BLOCKS.register(ModBlocksInitializer.ENDETHYST_BRICK_SLAB_NAME, () -> new SlabBlock(ENDETHYST_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<Block> ENDMARINE = BLOCKS.register(ModBlocksInitializer.ENDMARINE_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> ENDMARINE_STAIRS = BLOCKS.register(ModBlocksInitializer.ENDMARINE_STAIRS_NAME,
        () -> new StairBlock(ENDMARINE.get().defaultBlockState(), ENDMARINE.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> ENDMARINE_WALL =
        BLOCKS.register(ModBlocksInitializer.ENDMARINE_WALL_NAME, () -> new WallBlock(ENDMARINE.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> ENDMARINE_SLAB =
        BLOCKS.register(ModBlocksInitializer.ENDMARINE_SLAB_NAME, () -> new SlabBlock(ENDMARINE.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> ENDMARINE_BRICK = BLOCKS.register(ModBlocksInitializer.ENDMARINE_BRICK_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> ENDMARINE_BRICK_STAIRS = BLOCKS.register(ModBlocksInitializer.ENDMARINE_BRICK_STAIRS_NAME,
        () -> new StairBlock(ENDMARINE_BRICK.get().defaultBlockState(), ENDMARINE_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> ENDMARINE_BRICK_WALL =
        BLOCKS.register(ModBlocksInitializer.ENDMARINE_BRICK_WALL_NAME, () -> new WallBlock(ENDMARINE_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> ENDMARINE_BRICK_SLAB =
        BLOCKS.register(ModBlocksInitializer.ENDMARINE_BRICK_SLAB_NAME, () -> new SlabBlock(ENDMARINE_BRICK.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> MARINE_LAPIS = BLOCKS.register(ModBlocksInitializer.MARINE_LAPIS_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> MARINE_LAPIS_STAIRS = BLOCKS.register(ModBlocksInitializer.MARINE_LAPIS_STAIRS_NAME,
        () -> new StairBlock(MARINE_LAPIS.get().defaultBlockState(), MARINE_LAPIS.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> MARINE_LAPIS_WALL =
        BLOCKS.register(ModBlocksInitializer.MARINE_LAPIS_WALL_NAME, () -> new WallBlock(MARINE_LAPIS.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> MARINE_LAPIS_SLAB =
        BLOCKS.register(ModBlocksInitializer.MARINE_LAPIS_SLAB_NAME, () -> new SlabBlock(MARINE_LAPIS.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> MARINE_LAPIS_BRICK = BLOCKS.register(ModBlocksInitializer.MARINE_LAPIS_BRICK_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> MARINE_LAPIS_BRICK_STAIRS = BLOCKS.register(ModBlocksInitializer.MARINE_LAPIS_BRICK_STAIRS_NAME,
        () -> new StairBlock(MARINE_LAPIS_BRICK.get().defaultBlockState(), MARINE_LAPIS_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> MARINE_LAPIS_BRICK_WALL =
        BLOCKS.register(ModBlocksInitializer.MARINE_LAPIS_BRICK_WALL_NAME, () -> new WallBlock(MARINE_LAPIS_BRICK.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> MARINE_LAPIS_BRICK_SLAB =
        BLOCKS.register(ModBlocksInitializer.MARINE_LAPIS_BRICK_SLAB_NAME, () -> new SlabBlock(MARINE_LAPIS_BRICK.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> BLOCK_IVY_BRICK =
        BLOCKS.register(ModBlocksInitializer.IVY_BRICK_NAME, () -> new Block(Blocks.VINE.properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> WEATHERED_ROUGH_STONE = BLOCKS.register(ModBlocksInitializer.WEATHERED_ROUGH_STONE_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> WEATHERED_ROUGH_STONE_STAIRS = BLOCKS.register(ModBlocksInitializer.WEATHERED_ROUGH_STONE_STAIRS_NAME,
        () -> new StairBlock(WEATHERED_ROUGH_STONE.get().defaultBlockState(), WEATHERED_ROUGH_STONE.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> WEATHERED_ROUGH_STONE_WALL =
        BLOCKS.register(ModBlocksInitializer.WEATHERED_ROUGH_STONE_WALL_NAME, () -> new WallBlock(WEATHERED_ROUGH_STONE.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> WEATHERED_ROUGH_STONE_SLAB =
        BLOCKS.register(ModBlocksInitializer.WEATHERED_ROUGH_STONE_SLAB_NAME, () -> new SlabBlock(WEATHERED_ROUGH_STONE.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> MARINE_BASALT = BLOCKS.register(ModBlocksInitializer.MARINE_BASALT_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> MARINE_BASALT_STAIRS = BLOCKS.register(ModBlocksInitializer.MARINE_BASALT_STAIRS_NAME,
        () -> new StairBlock(MARINE_BASALT.get().defaultBlockState(), MARINE_BASALT.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> MARINE_BASALT_WALL =
        BLOCKS.register(ModBlocksInitializer.MARINE_BASALT_WALL_NAME, () -> new WallBlock(MARINE_BASALT.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> MARINE_BASALT_SLAB =
        BLOCKS.register(ModBlocksInitializer.MARINE_BASALT_SLAB_NAME, () -> new SlabBlock(MARINE_BASALT.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockTrough> TROUGH =
        BLOCKS.register(ModBlocksInitializer.TROUGH_NAME, () -> new BlockTrough(THATCH.get().properties().lightLevel(state -> 4)));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockScavenge> SCAVENGE =
        BLOCKS.register(ModBlocksInitializer.SCAVENGE_NAME, () -> new BlockScavenge(THATCH.get().properties().lightLevel(state -> 4)));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockDredger> DREDGER =
        BLOCKS.register(ModBlocksInitializer.DREDGER_NAME, () -> new BlockDredger(THATCH.get().properties().lightLevel(state -> 4)));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockFeeder> FEEDER =
        BLOCKS.register(ModBlocksInitializer.FEEDER_NAME, () -> new BlockFeeder(THATCH.get().properties().lightLevel(state -> 4)));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockHauler> HAULER =
        BLOCKS.register(ModBlocksInitializer.HAULER_NAME, () -> new BlockHauler(THATCH.get().properties().noOcclusion().lightLevel(state -> 4)));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> WOVEN_KELP = BLOCKS.register(ModBlocksInitializer.WOVEN_KELP_NAME,
        () -> new Block(Block.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 2.0f).sound(SoundType.STONE)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> WOVEN_KELP_STAIRS = BLOCKS.register(ModBlocksInitializer.WOVEN_KELP_STAIRS_NAME,
        () -> new StairBlock(WOVEN_KELP.get().defaultBlockState(), WOVEN_KELP.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> WOVEN_KELP_WALL =
        BLOCKS.register(ModBlocksInitializer.WOVEN_KELP_WALL_NAME, () -> new WallBlock(WOVEN_KELP.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> WOVEN_KELP_SLAB =
        BLOCKS.register(ModBlocksInitializer.WOVEN_KELP_SLAB_NAME, () -> new SlabBlock(WOVEN_KELP.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<Block> CHITIN = BLOCKS.register(ModBlocksInitializer.CHITIN_NAME,
        () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    @SuppressWarnings("null")
    public static final DeferredBlock<StairBlock> CHITIN_STAIRS = BLOCKS.register(ModBlocksInitializer.CHITIN_STAIRS_NAME,
        () -> new StairBlock(CHITIN.get().defaultBlockState(), CHITIN.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<WallBlock> CHITIN_WALL =
        BLOCKS.register(ModBlocksInitializer.CHITIN_WALL_NAME, () -> new WallBlock(CHITIN.get().properties()));
    @SuppressWarnings("null")
    public static final DeferredBlock<SlabBlock> CHITIN_SLAB =
        BLOCKS.register(ModBlocksInitializer.CHITIN_SLAB_NAME, () -> new SlabBlock(CHITIN.get().properties()));

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockOutpostMarker> BLOCK_OUTPOST_MARKER =
        BLOCKS.register(ModBlocksInitializer.BLOCK_OUTPOST_MARKER_NAME, () -> new BlockOutpostMarker(Blocks.BLACK_BANNER.properties()));
 
    public static final DeferredBlock<StewpotBlock> STEWPOT_FILLED =
        BLOCKS.register(ModBlocksInitializer.STEWPOT_FILLED_NAME,
            () -> new StewpotBlock(BlockBehaviour.Properties.of()
                .strength(2.0F)
                .requiresCorrectToolForDrops()
                .noOcclusion()
            )
        );

    @SuppressWarnings("null")
    public static final DeferredBlock<BlockLamp> BLOCK_LAMP =
        BLOCKS.register(ModBlocksInitializer.LAMP,
            () -> new BlockLamp(
                BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 4.0F)
                    .sound(SoundType.LANTERN)
                    .lightLevel(state -> 15)
                    .noOcclusion()
            )
        );

    /*
    * ITEMS (Block)
    */
    @SuppressWarnings("null")
    public static final DeferredItem<Item> THATCH_ITEM =
        ITEMS.register(ModBlocksInitializer.THATCH_NAME, () -> new BlockItem(THATCH.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> THATCH_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.THATCH_STAIRS_NAME, () -> new BlockItem(THATCH_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> THATCH_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.THATCH_WALL_NAME, () -> new BlockItem(THATCH_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> THATCH_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.THATCH_SLAB_NAME, () -> new BlockItem(THATCH_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> PLASTER_ITEM =
        ITEMS.register(ModBlocksInitializer.PLASTER_NAME, () -> new BlockItem(PLASTER.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> PLASTER_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.PLASTER_STAIRS_NAME, () -> new BlockItem(PLASTER_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> PLASTER_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.PLASTER_WALL_NAME, () -> new BlockItem(PLASTER_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> PLASTER_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.PLASTER_SLAB_NAME, () -> new BlockItem(PLASTER_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> QUARTZ_PLASTER_ITEM =
        ITEMS.register(ModBlocksInitializer.QUARTZ_PLASTER_NAME, () -> new BlockItem(QUARTZ_PLASTER.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> QUARTZ_PLASTER_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.QUARTZ_PLASTER_STAIRS_NAME, () -> new BlockItem(QUARTZ_PLASTER_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> QUARTZ_PLASTER_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.QUARTZ_PLASTER_WALL_NAME, () -> new BlockItem(QUARTZ_PLASTER_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> QUARTZ_PLASTER_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.QUARTZ_PLASTER_SLAB_NAME, () -> new BlockItem(QUARTZ_PLASTER_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ROUGH_STONE_ITEM =
        ITEMS.register(ModBlocksInitializer.ROUGH_STONE_NAME, () -> new BlockItem(ROUGH_STONE.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ROUGH_STONE_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.ROUGH_STONE_STAIRS_NAME, () -> new BlockItem(ROUGH_STONE_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ROUGH_STONE_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.ROUGH_STONE_WALL_NAME, () -> new BlockItem(ROUGH_STONE_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ROUGH_STONE_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.ROUGH_STONE_SLAB_NAME, () -> new BlockItem(ROUGH_STONE_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ROUGH_BRICK_ITEM =
        ITEMS.register(ModBlocksInitializer.ROUGH_BRICK_NAME, () -> new BlockItem(ROUGH_BRICK.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ROUGH_BRICK_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.ROUGH_BRICK_STAIRS_NAME, () -> new BlockItem(ROUGH_BRICK_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ROUGH_BRICK_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.ROUGH_BRICK_WALL_NAME, () -> new BlockItem(ROUGH_BRICK_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ROUGH_BRICK_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.ROUGH_BRICK_SLAB_NAME, () -> new BlockItem(ROUGH_BRICK_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> DIAGONAL_BRICK_ITEM =
        ITEMS.register(ModBlocksInitializer.DIAGONAL_BRICK_NAME, () -> new BlockItem(DIAGONAL_BRICK.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> DIAGONAL_BRICK_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.DIAGONAL_BRICK_STAIRS_NAME, () -> new BlockItem(DIAGONAL_BRICK_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> DIAGONAL_BRICK_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.DIAGONAL_BRICK_WALL_NAME, () -> new BlockItem(DIAGONAL_BRICK_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> DIAGONAL_BRICK_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.DIAGONAL_BRICK_SLAB_NAME, () -> new BlockItem(DIAGONAL_BRICK_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDETHYST_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDETHYST_NAME, () -> new BlockItem(ENDETHYST.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDETHYST_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDETHYST_STAIRS_NAME, () -> new BlockItem(ENDETHYST_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDETHYST_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDETHYST_WALL_NAME, () -> new BlockItem(ENDETHYST_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDETHYST_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDETHYST_SLAB_NAME, () -> new BlockItem(ENDETHYST_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDETHYST_BRICK_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDETHYST_BRICK_NAME, () -> new BlockItem(ENDETHYST_BRICK.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDETHYST_BRICK_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDETHYST_BRICK_STAIRS_NAME, () -> new BlockItem(ENDETHYST_BRICK_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDETHYST_BRICK_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDETHYST_BRICK_WALL_NAME, () -> new BlockItem(ENDETHYST_BRICK_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDETHYST_BRICK_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDETHYST_BRICK_SLAB_NAME, () -> new BlockItem(ENDETHYST_BRICK_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDMARINE_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDMARINE_NAME, () -> new BlockItem(ENDMARINE.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDMARINE_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDMARINE_STAIRS_NAME, () -> new BlockItem(ENDMARINE_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDMARINE_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDMARINE_WALL_NAME, () -> new BlockItem(ENDMARINE_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDMARINE_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDMARINE_SLAB_NAME, () -> new BlockItem(ENDMARINE_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDMARINE_BRICK_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDMARINE_BRICK_NAME, () -> new BlockItem(ENDMARINE_BRICK.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDMARINE_BRICK_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDMARINE_BRICK_STAIRS_NAME, () -> new BlockItem(ENDMARINE_BRICK_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDMARINE_BRICK_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDMARINE_BRICK_WALL_NAME, () -> new BlockItem(ENDMARINE_BRICK_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> ENDMARINE_BRICK_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.ENDMARINE_BRICK_SLAB_NAME, () -> new BlockItem(ENDMARINE_BRICK_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_LAPIS_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_LAPIS_NAME, () -> new BlockItem(MARINE_LAPIS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_LAPIS_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_LAPIS_STAIRS_NAME, () -> new BlockItem(MARINE_LAPIS_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_LAPIS_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_LAPIS_WALL_NAME, () -> new BlockItem(MARINE_LAPIS_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_LAPIS_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_LAPIS_SLAB_NAME, () -> new BlockItem(MARINE_LAPIS_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_LAPIS_BRICK_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_LAPIS_BRICK_NAME, () -> new BlockItem(MARINE_LAPIS_BRICK.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_LAPIS_BRICK_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_LAPIS_BRICK_STAIRS_NAME, () -> new BlockItem(MARINE_LAPIS_BRICK_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_LAPIS_BRICK_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_LAPIS_BRICK_WALL_NAME, () -> new BlockItem(MARINE_LAPIS_BRICK_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_LAPIS_BRICK_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_LAPIS_BRICK_SLAB_NAME, () -> new BlockItem(MARINE_LAPIS_BRICK_SLAB.get(), new Item.Properties()));
		
    @SuppressWarnings("null")
    public static final DeferredItem<Item> IVY_BRICK_ITEM =
        ITEMS.register(ModBlocksInitializer.IVY_BRICK_NAME, () -> new BlockItem(BLOCK_IVY_BRICK.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> WEATHERED_ROUGH_STONE_ITEM =
        ITEMS.register(ModBlocksInitializer.WEATHERED_ROUGH_STONE_NAME, () -> new BlockItem(WEATHERED_ROUGH_STONE.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> WEATHERED_ROUGH_STONE_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.WEATHERED_ROUGH_STONE_STAIRS_NAME, () -> new BlockItem(WEATHERED_ROUGH_STONE_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> WEATHERED_ROUGH_STONE_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.WEATHERED_ROUGH_STONE_WALL_NAME, () -> new BlockItem(WEATHERED_ROUGH_STONE_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> WEATHERED_ROUGH_STONE_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.WEATHERED_ROUGH_STONE_SLAB_NAME, () -> new BlockItem(WEATHERED_ROUGH_STONE_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_BASALT_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_BASALT_NAME, () -> new BlockItem(MARINE_BASALT.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_BASALT_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_BASALT_STAIRS_NAME, () -> new BlockItem(MARINE_BASALT_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_BASALT_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_BASALT_WALL_NAME, () -> new BlockItem(MARINE_BASALT_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> MARINE_BASALT_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.MARINE_BASALT_SLAB_NAME, () -> new BlockItem(MARINE_BASALT_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> TROUGH_ITEM =
        ITEMS.register(ModBlocksInitializer.TROUGH_NAME, () -> new BlockItem(TROUGH.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> SCAVENGE_ITEM =
        ITEMS.register(ModBlocksInitializer.SCAVENGE_NAME, () -> new BlockItem(SCAVENGE.get(), new Item.Properties()));    
    
    @SuppressWarnings("null")
    public static final DeferredItem<Item> DREDGER_ITEM =
        ITEMS.register(ModBlocksInitializer.DREDGER_NAME, () -> new BlockItem(DREDGER.get(), new Item.Properties()));   

    @SuppressWarnings("null")
    public static final DeferredItem<Item> FEEDER_ITEM =
        ITEMS.register(ModBlocksInitializer.FEEDER_NAME, () -> new BlockItem(FEEDER.get(), new Item.Properties()));   

    @SuppressWarnings("null")
    public static final DeferredItem<Item> HAULER_ITEM =
        ITEMS.register(ModBlocksInitializer.HAULER_NAME, () -> new BlockItem(HAULER.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> WOVEN_KELP_ITEM =
        ITEMS.register(ModBlocksInitializer.WOVEN_KELP_NAME, () -> new BlockItem(WOVEN_KELP.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> WOVEN_KELP_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.WOVEN_KELP_STAIRS_NAME, () -> new BlockItem(WOVEN_KELP_STAIRS.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> WOVEN_KELP_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.WOVEN_KELP_WALL_NAME, () -> new BlockItem(WOVEN_KELP_WALL.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> WOVEN_KELP_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.WOVEN_KELP_SLAB_NAME, () -> new BlockItem(WOVEN_KELP_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> CHITIN_ITEM =
        ITEMS.register(ModBlocksInitializer.CHITIN_NAME, () -> new BlockItem(CHITIN.get(), new Item.Properties()));
    @SuppressWarnings("null")
    public static final DeferredItem<Item> CHITIN_STAIRS_ITEM =
        ITEMS.register(ModBlocksInitializer.CHITIN_STAIRS_NAME, () -> new BlockItem(CHITIN_STAIRS.get(), new Item.Properties()));
    @SuppressWarnings("null")
    public static final DeferredItem<Item> CHITIN_WALL_ITEM =
        ITEMS.register(ModBlocksInitializer.CHITIN_WALL_NAME, () -> new BlockItem(CHITIN_WALL.get(), new Item.Properties()));
    @SuppressWarnings("null")
    public static final DeferredItem<Item> CHITIN_SLAB_ITEM =
        ITEMS.register(ModBlocksInitializer.CHITIN_SLAB_NAME, () -> new BlockItem(CHITIN_SLAB.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> STEWPOT_FILLED_ITEM =
        ITEMS.register(ModBlocksInitializer.STEWPOT_FILLED_NAME, () -> new BlockItem(STEWPOT_FILLED.get(), new Item.Properties()));

    @SuppressWarnings("null")
    public static final DeferredItem<Item> BLOCK_LAMP_ITEM =
        ITEMS.register(ModBlocksInitializer.LAMP, () -> new BlockItem(BLOCK_LAMP.get(), new Item.Properties()));
    /*
    * Creative Mode Tabs
    */
    @SuppressWarnings("null")
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // Creates a creative tab that is placed after the combat tab
    @SuppressWarnings("null")
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TRADEPOST_TAB = CREATIVE_MODE_TABS.register(CREATIVE_TRADEPOST_TABNAME, () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup:mctradepost")) //The language key for the title of your CreativeModeTab
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> MCTP_COIN_ITEM.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(MCTP_COIN_ITEM.get());
                output.accept(MCTP_COIN_GOLD.get());
                output.accept(MCTP_COIN_DIAMOND.get());
                output.accept(COMPANION_STAFF.get());
                output.accept(ROUTE_SURVEY.get());
                output.accept(NAVIGATION_CHART.get());
                output.accept(GASIFIER_ITEM.get());
                output.accept(LIFTING_GAS_BUCKET.get());
                output.accept(SCRAP_PILE.get());
                output.accept(KIBBLE.get());
                output.accept(PET_WASTE.get());
            }).build());

    /*
     * RECIPES
     */
    @SuppressWarnings("null")
    public static final DeferredHolder<RecipeType<?>, RecipeType<DeconstructionRecipe>> DECON_RECIPE_TYPE =
        MCTradePostMod.RECIPES.register(
            DeconstructionRecipe.DECON_RECIPE_KEY,
            () -> RecipeType.<DeconstructionRecipe>simple(
                ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, DeconstructionRecipe.DECON_RECIPE_KEY)
            )
        );

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DeconstructionRecipe>> DECON_RECIPE_SERIALIZER =
        MCTradePostMod.RECIPE_SERIALIZERS.register(
            DeconstructionRecipe.DECON_RECIPE_KEY,
            DeconstructionRecipe.Serializer::new
        );

    public static final DeferredHolder<RecipeSerializer<?>, UniqueTagShapelessRecipe.Serializer> UNIQUE_TAG_SHAPELESS_SERIALIZER =
        RECIPE_SERIALIZERS.register(UniqueTagShapelessRecipe.UNIQUE_TAG_SHAPELESS_RECIPE_KEY, UniqueTagShapelessRecipe.Serializer::new);

    public static final DeferredHolder<RecipeSerializer<?>, PotionShapelessRecipe.Serializer> POTION_SHAPELESS_SERIALIZER =
        RECIPE_SERIALIZERS.register(PotionShapelessRecipe.POTION_SHAPELESS_RECIPE_KEY, PotionShapelessRecipe.Serializer::new);

    @SuppressWarnings("null")
    public static final DeferredHolder<RecipeType<?>, RecipeType<GasifierRecipe>> GASIFIER_RECIPE_TYPE =
        RECIPES.register(GasifierRecipe.ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(MODID, GasifierRecipe.ID)));
        
    public static final DeferredHolder<RecipeSerializer<?>, GasifierRecipe.Serializer> GASIFIER_RECIPE_SERIALIZER =
        RECIPE_SERIALIZERS.register(GasifierRecipe.ID, GasifierRecipe.Serializer::new);

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public MCTradePostMod(@Nonnull IEventBus modEventBus, ModContainer modContainer)
    {

        // Register the Deferred Register to the mod event bus so blocks get registered
        BLOCKS.register(modEventBus);

        // Register armor materials before their item instances are constructed.
        ARMOR_MATERIALS.register(modEventBus);

        // Register the Deferred Register to the mod event bus so items get registered
        ITEMS.register(modEventBus);
        MCTPFluids.FLUID_TYPES.register(modEventBus);
        MCTPFluids.FLUIDS.register(modEventBus);
       
        // Register the Deferred Register to the mod event bus so entities get registered
        ENTITIES.register(modEventBus);
        
        // Register the Deferred Register to the mod event bus so tabs get registered
        CREATIVE_MODE_TABS.register(modEventBus);

        // Register custom advancements
        MCTPAdvancementTriggers.DEFERRED_REGISTER.register(modEventBus);

        // Register recipe support
        RECIPES.register(modEventBus);
        RECIPE_SERIALIZERS.register(modEventBus);
        MENUS.register(modEventBus);

        // Register ourselves for server and other game events we are interested in.
        // Note that this is necessary if and only if we want *this* class to respond directly to events.
        // Do not add this line if there are no @SubscribeEvent-annotated functions in this class, like onServerStarting() below.
        NeoForge.EVENT_BUS.register(this);
        // NeoForge.EVENT_BUS.register(RitualReloadListener.class);
        NeoForge.EVENT_BUS.register(BurnoutRemedyManager.class);
        NeoForge.EVENT_BUS.register(RecyclingBlacklistManager.class);
        NeoForge.EVENT_BUS.register(RareFindBlacklistManager.class);

        // Add a listener for the common setup event.
        modEventBus.addListener(this::onCommonSetup);

        // Add a listener for entities joining the world.
        NeoForge.EVENT_BUS.addListener(MCTradePostMod::onEntityJoinWorld);
        NeoForge.EVENT_BUS.addListener(MCTradePostMod::onItemExpire);


        // Add a listener for the completion of the load.
        modEventBus.addListener(this::onLoadComplete);

        // Register our mod's ModConfigSpec so that FML can create and load the config file for us
        MCTPConfig.register(modContainer);
        clientSideInitializations(modContainer);                            // Environment enforcement is handled inside this method.
        
        ModJobsInitializer.DEFERRED_REGISTER.register(modEventBus);        
        TileEntityInitializer.BLOCK_ENTITIES.register(modEventBus);
        // ModBuildingsInitializer.DEFERRED_REGISTER.register(modEventBus);  // NETSYNC: Building registration at this point with static initialization, server load fails due to early access of objects.
        MCTPModSoundEvents.SOUND_EVENTS.register(modEventBus);

        // Register our data components.
        MCTPModDataComponents.REGISTRAR.register(modEventBus);
        
        ModLootModifiers.LOOT_MODIFIERS.register(modEventBus);

        LOGGER.info("MCTradePost mod initialized.");
    }

    /**
     * This method is called on the client side only.
     * It is responsible for setting up the client side configuration screen.
     * The configuration screen is created by registering a IConfigScreenFactory 
     * with the mod container. This factory is used to create the configuration screen
     * for this mod.
     */
    private void clientSideInitializations(ModContainer modContainer) {
        // This will use NeoForge's ConfigurationScreen to display this mod's configs
        if (FMLEnvironment.dist.isClient()) {
            modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);   
        }
    }

    /**
     * This method is called on both the client and server side during the mod's initialization.
     * It is responsible for setting up and initializing any code that needs to be shared between
     * the client and server. This includes things like setting up custom damage sources, 
     * registering capabilities, and setting up custom registry objects.
     */
    private void onCommonSetup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> {
            if (!FACTORIES_REGISTERED.compareAndSet(false, true))
            {
                LOGGER.warn("Skipping duplicate request factory registration (already registered).");
                return;
            }

            PetTypeRegistry.registerBuiltIns();
            LOGGER.info("Registering MCTradePost request factories...");

            StandardFactoryController.getInstance().registerNewFactory(new OutpostRequestResolverFactory());
            StandardFactoryController.getInstance().registerNewFactory(new TrainDeliveryResolverFactory());
            StandardFactoryController.getInstance().registerNewFactory(new MCTPSettingsFactory.SortSettingFactory());

            PlacementHandlers.add(new OutpostPlacementHandler());

            // Keep the improved armor legal for level-one MineColonies guards.
            // Explicit registrations take precedence over MineColonies' automatic
            // defense-based classification.
            Compatibility.registerItemTier(REINFORCED_LEATHER_HELMET.get(), EquipmentLevelConstants.ARMOR_LEVEL_GOLD);
            Compatibility.registerItemTier(REINFORCED_LEATHER_CHESTPLATE.get(), EquipmentLevelConstants.ARMOR_LEVEL_GOLD);
            Compatibility.registerItemTier(REINFORCED_LEATHER_LEGGINGS.get(), EquipmentLevelConstants.ARMOR_LEVEL_GOLD);
            Compatibility.registerItemTier(REINFORCED_LEATHER_BOOTS.get(), EquipmentLevelConstants.ARMOR_LEVEL_GOLD);

            IMinecoloniesAPI.getInstance().getEventBus().subscribe(CitizenBuriedModEvent.class,
                BurialEventHandler::onCitizenBuried);
        });
    }


    /**
     * This method is called on both the client and server side after the mod has finished loading.
     * It is responsible for injecting the sound events from MCTradePost into MineColonies' CITIZEN_SOUND_EVENTS.
     * This is a temporary solution until sounds in MineColonies have the flexibility to look up sound events from other modpacks.
     */
    private void onLoadComplete(final FMLLoadCompleteEvent event) {
        LOGGER.info("MCTradePost onLoadComplete"); 
        MCTradePostMod.LOGGER.info("Injecting sounds."); 
        MCTPModSoundEvents.injectSounds();              // These need to be injected both on client (to play) and server (to register)

        MCTradePostMod.LOGGER.info("Injecting crafting rules.");
        MCTPCraftingSetup.injectCraftingRules();    
        
        MCTradePostMod.LOGGER.info("Injecting interaction handlers.");
        MCTPInteractionInitializer.injectInteractionHandlers();

        MCTradePostMod.LOGGER.info("Injecting building modules.");
        ModBuildingsInitializer.injectBuildingModules();
        com.deathfrog.mctradepost.core.colony.buildings.modules.CitizenIncentiveModule.registerLifecycleHooks();
    }

    @EventBusSubscriber(modid = MCTradePostMod.MODID)
    public class NetworkHandler {

        /**
         * Handles the registration of network payload handlers for the mod.
         * This method is invoked when the RegisterPayloadHandlersEvent is fired,
         * allowing the mod to set up its network communication protocols.
         *
         * @param event The event that provides the registrar for registering payload handlers.
         */
        @SuppressWarnings("null")
        @SubscribeEvent
        public static void onNetworkRegistry(final RegisterPayloadHandlersEvent event) {
            // Sets the current network version
            final PayloadRegistrar registrar = event.registrar("1");      

            // Register the payload handler for the ConfigurationPacket - used to update the client with configurations they need to be aware of.
            registrar.playBidirectional(
                ConfigurationPacket.TYPE,
                ConfigurationPacket.STREAM_CODEC,
                new DirectionalPayloadHandler<>(
                    ConfigurationPacket::handleDataInClientOnMain,
                    ConfigurationPacket::handleDataInServerOnMain
                )
            );   
            
            // Register the payload handler for the ConfigurationPacket - used to update the client with ritual recipes they need to be aware of.
            registrar.playToClient(LivestockPacket.TYPE, LivestockPacket.CODEC, (payload, context) -> payload.apply());

            registrar.playToClient(
                RitualPacket.TYPE,
                RitualPacket.RITUAL_CODEC,
                (payload, ctx) -> payload.handleDataInClientOnMain(ctx)
            );  

            registrar.playToClient(
                ItemValueSyncPacket.TYPE,
                ItemValueSyncPacket.STREAM_CODEC,
                (payload, ctx) -> payload.handleDataInClientOnMain(ctx)
            );

            registrar.playToClient(
                RareFindBlacklistSyncPacket.TYPE,
                RareFindBlacklistSyncPacket.STREAM_CODEC,
                (payload, ctx) -> payload.handleDataInClientOnMain(ctx)
            );

            registrar.playToClient(
                PetForagingJeiSyncPacket.TYPE,
                PetForagingJeiSyncPacket.STREAM_CODEC,
                (payload, ctx) -> payload.handleDataInClientOnMain(ctx)
            );

            registrar.playToClient(
                com.deathfrog.mctradepost.network.TradePathDebugPacket.TYPE,
                com.deathfrog.mctradepost.network.TradePathDebugPacket.STREAM_CODEC,
                (payload, ctx) -> payload.handleDataInClientOnMain(ctx)
            );

            TradeMessage.TYPE.register(registrar);
            WithdrawMessage.TYPE.register(registrar);
            com.deathfrog.mctradepost.core.colony.buildings.modules.CitizenIncentiveMessage.TYPE.register(registrar);
            PetMessage.TYPE.register(registrar);
            CancelRecyclingMessage.TYPE.register(registrar);
            ResortGuestMessage.TYPE.register(registrar);
            StationLinkageMessage.TYPE.register(registrar);
            StationConnectionAttemptMessage.TYPE.register(registrar);
            StationWakeEndpointMessage.TYPE.register(registrar);
            StationRouteDiagnosticMessage.TYPE.register(registrar);
            StationRouteRefreshMessage.TYPE.register(registrar);
            OutpostAssignMessage.TYPE.register(registrar);
            StewIngredientMessage.TYPE.register(registrar);
            ThriftShopMessage.TYPE.register(registrar);
            MarketplaceSourcingMessage.TYPE.register(registrar);

        }

        @EventBusSubscriber(modid = MCTradePostMod.MODID)
        public class ServerLoginHandler {

            @SubscribeEvent
            public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
                if (event.getEntity() instanceof ServerPlayer player) {
                    MCTradePostMod.LOGGER.debug("Synchronizing Trade Post information to new player: {} ", player);
                    ConfigurationPacket.sendPacketsToPlayer(player);
                    RitualPacket.sendPacketsToPlayer(player);
                    ItemValueSyncPacket.sendPacketsToPlayer(player);
                    RareFindBlacklistSyncPacket.sendToPlayer(player);
                    PetForagingJeiSyncPacket.sendPacketsToPlayer(player);
                }
            }

            /**
             * Synchronizes server data on login and after a datapack reload.
             *
             * @param event recipients and server for this synchronization
             */
            @SubscribeEvent
            public static void onDatapackSync(OnDatapackSyncEvent event)
            {
                LivestockManager.sync(event);
                FocusedForagingIndex.rebuild(event.getPlayerList().getServer());
                ServerPlayer localPlayer = event.getPlayer();

                if (localPlayer != null)
                {
                    RitualPacket.sendPacketsToPlayer(localPlayer);
                    ItemValueSyncPacket.sendPacketsToPlayer(localPlayer);
                    RareFindBlacklistSyncPacket.sendToPlayer(localPlayer);
                    PetForagingJeiSyncPacket.sendPacketsToPlayer(localPlayer);
                    return;
                }

                for (ServerPlayer player : event.getPlayerList().getPlayers())
                {
                    RitualPacket.sendPacketsToPlayer(player);
                }
                ItemValueSyncPacket.sendPacketsToAllPlayers(event.getPlayerList().getServer());
                RareFindBlacklistSyncPacket.sendToAllPlayers(event.getPlayerList().getServer());
                PetForagingJeiSyncPacket.sendPacketsToAllPlayers(event.getPlayerList().getServer());
            }
        }   
    }

    /**
     * Handles the event when an entity joins the world. This method checks if the
     * entity is an instance of ITradePostPet and, if so, registers the pet in the
     * global pet registry. This ensures that all trade post pets are tracked for
     * functionality related to the MCTradePost mod.
     *
     * @param event The event that occurs when an entity joins the world. Contains
     *              information about the entity and the level it joins.
     */
    public static void onEntityJoinWorld(EntityJoinLevelEvent event) {
        // MCTradePostMod.LOGGER.info("Entity joining world: {}", event.getEntity());

        if (!(event.getLevel() instanceof ServerLevel)) return;

        if (event.getEntity() instanceof ITradePostPet pet
            && (!(event.getEntity() instanceof PetDragon dragon) || !dragon.isCompanion())) {
            // MCTradePostMod.LOGGER.info("Registering pet: {}", pet);
            try {
                PetRegistryUtil.register(pet);
            } catch (IllegalArgumentException e) {
                MCTradePostMod.LOGGER.error("Error registering pet: {}. Discarding.", pet, e);
                event.getEntity().discard();
            }
        }
    }

    /**
     * Cleans up persistent companion state when a dropped Companion Staff expires naturally.
     *
     * @param event item-expiration event
     */
    @SuppressWarnings("null")
    public static void onItemExpire(ItemExpireEvent event)
    {
        if (event.getEntity().getItem().getItem() instanceof CompanionStaffItem)
        {
            java.util.UUID binding = com.deathfrog.mctradepost.core.entity.pets.companion.CompanionManager
                .bindingId(event.getEntity().getItem());

            if (binding != null)
            {
                com.deathfrog.mctradepost.core.entity.pets.companion.CompanionManager.destroy(event.getEntity(), binding);
            }
        }
    }

    /**
     * Events that can safely take place at world loading.
     * 
     * @param event The level load event.
     */
    @SubscribeEvent
    public void onWorldLoad(LevelEvent.Load event) {

    }

    /**
     * Registers server datapack loaders.
     *
     * @param e reload listener registration event
     */
    @SubscribeEvent
    public void onAddReloadListener(AddReloadListenerEvent e)
    {
        e.addListener(new LivestockManager());
        e.addListener(new ItemValueManager());
    }

    @EventBusSubscriber(modid = MODID)
    public class ModServerEventHandler
    {
        /**
         * Handles the entity attribute creation event for custom entities.
         * This method is responsible for assigning attribute modifiers to entities
         * when they are created. Specifically, it assigns attributes to the PET_WOLF
         * entity type by building the default attribute map for pet entities.
         *
         * @param event The event that triggers the creation of entity attributes.
         */
        @SuppressWarnings("null")
        @SubscribeEvent
        public static void onEntityAttributeCreation(EntityAttributeCreationEvent event) 
        {
            event.put(MCTradePostMod.PET_WOLF.get(), Wolf.createAttributes().build());
            event.put(MCTradePostMod.PET_FOX.get(), Fox.createAttributes().build());
            event.put(MCTradePostMod.PET_AXOLOTL.get(), Axolotl.createAttributes().build());
            event.put(MCTradePostMod.PET_PARROT.get(), Parrot.createAttributes().add(Attributes.ATTACK_DAMAGE, 1.0D).build());
            event.put(MCTradePostMod.PET_CAT.get(), Cat.createAttributes().build());
            event.put(MCTradePostMod.PET_PANDA.get(), Panda.createAttributes().add(Attributes.MOVEMENT_SPEED, 0.25D).build());
            event.put(MCTradePostMod.PET_DRAGON.get(), PetDragon.createAttributes().build());
        }

        /**
         * Registers entities for the mod.
         * This method is invoked when the RegisterEvent is fired for the ENTITY_TYPE registry key.
         * @param event The register event containing the registry to register the entities with.
         */
        @SubscribeEvent
        public static void registerEntities(RegisterEvent event)
        {
            if (event.getRegistryKey().equals(Registries.ENTITY_TYPE))
            {
                MCTradePostMod.LOGGER.info("Placeholder: Registering entities");
            }
        }

        @SuppressWarnings("null")
        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void registerCaps(final RegisterCapabilitiesEvent event)
        {
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MCTradePostTileEntities.MOORING_BAY.get(), (be, side) -> be);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MCTradePostTileEntities.GASIFIER.get(), (be, side) -> be);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MCTradePostTileEntities.GASIFIER.get(), (be, side) -> new InvWrapper(be));
            event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                MCTradePostTileEntities.PET_WORK_LOCATION.get(),
                (petWorkingBlockEntity, side) -> new InvWrapper(petWorkingBlockEntity));

            registerBuildingItemHandlerCap(event, MCTradePostTileEntities.BUILDING.get());
            registerBuildingItemHandlerCap(event, MCTradePostTileEntities.MARKETPLACE.get());
            registerBuildingItemHandlerCap(event, MCTradePostTileEntities.RESORT.get());
            registerBuildingItemHandlerCap(event, MCTradePostTileEntities.RECYCLING.get());
            registerBuildingItemHandlerCap(event, MCTradePostTileEntities.STATION.get());
            registerBuildingItemHandlerCap(event, MCTradePostTileEntities.PET_SHOP.get());
            registerBuildingItemHandlerCap(event, MCTradePostTileEntities.OUTPOST.get());
        }

        @SuppressWarnings("null")
        private static void registerBuildingItemHandlerCap(
            final RegisterCapabilitiesEvent event,
            final net.minecraft.world.level.block.entity.BlockEntityType<? extends IItemHandlerCapProvider> blockEntityType)
        {
            event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                blockEntityType,
                IItemHandlerCapProvider::getItemHandlerCap);
        }
    }

    @EventBusSubscriber(modid = MODID)
    public class GameplayServerEventHandler
    {
        /**
         * Handles the BlockEvent.EntityPlaceEvent.
         * This event is fired by the EntityPlaceEvent class when a block is placed by an entity.
         * Specifically, it is fired when a player places a block.
         * This method is responsible for registering the placed block as a work location for pets in the colony.
         * @param event The event that is fired when an entity places a block.
         */
        @SubscribeEvent
        public static void onBlockPlaced(final BlockEvent.EntityPlaceEvent event) {
            if (!(event.getEntity() instanceof Player)) return;
            if (!(event.getLevel() instanceof ServerLevel level)) return;

            BlockState state = event.getPlacedBlock();
            if (!(state.getBlock() instanceof AbstractBlockPetWorkingLocation)) return;

            BlockPos pos = event.getPos();
            IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
            if (colony != null) {
                PetRegistryUtil.registerWorkLocation(colony, pos);
                MCTradePostMod.LOGGER.info("Registered Work Location block at {} for colony {}", pos, colony.getID());
            }
        }

        /**
         * Called when a block is broken in the world.
         * If the broken block is a Work Location block, this will unregister the BlockPos
         * as a valid work location for a pet in the colony at that BlockPos.
         * @param event The event containing the broken block and its BlockPos.
         */
        /**
         * Handles server-side block break cleanup for pet work locations and cached station route invalidation.
         *
         * @param event block break event
         */
        @SuppressWarnings("null")
        @SubscribeEvent
        public static void onBlockBroken(final BlockEvent.BreakEvent event) {
            if (!(event.getLevel() instanceof ServerLevel level)) return;

            BlockState state = event.getState();
            BlockPos pos = event.getPos();
            if (state.getBlock() instanceof AbstractBlockPetWorkingLocation)
            {
                IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
                if (colony != null) {
                    PetRegistryUtil.unregisterWorkLocation(colony, pos);
                    MCTradePostMod.LOGGER.info("Unregistered Work Location block at {} for colony {}", pos, colony.getID());
                }
            }

            if (state.getBlock() instanceof BaseRailBlock ||
                state.is(NullnessBridge.assumeNonnull(ModTags.BLOCKS.TRACK_TAG)) ||
                state.is(NullnessBridge.assumeNonnull(ModTags.BLOCKS.TRADE_ROADS_TAG)) ||
                state.is(TRADE_DOCK.get()) || state.is(TRADE_INTERCHANGE.get()) || state.is(MOORING_BAY.get()))
            {
                invalidateTrackCachesForBrokenTrack(level, pos);
            }
        }

        /**
         * Marks cached station/outpost routes disconnected when they contain a broken track.
         * <p>
         * This deliberately avoids path recomputation during the block event; normal station validation will discover replacement
         * routes later if an alternate path exists.
         *
         * @param level level where the track was broken
         * @param pos broken track position
         */
        private static void invalidateTrackCachesForBrokenTrack(final ServerLevel level, final BlockPos pos)
        {
            int invalidatedRoutes = 0;
            int affectedLinkages = 0;

            for (IColony colony : IColonyManager.getInstance().getAllColonies())
            {
                for (IBuilding building : colony.getServerBuildingManager().getBuildings().values())
                {
                    if (building instanceof BuildingStation station)
                    {
                        int invalidatedStationRoutes = invalidateCachedRoutes(station.getConnectionResults(), level, pos);
                        int affectedStationLinkages = dirtyBrokenEndpointLinkages(station, level, pos);
                        if (invalidatedStationRoutes > 0 || affectedStationLinkages > 0)
                        {
                            station.markTradesDirty();
                        }
                        invalidatedRoutes += invalidatedStationRoutes;
                        affectedLinkages += affectedStationLinkages;
                    }
                    else if (building instanceof BuildingOutpost outpost)
                    {
                        int invalidatedOutpostRoutes = invalidateCachedRoutes(outpost.getConnectionResults(), level, pos);
                        if (invalidatedOutpostRoutes > 0)
                        {
                            invalidatedRoutes += invalidatedOutpostRoutes;
                            outpost.markTradesDirty();
                        }
                    }
                }
            }

            if (invalidatedRoutes > 0 || affectedLinkages > 0)
            {
                MCTradePostMod.LOGGER.info("Broken track at {} in {} invalidated {} cached route(s) and affected {} dimensional linkage(s).",
                    pos.toShortString(), level.dimension().location(), invalidatedRoutes, affectedLinkages);
            }
        }

        /**
         * Marks every cached connection result containing the supplied position as disconnected.
         *
         * @param results cached route results to inspect
         * @param level level where the track was broken
         * @param pos broken track position
         * @return number of route results invalidated
         */
        private static int invalidateCachedRoutes(final Map<StationData, RouteConnectionResult> results, final ServerLevel level, final BlockPos pos)
        {
            int invalidated = 0;
            for (RouteConnectionResult result : results.values())
            {
                if (result == null || !result.connected || !routeContains(result, level, pos))
                {
                    continue;
                }

                result.setConnected(false);
                result.lastChecked = level.getGameTime();
                invalidated++;
            }
            return invalidated;
        }

        /**
         * Tests whether a cached connection result contains a position in the supplied dimension.
         *
         * @param result cached route result
         * @param level level to match against route segment dimensions
         * @param pos position to search for
         * @return true when the route includes the position in the same dimension
         */
        private static boolean routeContains(final RouteConnectionResult result, final ServerLevel level, final BlockPos pos)
        {
            TradeRoute route = result.getRoute();
            if (route != null)
            {
                for (TradeRoute.Segment segment : route.segments())
                {
                    if (segment.dimension().equals(level.dimension()) && segment.path() != null && segment.path().contains(pos))
                    {
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * Marks a station linkage module dirty when a broken track is one of its recorded endpoints.
         *
         * @param station station whose installed linkages should be checked
         * @param level level where the track was broken
         * @param pos broken track position
         * @return number of installed linkage endpoints affected
         */
        private static int dirtyBrokenEndpointLinkages(final BuildingStation station, final ServerLevel level, final BlockPos pos)
        {
            BuildingStationConnectionModule module = station.getModule(MCTPBuildingModules.STATION_CONNECTION);
            if (module == null)
            {
                return 0;
            }

            int affected = 0;
            for (ItemStack stack : module.getDimensionalLinkages())
            {
                DimensionalLinkageRecord record = DimensionalLinkageItem.linkageRecord(stack);
                if (isEndpoint(record.overworldEndpoint().orElse(null), level, pos) ||
                    isEndpoint(record.netherEndpoint().orElse(null), level, pos))
                {
                    affected++;
                }
            }

            if (affected > 0)
            {
                module.markDirty();
            }
            return affected;
        }

        /**
         * Tests whether a dimensional endpoint matches a level and block position.
         *
         * @param endpoint endpoint to test
         * @param level level to match
         * @param pos position to match
         * @return true when endpoint dimension and position match
         */
        private static boolean isEndpoint(final DimPos endpoint, final ServerLevel level, final BlockPos pos)
        {
            return endpoint != null && endpoint.dimension().equals(level.dimension()) && endpoint.pos().equals(pos);
        }

        @SubscribeEvent
        public static void onServerStarting(ServerStartingEvent event) {
            MCTradePostMod.LOGGER.info("Server starting.");
        }

        @SubscribeEvent
        public static void onServerStarted(ServerStartedEvent event)
        {   
            MCTradePostMod.LOGGER.info("Server started.");
        }

        /**
         * Releases expired diagnostic endpoint tickets after each server tick.
         *
         * @param event server post-tick event
         */
        @SubscribeEvent
        public static void onServerPostTick(ServerTickEvent.Post event)
        {
            DiagnosticEndpointTicketManager.tick(event.getServer());
        }

        /**
         * Releases all diagnostic endpoint tickets while server levels are still available.
         *
         * @param event server stopping event
         */
        @SubscribeEvent
        public static void onServerStopping(ServerStoppingEvent event)
        {
            DiagnosticEndpointTicketManager.clear(event.getServer());
        }

        /**
         * Drops live adapter registrations after the server stops.
         *
         * @param event server lifecycle event
         */
        @SubscribeEvent
        public static void onServerStopped(ServerStoppedEvent event)
        {
            TradeEndpointRegistry.clear(event.getServer());
        }

    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    public static class ClientModEvents
    {

        // Add items to their creative tabs.
        @SuppressWarnings("null")
        @OnlyIn(Dist.CLIENT)
        @SubscribeEvent
        private static void addCreative(BuildCreativeModeTabContentsEvent event)
        {

            if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
                // No-op placeholde for future use.
            }

            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                // No-op placeholder for future use.
            }

            TRADEPOST_TAB.unwrapKey().ifPresent(key -> {
                if (event.getTabKey().equals(key)) {
                    event.accept(MCTradePostMod.blockHutMarketplace.get());
                    event.accept(MCTradePostMod.blockHutResort.get());
                    event.accept(MCTradePostMod.blockHutRecycling.get());
                    event.accept(MCTradePostMod.blockHutStation.get());
                    event.accept(MCTradePostMod.blockHutPetShop.get());
                    event.accept(MCTradePostMod.blockHutOutpost.get());
                    event.accept(MCTradePostMod.TRADE_DOCK.get());
                    event.accept(MCTradePostMod.TRADE_INTERCHANGE.get());
                    event.accept(MCTradePostMod.MOORING_BAY.get());
                    event.accept(MCTradePostMod.ADVANCED_CLIPBOARD.get());
                    event.accept(MCTradePostMod.ICECREAM.get());
                    event.accept(MCTradePostMod.DAIQUIRI.get());
                    event.accept(MCTradePostMod.IMMERSION_BLENDER.get());
                    event.accept(MCTradePostMod.CURRENCY_EXCHANGE.get());
                    event.accept(MCTradePostMod.DIMENSIONAL_LINKAGE.get());
                    event.accept(MCTradePostMod.VEGGIE_JUICE.get());
                    event.accept(MCTradePostMod.FRUIT_JUICE.get());
                    event.accept(MCTradePostMod.PROTIEN_SHAKE.get());
                    event.accept(MCTradePostMod.SMETANA.get());
                    event.accept(MCTradePostMod.DUMPLINGS_AND_CREAM.get());
                    event.accept(MCTradePostMod.ENERGY_SHAKE.get());
                    event.accept(MCTradePostMod.VANILLA_MILKSHAKE.get());
                    event.accept(MCTradePostMod.BAR_NUTS.get());
                    event.accept(MCTradePostMod.PERPETUAL_STEW.get());
                    event.accept(MCTradePostMod.HEARTY_PERPETUAL_STEW.get());
                    event.accept(MCTradePostMod.GOURMET_PERPETUAL_STEW.get());
                    event.accept(MCTradePostMod.CHICKPEA_STROGANOFF.get());
                    event.accept(MCTradePostMod.STIR_FRY.get());
                    event.accept(MCTradePostMod.COLD_BREW.get());
                    event.accept(MCTradePostMod.MYSTIC_TEA.get());
                    event.accept(MCTradePostMod.NAPKIN.get());
                    event.accept(MCTradePostMod.REINFORCED_LEATHER.get());
                    event.accept(MCTradePostMod.REINFORCED_LEATHER_HELMET.get());
                    event.accept(MCTradePostMod.REINFORCED_LEATHER_CHESTPLATE.get());
                    event.accept(MCTradePostMod.REINFORCED_LEATHER_LEGGINGS.get());
                    event.accept(MCTradePostMod.REINFORCED_LEATHER_BOOTS.get());
                    event.accept(MCTradePostMod.END_MORTAR.get());
                    event.accept(MCTradePostMod.PRISMARINE_MORTAR.get());
                    event.accept(MCTradePostMod.QUARTZ_MORTAR.get());
                    event.accept(MCTradePostMod.STEW_SEASONING.get());
                    event.accept(MCTradePostMod.MIXED_STONE.get());
                    event.accept(MCTradePostMod.MIXED_STONE_STAIRS.get());
                    event.accept(MCTradePostMod.MIXED_STONE_WALL.get());
                    event.accept(MCTradePostMod.MIXED_STONE_SLAB.get());
                    event.accept(MCTradePostMod.MIXED_STONE_BRICK.get());
                    event.accept(MCTradePostMod.MIXED_STONE_BRICK_STAIRS.get());
                    event.accept(MCTradePostMod.MIXED_STONE_BRICK_WALL.get());
                    event.accept(MCTradePostMod.MIXED_STONE_BRICK_SLAB.get());		
                    event.accept(MCTradePostMod.THATCH.get());
                    event.accept(MCTradePostMod.THATCH_STAIRS.get());
                    event.accept(MCTradePostMod.THATCH_WALL.get());
                    event.accept(MCTradePostMod.THATCH_SLAB.get());
                    event.accept(MCTradePostMod.PLASTER.get());
                    event.accept(MCTradePostMod.PLASTER_STAIRS.get());
                    event.accept(MCTradePostMod.PLASTER_WALL.get());
                    event.accept(MCTradePostMod.PLASTER_SLAB.get());
                    event.accept(MCTradePostMod.QUARTZ_PLASTER.get());
                    event.accept(MCTradePostMod.QUARTZ_PLASTER_STAIRS.get());
                    event.accept(MCTradePostMod.QUARTZ_PLASTER_WALL.get());
                    event.accept(MCTradePostMod.QUARTZ_PLASTER_SLAB.get());	
                    event.accept(MCTradePostMod.ROUGH_STONE.get());
                    event.accept(MCTradePostMod.ROUGH_STONE_STAIRS.get());
                    event.accept(MCTradePostMod.ROUGH_STONE_WALL.get());
                    event.accept(MCTradePostMod.ROUGH_STONE_SLAB.get());
                    event.accept(MCTradePostMod.ROUGH_BRICK.get());
                    event.accept(MCTradePostMod.ROUGH_BRICK_STAIRS.get());
                    event.accept(MCTradePostMod.ROUGH_BRICK_WALL.get());
                    event.accept(MCTradePostMod.ROUGH_BRICK_SLAB.get());
                    event.accept(MCTradePostMod.DIAGONAL_BRICK.get());
                    event.accept(MCTradePostMod.DIAGONAL_BRICK_STAIRS.get());
                    event.accept(MCTradePostMod.DIAGONAL_BRICK_WALL.get());
                    event.accept(MCTradePostMod.DIAGONAL_BRICK_SLAB.get());
                    event.accept(MCTradePostMod.ENDETHYST.get());
                    event.accept(MCTradePostMod.ENDETHYST_STAIRS.get());
                    event.accept(MCTradePostMod.ENDETHYST_WALL.get());
                    event.accept(MCTradePostMod.ENDETHYST_SLAB.get());
                    event.accept(MCTradePostMod.ENDETHYST_BRICK.get());
                    event.accept(MCTradePostMod.ENDETHYST_BRICK_STAIRS.get());
                    event.accept(MCTradePostMod.ENDETHYST_BRICK_WALL.get());
                    event.accept(MCTradePostMod.ENDETHYST_BRICK_SLAB.get());	
                    event.accept(MCTradePostMod.ENDMARINE.get());
                    event.accept(MCTradePostMod.ENDMARINE_STAIRS.get());
                    event.accept(MCTradePostMod.ENDMARINE_WALL.get());
                    event.accept(MCTradePostMod.ENDMARINE_SLAB.get());
                    event.accept(MCTradePostMod.ENDMARINE_BRICK.get());
                    event.accept(MCTradePostMod.ENDMARINE_BRICK_STAIRS.get());
                    event.accept(MCTradePostMod.ENDMARINE_BRICK_WALL.get());
                    event.accept(MCTradePostMod.ENDMARINE_BRICK_SLAB.get());
                    event.accept(MCTradePostMod.MARINE_LAPIS.get());
                    event.accept(MCTradePostMod.MARINE_LAPIS_STAIRS.get());
                    event.accept(MCTradePostMod.MARINE_LAPIS_WALL.get());
                    event.accept(MCTradePostMod.MARINE_LAPIS_SLAB.get());
                    event.accept(MCTradePostMod.MARINE_LAPIS_BRICK.get());
                    event.accept(MCTradePostMod.MARINE_LAPIS_BRICK_STAIRS.get());
                    event.accept(MCTradePostMod.MARINE_LAPIS_BRICK_WALL.get());
                    event.accept(MCTradePostMod.MARINE_LAPIS_BRICK_SLAB.get());
                    event.accept(MCTradePostMod.BLOCK_IVY_BRICK.get());
                    event.accept(MCTradePostMod.WEATHERED_ROUGH_STONE.get());
                    event.accept(MCTradePostMod.WEATHERED_ROUGH_STONE_STAIRS.get());
                    event.accept(MCTradePostMod.WEATHERED_ROUGH_STONE_WALL.get());
                    event.accept(MCTradePostMod.WEATHERED_ROUGH_STONE_SLAB.get());	
                    event.accept(MCTradePostMod.MARINE_BASALT.get());
                    event.accept(MCTradePostMod.MARINE_BASALT_STAIRS.get());
                    event.accept(MCTradePostMod.MARINE_BASALT_WALL.get());
                    event.accept(MCTradePostMod.MARINE_BASALT_SLAB.get());	
                    event.accept(MCTradePostMod.TROUGH.get());
                    event.accept(MCTradePostMod.SCAVENGE.get());
                    event.accept(MCTradePostMod.FEEDER.get());
                    event.accept(MCTradePostMod.DREDGER.get());
                    event.accept(MCTradePostMod.HAULER.get());
                    event.accept(MCTradePostMod.WOVEN_KELP.get());
                    event.accept(MCTradePostMod.WOVEN_KELP_STAIRS.get());
                    event.accept(MCTradePostMod.WOVEN_KELP_WALL.get());
                    event.accept(MCTradePostMod.WOVEN_KELP_SLAB.get());
                    event.accept(MCTradePostMod.CHITIN.get());
                    event.accept(MCTradePostMod.CHITIN_STAIRS.get());
                    event.accept(MCTradePostMod.CHITIN_WALL.get());
                    event.accept(MCTradePostMod.CHITIN_SLAB.get());
                    event.accept(MCTradePostMod.WISH_PLENTY.get());
                    event.accept(MCTradePostMod.WISH_HEALTH.get());
                    event.accept(MCTradePostMod.WISH_KNOWLEDGE.get());
                    event.accept(MCTradePostMod.WISH_MOON.get());
                    event.accept(MCTradePostMod.WISH_GATHERING_COW.get());
                    event.accept(MCTradePostMod.WISH_GATHERING_PIG.get());
                    event.accept(MCTradePostMod.WISH_GATHERING_CHICKEN.get());
                    event.accept(MCTradePostMod.WISH_GATHERING_SHEEP.get());
                    event.accept(MCTradePostMod.WISH_GATHERING_HORSE.get());
                    event.accept(MCTradePostMod.WISH_SHELTER.get());
                    event.accept(MCTradePostMod.WISH_SOWING.get());
                    event.accept(MCTradePostMod.WISH_RESURRECTION.get());
                    event.accept(MCTradePostMod.OUTPOST_CLAIM.get());
                    event.accept(MCTradePostMod.STEWPOT_FILLED.get());
                    event.accept(MCTradePostMod.BLOCK_LAMP.get());
                    event.accept(MCTradePostMod.COPPER_NUGGET.get());
                }
            });

        }

        @OnlyIn(Dist.CLIENT)
        @SubscribeEvent
        public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event)
        {
            // Register the layer definitions
            MCTradePostMod.LOGGER.info("Registering model definitions.");
            ModelRegistryHandler.registerModels(event);
        }

        @SuppressWarnings("null")
        @OnlyIn(Dist.CLIENT)
        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(MCTradePostMod.COIN_ENTITY_TYPE.get(), CoinRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.GHOST_CART.get(), GhostCartRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.GHOST_BOAT.get(), GhostBoatRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.WAGON.get(), WagonRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.AIRSHIP.get(), AirshipRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.PET_WOLF.get(), WolfRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.PET_FOX.get(), FoxRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.PET_AXOLOTL.get(), AxolotlRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.PET_PARROT.get(), ParrotRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.PET_CAT.get(), CatRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.PET_PANDA.get(), PandaRenderer::new);
            event.registerEntityRenderer(MCTradePostMod.PET_DRAGON.get(), PetDragonRenderer::new);
        }

        /**
         * Handles the addition of custom layers to entity renderers.
         * This method is called on the client side when the AddLayers event is fired.
         * It initializes a context with various rendering components and
         * invokes the model type initializer to set up custom entity models.
         *
         * @param event The event providing access to entity models for registering custom layers.
         */
        @OnlyIn(Dist.CLIENT)
        @SubscribeEvent
        public static void onAddLayers(EntityRenderersEvent.AddLayers event) 
        {
            LOGGER.info("Handling model initialization");
            EntityModelSet modelSet = event.getEntityModels();
            
            // Build a lightweight fake context using what's available
            EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
            ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
            BlockRenderDispatcher blockRenderer = Minecraft.getInstance().getBlockRenderer();
            ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();
            Font font = Minecraft.getInstance().font;
            ItemInHandRenderer itemInHandRenderer = Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer();

            @SuppressWarnings("null")
            Context context = new EntityRendererProvider.Context(
                dispatcher,
                itemRenderer,
                blockRenderer,
                itemInHandRenderer, 
                resourceManager,
                modelSet,
                font
            );

            ModModelTypeInitializer.init(context);
        }

        /**
         * Registers item decorations for the mod.
         * This method is invoked when the RegisterEvent is fired for the ITEM_DECORATIONS registry key.
         * @param event The register event containing the registry to register the item decorations with.
         */
        @SuppressWarnings("null")
        @OnlyIn(Dist.CLIENT)
        @SubscribeEvent
        public static void onRegisterItemDecorations(final RegisterItemDecorationsEvent event)
        {
            LOGGER.info("Registering item decorations");
            event.register(MCTradePostMod.ADVANCED_CLIPBOARD, new AdvancedClipBoardDecorator());
        }      
            
        /**
         * Registers blocks for the mod.
         * This method is invoked when the RegisterEvent is fired for the BLOCK registry key.
         * @param event The register event containing the registry to register the blocks with.
         */
        @SubscribeEvent
        public static void registerBlocks(RegisterEvent event)
        {
            if (event.getRegistryKey().equals(Registries.BLOCK))
            {
                LOGGER.info("Placeholder: Registering blocks");
            }
        }

        /**
         * Registers the custom item renderer for the souvenir item.
         * The custom renderer is responsible for rendering the souvenir item in the inventory.
         * @param event The register client extensions event.
         */
        @SubscribeEvent
        public static void onRegisterClientExtensions(final RegisterClientExtensionsEvent event) 
        {
            LOGGER.info("Registering souvenir item renderer");
            event.registerItem(new SouvenirItemExtension(), MCTradePostMod.SOUVENIR.get());
            event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions()
            {
                @Override public ResourceLocation getStillTexture() { return ResourceLocation.fromNamespaceAndPath(MODID, "block/gas_bubbles"); }
                @Override public ResourceLocation getFlowingTexture() { return ResourceLocation.fromNamespaceAndPath(MODID, "block/gas_bubbles"); }
                @Override public int getTintColor() { return 0xFFFFFFFF; }
            }, MCTPFluids.LIFTING_GAS_TYPE.get());
        }

        /**
         * Registers the custom geometry loader for the souvenir item.
         * The custom geometry loader is responsible for loading the souvenir item model.
         * @param event The register geometry loaders event.
         */
        @SuppressWarnings("null")
        @SubscribeEvent
        public static void registerGeometryLoaders(ModelEvent.RegisterGeometryLoaders event) {
            event.register(SouvenirLoader.LOADER_ID, SouvenirLoader.INSTANCE);
        }

        // Register client-side listeners on the Mod bus
        @OnlyIn(Dist.CLIENT)
        @SubscribeEvent
        public static void registerClientReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(new RitualManager());
        }

        @SuppressWarnings("null")
        @OnlyIn(Dist.CLIENT)
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                ItemProperties.register(
                    MCTradePostMod.OUTPOST_CLAIM.get(),
                    ResourceLocation.fromNamespaceAndPath(MCTradePostMod.MODID, OutpostClaimMarkerItem.LINKED),
                    (stack, level, entity, seed) ->
                        OutpostClaimMarkerItem.hasLinkedBlockPos(stack) ? 1.0F : 0.0F
                );
            });
        }

        /**
         * Registers the custom pet-working inventory screen on the client.
         *
         * @param event menu-screen registration event
         */
        @SuppressWarnings("null")
        @OnlyIn(Dist.CLIENT)
        @SubscribeEvent
        public static void registerMenuScreens(RegisterMenuScreensEvent event)
        {
            event.register(PET_WORKING_MENU.get(), com.deathfrog.mctradepost.core.client.gui.PetWorkingScreen::new);
            event.register(MOORING_BAY_MENU.get(), com.deathfrog.mctradepost.core.client.gui.MooringBayScreen::new);
            event.register(GASIFIER_MENU.get(), com.deathfrog.mctradepost.core.client.gui.GasifierScreen::new);
            event.register(TRADE_DOCK_MENU.get(), com.deathfrog.mctradepost.core.client.gui.TradeDockScreen::new);
        }
    }

}
