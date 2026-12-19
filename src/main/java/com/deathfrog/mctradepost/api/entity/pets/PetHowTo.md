Adding Pets:
Register the entity type in MCTradePostMod.java (constructor)
Add the entity type to MCTradePostMode.onEntityAttributeCreation
Register the entity renderer in MCTradePostMod.onRegisterRenderers
Add the new pet type to the PetTypes enumeration, assign it a creation item and add it to the createPetDataForType method.
Add the string for the pet in en_us.json (entity.mctradepost.<yournewpet>)
Create a new pet class file at com.deathfrog.mctradepost.api.entity.pets extending the Animal the pet emulates, and implementing ITradePostPet and IHerdingPet
Implement the methods required by those interfaces, modeling after an existing pet.
@Override these methods of the base Animal you're modeling:
- registerGoals: Examine the super class for goals you want to retain, remove the others, and add a null-safe call to petData.assignPetGoals.
- addAdditionalSaveData / readAdditionalSaveData: Persist petData
- tick: implement a tick-time goal registration, which requires resetGoals() 
- remove: Unregister the pet
- createNavigation: use MineColoniesAdavncedPathNavigation
- onClimbable: to let it use ladders
- getInventory and mobInteract: to allow it to have an inventory
- dropCustomDeathLoot: to allow it to drop inventory on death.
Based on the base animal being subclassed, evaluate what environmental adjustments might be required. (Example: making Axolotl immune to freezing damage.)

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
