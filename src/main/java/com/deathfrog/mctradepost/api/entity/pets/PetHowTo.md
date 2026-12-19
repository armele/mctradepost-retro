## Add-on working pets

Declare Trade Post as a required dependency. Install the add-on on both sides. Register your own entity type, attributes, client renderer, model, textures and entity translation (for example, `entity.examplemod.pet_otter`).

In your mod constructor, attach a common setup listener to your mod event bus. Import `com.deathfrog.mctradepost.api.entity.pets.PetTypeRegistry`, `net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent` and `net.minecraft.world.item.Items`.

```java
modBus.addListener((FMLCommonSetupEvent event) ->
{
    event.enqueueWork(() ->
    {
        PetTypeRegistry.register(ModEntities.PET_OTTER.get(), Items.SALMON, 16, 3, 1);
    });
});
```

Register once during enqueued common setup with identical arguments on client and server. The example requires 16 salmon, three trade coins and Exotic research strength one. Count must be positive. Cost and research must be nonnegative. Each pet needs a unique entity type and acquisition item. Air and kibble are invalid triggers. Working pets take precedence over livestock using the same trigger. Kibble feeds all working pets.

Keep the entity registry ID stable. Trade Post saves that ID in `animalType` and still reads the seven original names. Missing definitions leave saved Pet Shop records intact and hide them from the assignment list. Restoring a definition alone cannot recover an entity removed from the world.

Extend `Animal` or a subclass and implement `ITradePostPet` and `IHerdingPet`. Pass your own registered entity type through to the superclass constructor. Follow an existing working pet such as `PetCat` for lifecycle integration. All managed pets can use all working blocks.

For assignments while the entity is unloaded, also implement MineColonies' `IManagedAnimal` as in `PetWolf`. Follow its managed animal ID persistence, `PetAnimalManagerUtil.ensureManaged`, registration recovery and removal handling. The Pet Shop uses the colony animal manager to find unloaded pets.

Override the relevant methods of the base animal.

- registerGoals: Examine the super class for goals you want to retain, remove the others, and add a null-safe call to petData.assignPetGoals.
- addAdditionalSaveData / readAdditionalSaveData: Persist petData
- tick: implement a tick-time goal registration, which requires resetGoals() 
- remove: Unregister the pet
- createNavigation: use MineColoniesAdavncedPathNavigation
- onClimbable: to let it use ladders
- getInventory and mobInteract: to allow it to have an inventory
- dropCustomDeathLoot: to allow it to drop inventory on death.
Based on the base animal being subclassed, evaluate what environmental adjustments might be required. (Example: making Axolotl immune to freezing damage.)

Check the preview and research gate in the training tab. Train one pet, verify payment and item consumption, then assign it to a built-in and an add-on block. Restart the world and check its identity, inventory and assignment, including assignment while unloaded. Check an older save with built-in pets as well.

### Optional assignment portraits

The assignment screen creates an unspawned preview from your registered entity type when the client cannot see a live pet. The default appearance requires no extra registration.

Override `ITradePostPet.writePortraitData(CompoundTag)` to write small visual fields such as a coat ID into the supplied appearance compound on the server. Override `readPortraitData(CompoundTag)` to apply them to the client preview. See `PetCat` for registry keys and `PetPanda` for multiple attributes. Keep both methods safe to load on dedicated servers. Ignore unknown or missing values, and never load full entity NBT, spawn the preview, or register it with the colony.

## Add-on pet working blocks

Extend `com.deathfrog.mctradepost.core.blocks.AbstractBlockPetWorkingLocation` and register your block and block item in your own mod. Keep the inherited `newBlockEntity` and ticker. Trade Post supplies the inventory, menu, colony registration and Animal Trainer servicing.

### Required shared block entity registration

Subscribe on your add-on's **mod event bus** on both physical sides. For example, add this listener in your mod constructor, where `ORCHARD_STATION` is your deferred block holder. Import `com.deathfrog.mctradepost.api.tileentities.MCTradePostTileEntities` and `net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent`.

```java
modBus.addListener((BlockEntityTypeAddBlocksEvent event) ->
{
    event.modify(MCTradePostTileEntities.PET_WORK_LOCATION.get(), ORCHARD_STATION.get());
});
```

Inheritance alone leaves the block outside the shared block entity type's valid blocks. The event adds it before NeoForge registers the inventory capability. Include every add-on working block, either in one call or separately. Only blocks shipped with Trade Post belong in `AbstractBlockPetWorkingLocation.getPetWorkBlocks()`.

### Supply working goals

Leave the default role `PetRoles.EXTERNAL` in place. Trade Post calls the block directly during each server-side goal rebuild. For example, with your own `HarvestGoal` and `CollectFruitGoal` classes, implement the following method inside your block.

```java
/** {@inheritDoc} */
@Override
public <P extends Animal & ITradePostPet & IHerdingPet> void assignWorkingGoals(P pet, GoalSelector goalSelector, BlockPos workLocation)
{
    goalSelector.addGoal(PetData.JOB_GOAL_PRIORITY, new HarvestGoal(pet, workLocation));
    goalSelector.addGoal(PetData.JOB_GOAL_PRIORITY + 1, new CollectFruitGoal(pet, workLocation));
}
```

- Use the same generic bounds as `PetData`. Every managed pet can be assigned, including unloaded pets and multiple pets at one location.
- Add fresh instances of all working goals to the supplied selector. Choose priorities explicitly. Trade Post installs basic goals separately and clears goals on reset.
- Keep per-pet state in goals. A block instance is shared across all placements.
- Check the assigned position and expected block in `canUse()` and `canContinueToUse()`. Replacing a block at the same coordinates may leave the previous goals installed until a reset. All add-on blocks share the external role.
- The trainer collects inventory contents and delivers kibble by default.

### Names and verification

For a block registered as `examplemod:orchard_station` with class `BlockOrchardStation`, supply these keys in your add-on's language file.

- `block.examplemod.orchard_station.shortname` supplies the default assignment label.
- `item.mctradepost.petworkinglocation.blockorchardstation` supplies the tooltip.
- `item.mctradepost.petworkinglocation.expanded.blockorchardstation` supplies the expanded tooltip.

Place the block inside a colony, open its inventory and check its label in the Pet Shop assignment tab. Assign two pets, verify independent work and trainer visits, then reassign one pet to a native block. Restart the world and check the inventory and assignments again.
