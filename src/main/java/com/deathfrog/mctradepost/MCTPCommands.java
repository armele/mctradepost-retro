package com.deathfrog.mctradepost;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import com.deathfrog.mctradepost.core.commands.CommandTree;
import com.deathfrog.mctradepost.core.commands.MctpEconomyCommands;
import com.deathfrog.mctradepost.core.commands.CommandVacationClear;
import com.deathfrog.mctradepost.core.commands.CommandVacationStatus;
import com.deathfrog.mctradepost.core.commands.CommandFrameStatus;
import com.deathfrog.mctradepost.core.commands.CommandOutpostInit;
import com.deathfrog.mctradepost.core.commands.CommandPendingRecycling;
import com.deathfrog.mctradepost.core.commands.CommandPetshopDismiss;
import com.deathfrog.mctradepost.core.commands.CommandPetshopStatus;
import com.deathfrog.mctradepost.core.commands.CommandPetshopWorkLocations;
import com.deathfrog.mctradepost.core.commands.CommandSetTrace;
import com.deathfrog.mctradepost.core.rarefinds.generation.RareFindGenerationCommand;
import com.deathfrog.mctradepost.core.commands.CommandStationExports;
import com.deathfrog.mctradepost.core.commands.CommandStationLinkages;
import com.deathfrog.mctradepost.core.commands.CommandStationRoutes;
import com.deathfrog.mctradepost.core.commands.CommandStationStatus;
import com.deathfrog.mctradepost.core.commands.CommandStationsClear;
import com.deathfrog.mctradepost.core.commands.CommandTradePath;
import com.deathfrog.mctradepost.core.commands.CommandTradeRegistryList;
import com.deathfrog.mctradepost.core.commands.CommandTradeRegistryLoad;
import com.deathfrog.mctradepost.core.commands.CommandTradeRegistryUnload;

@EventBusSubscriber(modid = MCTradePostMod.MODID)
public class MCTPCommands 
{

    public static final String CMD_BUILDING = "building";
    public static final String CMD_CITIZEN = "citizen";
    public static final String CMD_VISITOR = "visitor";
    public static final String CMD_STATION_STATIONDATA = "stationdata";
    public static final String CMD_ANIMALTRAINER_PETDATA = "petdata";  
    public static final String CMD_ANIMALTRAINER_DISMISS = "dismiss";   
    public static final String CMD_ANIMALTRAINER_WORKLOCATIONS = "worklocations";
    public static final String CMD_STATION_CLEARCONNECTIONS = "clearconnections";
    public static final String CMD_STATION_CLEAREXPORTS = "clearexports";
    public static final String CMD_STATION_LINKAGES = "linkages";
    public static final String CMD_STATION_ROUTES = "routes";
    public static final String CMD_MARKETPLACE_FRAMESTATUS = "framestatus";
    public static final String CMD_RECYCLING_PENDING = "pending";
    public static final String CMD_RESORT_VACATIONSTATUS = "vacationstatus";
    public static final String CMD_RESORT_CLEARVACATION = "clearvacations";
    public static final String CMD_DYNTRACE_SETTRACE = "trace";
    public static final String CMD_OUTPOST_INIT = "init";
    public static final String CMD_TRADE_PATH = "tradepath";
    public static final String CMD_TRADE_REGISTRY_LIST = "list";
    public static final String CMD_TRADE_REGISTRY_LOAD = "load";
    public static final String CMD_TRADE_REGISTRY_UNLOAD = "unload";

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) 
    {

        /*
         * Building command tree.
         */
        final CommandTree mctpAnimalTrainerCommands = new CommandTree("trainer")
            .addNode(new CommandPetshopStatus(CMD_ANIMALTRAINER_PETDATA).build())
            .addNode(new CommandPetshopDismiss(CMD_ANIMALTRAINER_DISMISS).build())
            .addNode(new CommandPetshopWorkLocations(CMD_ANIMALTRAINER_WORKLOCATIONS).build());


        final CommandTree mctpStationCommands = new CommandTree("station")
            .addNode(new CommandStationStatus(CMD_STATION_STATIONDATA).build())
            .addNode(new CommandStationsClear(CMD_STATION_CLEARCONNECTIONS).build())
            .addNode(new CommandStationExports(CMD_STATION_CLEAREXPORTS).build())
            .addNode(new CommandStationLinkages(CMD_STATION_LINKAGES).build())
            .addNode(new CommandStationRoutes(CMD_STATION_ROUTES).build());

            final CommandTree mctpRecyclingCommands = new CommandTree("recycling")
            .addNode(new CommandPendingRecycling(CMD_RECYCLING_PENDING).build());

        final CommandTree mctpMarketplaceCommands = new CommandTree("marketplace")
            .addNode(new CommandFrameStatus(CMD_MARKETPLACE_FRAMESTATUS).build());

        final CommandTree mctpResortCommands = new CommandTree("resort")
            .addNode(new CommandVacationStatus(CMD_RESORT_VACATIONSTATUS).build())
            .addNode(new CommandVacationClear(CMD_RESORT_CLEARVACATION).build());

        final CommandTree mctpOutpostCommands = new CommandTree("outpost")
            .addNode(new CommandOutpostInit(CMD_OUTPOST_INIT).build());

        final CommandTree mctpTradeRegistryCommands = new CommandTree("traderegistry")
            .addNode(new CommandTradeRegistryList(CMD_TRADE_REGISTRY_LIST).build())
            .addNode(new CommandTradeRegistryLoad(CMD_TRADE_REGISTRY_LOAD).build())
            .addNode(new CommandTradeRegistryUnload(CMD_TRADE_REGISTRY_UNLOAD).build());

        /*
         * Root TradePost command tree, all subtrees are added here.
         */
        final CommandTree mctpRoot = new CommandTree("mctp")
            .addNode(mctpMarketplaceCommands)
            .addNode(mctpResortCommands)
            .addNode(mctpOutpostCommands)
            .addNode(mctpTradeRegistryCommands)
            .addNode(mctpRecyclingCommands)
            .addNode(mctpStationCommands)
            .addNode(mctpAnimalTrainerCommands)
            .addNode(MctpEconomyCommands.generateItemValuesCommand())
            .addNode(RareFindGenerationCommand.command())
            .addNode(new CommandTradePath(CMD_TRADE_PATH).build())
            .addNode(new CommandSetTrace(CMD_DYNTRACE_SETTRACE).build());

        // Adds all command trees to the dispatcher to register the commands.
        event.getDispatcher().register(mctpRoot.build());
    }
}
