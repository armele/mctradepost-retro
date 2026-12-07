# MC Trade Post Modpack Customization Guide

This guide is for modpack authors who want to tune `mctradepost` so it fits their economy, progression, loot balance, and recipe ecosystem.

Most of the mod's customization surface falls into three buckets:

1. NeoForge config in `config/mctradepost-common.toml`
2. Datapack content under `data/mctradepost/...`
3. Tag-based integration under both `data/mctradepost/tags/...` and `data/minecolonies/tags/...`

## Where To Put Overrides

For pack-level customization, prefer a datapack instead of editing the jar.

Typical world-local layout:

```text
<world>/datapacks/<your_pack>/pack.mcmeta
<world>/datapacks/<your_pack>/data/mctradepost/...
<world>/datapacks/<your_pack>/data/minecolonies/...
<world>/datapacks/<your_pack>/data/neoforge/...
```

For shipped modpacks, you can also bundle the datapack through your normal pack distribution flow.

Use `"replace": false` when you want to extend the mod's defaults.
Use `"replace": true` when you want to fully take ownership of a file.

## Config File

Server/common config is registered as `mctradepost-common.toml`.

Main categories:

- `marketplace`
  - `tradeCoinValue`: base value of a trade coin
  - `economicScaling`: global bonus/penalty applied to item values used by the marketplace
  - `mintingLevel`: marketplace level required to withdraw coins
  - `shoppingCooldown`: visitor shopping cooldown
  - `registerSoundChance`: chance for sale sound effects
  - `shoppingChance`: visitor shopping chance per marketplace level
  - `tradeCurrency`: item id used as trade currency
  - `rareFindsEnabled`: enables Marketplace Rare Finds, retained searches, and subscriptions (default `true`); disabling it clears
    offers and suspends processing without deleting saved searches or subscriptions
- `resort`
  - `vacationMaxChance`
  - `advertisingCooldown`
  - `maxAdSaturation`
  - `vacationSusceptibilityThreshold`
  - `vacationImmunityThreshold`
  - `vacationHealing`
  - `vacationIncome`
  - `guestsPerResortLevel`
- `recycler`
  - `grindersPerLevel`
  - `baseRecyclerTime`
  - `flawlessRecycling`
  - `warehouseInventoryCooldown`
- `station`
  - `trackValidationFrequency`
  - `baseTradeSpeed`
  - `maximumWaterRouteDistance`: maximum navigable distance for a charted dock-to-dock water leg (default `1000`, range `1`-`10000`);
    lowering it leaves longer saved lanes visible but marks them `Over current distance limit` and prevents their use
  - `importsPerLevel`
- `petshop`
  - `petsPerLevel`
- `outpost`
  - `outpostEnabled`
  - `maxDistance`

Notes:

- `tradeCurrency` must resolve to an item in the `#mctradepost:base_currency` tag. If it does not, the mod falls back to `mctradepost:mctp_coin`.
- Rituals do not use `tradeCurrency`; they read their own `coin_type` from ritual JSON.
- The config syncs from server to clients, so pack balance should be done server-side.

## Economy Datapacks

There are two related economy files, and they serve different purposes.

### `data/mctradepost/item_values.json`

This is the live runtime value table used by the marketplace.

Format:

```json
{
  "replace": false,
  "values": {
    "minecraft:diamond": 800,
    "minecraft:emerald": 250
  }
}
```

Use this when you already know the values you want.

### `data/mctradepost/item_value_seeds.json`

This is not the live value table. It is a seed file for the built-in generator command:

```text
/mctp generateItemValues
/mctp generateItemValues dryRun
/mctp generateItemValues deriveFromTier
/mctp generateItemValues deriveFromTier dryRun
```

Format:

```json
{
  "replace": false,
  "namespace_exclusions": [
    "allthecompressed"
  ],
  "tag_policy": "MIN",
  "tag_overrides_items": false,
  "tag_values": {
    "#c:ingots/iron": 90,
    "#c:gems/diamond": 800
  },
  "values": {
    "minecraft:stick": 4,
    "minecraft:coal": 24
  }
}
```

Behavior:

- `tag_policy` may be `MIN`, `MAX`, or `FIRST`
- `tag_overrides_items: false` means explicit item entries win over tag expansion
- `namespace_exclusions` omits every item in the listed namespaces from seeds, recipe-derived values, and generated output
- The generator writes a datapack to `<world>/datapacks/mctp_generated/data/mctradepost/item_values.json`
- Generation merges loaded `data/mctradepost/item_values.json` files in normal datapack priority order and honors `replace`. These authoritative values are protected from recipe-derived replacement and remain available as recipe inputs.
- The existing `mctp_generated` datapack is excluded from that merge, so stale generated values cannot feed back into later runs.
- Output contains only values originating in `item_value_seeds.json` (including tag expansion and intentional overrides) plus newly derived items that have no authoritative value.
- The optional `deriveFromTier` pass reads the currently loaded effective Rare Finds tags and supplies otherwise-unpriced Tier 2-4 items with deterministic fallback values ranging from 90% through 150% of their tier's configured value threshold. Tier 0 and Tier 1 have no configured cutoff and are not assigned fallback values.
- Authoritative values, explicit seeds, and values established by the initial recipe pass take precedence over tier-derived values. With `deriveFromTier`, the generator runs recipe propagation once, adds fallbacks only for items still unresolved, and runs propagation a second time so those fallbacks can unlock values for dependent crafted items.

Recommended workflow:

1. Seed a few core resources in `item_value_seeds.json`
2. Run `/mctp generateItemValues dryRun`
3. Add seeds for the most common unknown ingredients
4. Run `/mctp generateItemValues`
5. Copy the generated `item_values.json` into your own datapack and hand-tune from there

## Datapack-Driven Systems

### Burnout Remedies

Folder:

```text
data/mctradepost/burnout/*.json
```

Each file is keyed by MineColonies skill name and supplies the remedy items plus flavor text for resort burnout handling.

Example:

```json
{
  "remedy": [
    { "id": "mctradepost:protien_shake", "count": 1 },
    { "id": "mctradepost:napkin", "count": 1 }
  ],
  "message": "I never get any exercise!"
}
```

The included files are named after skills such as `athletics.json`, `knowledge.json`, `mana.json`, and so on.

### Recycling Blacklist

Folder:

```text
data/mctradepost/recycling_blacklist/*.json
```

Format:

```json
{
  "replace": false,
  "deny": [
    { "type": "tag", "id": "c:foods" },
    { "type": "predicate", "id": "is_food" }
  ],
  "allow": [
    { "type": "item", "id": "minecraft:golden_apple" }
  ]
}
```

Supported rule types:

- `item`
- `tag`
- `namespace` or `mod` or `modid`
- `predicate`

Currently implemented predicate ids:

- `is_food`

Important behavior:

- Files are processed in sorted order
- `allow` rules override `deny` rules
- An `allow` match wins globally, even when the matching `deny` rule came from a different file
- `replace: true` clears previously accumulated rules
- `rules` is accepted as an alias for simple deny-only files
- For `namespace`, `mod`, or `modid` rules, `id: "*"` matches all item namespaces

This is one of the cleanest integration points for excluding quest items, progression keys, curios, or mod-specific components from recycling.

Example: deny recycling from every mod by default, then opt specific mods back in:

```json
{
  "replace": false,
  "deny": [
    { "type": "modid", "id": "*" }
  ],
  "allow": [
    { "type": "modid", "id": "minecraft" },
    { "type": "modid", "id": "domum_ornamentum" }
  ]
}
```

This is the recycler's whole-mod whitelist pattern; there is no separate whitelist mode. The wildcard deny rule blacklists every
namespace, and the `allow` entries opt selected namespaces back in.

### Wishing Well Rituals

Folder:

```text
data/mctradepost/rituals/*.json
```

Format:

```json
{
  "companion_item": "mctradepost:wish_health",
  "companion_item_count": 1,
  "effect_type": "community",
  "target": "",
  "radius": -1,
  "coin_cost": 1,
  "coin_type": "mctradepost:mctp_coin_diamond"
}
```

Use this to change:

- which item starts a ritual
- how many companion items are needed
- which coin item the ritual consumes
- target/radius data used by the ritual processor

Important caveat:

- The codebase includes a server reload listener for rituals, but its registration is currently commented out in `MCTradePostMod`. The client reload listener is active. Treat ritual overrides as supported data, but test them carefully on a real server and after restart.

### Recipes

Folder:

```text
data/mctradepost/recipe/*.json
```

These are standard datapack recipes plus a few custom recipe types provided by the mod:

- `mctradepost:unique_tag_shapeless`
- `mctradepost:potion_shapeless`
- `mctradepost:deconstruction`
- `mctradepost:gasifying`

Example of the custom unique-tag recipe:

```json
{
  "type": "mctradepost:unique_tag_shapeless",
  "base": { "item": "minecraft:bowl" },
  "tag": "mctradepost:bar_nut_seeds",
  "count": 4,
  "result": {
    "id": "mctradepost:bar_nuts",
    "count": 8
  }
}
```

This recipe requires:

- exactly one `base` ingredient
- exactly `count` inputs from the named tag
- each tagged ingredient must be a different item id

That makes tag composition part of recipe balance.

#### Gasifier Feedstocks

Gasifier feedstocks are defined exclusively by `mctradepost:gasifying` recipes. The Gasifier does not use low- or high-yield
feedstock tags, and gas yield or processing time are not configuration values. JEI displays the active recipes and their Lifting Gas
outputs; the Gasifier is registered as the category catalyst.

The former Gasifier yield/processing configuration keys and
`mctradepost:gasifier_feedstocks/low_yield`/`high_yield` tags are obsolete. Existing keys left in an older generated TOML are ignored;
move pack-specific balancing and feedstock additions into recipes.

Place pack-provided recipes anywhere under a recipe folder, for example:

```text
data/<your_namespace>/recipe/gasifying/<name>.json
```

Recipe format:

```json
{
  "type": "mctradepost:gasifying",
  "input": { "item": "minecraft:bone_meal" },
  "burn_time": 200,
  "gas": 250
}
```

- `input` is a standard ingredient and may identify an item or a tag.
- `burn_time` is the number of processing ticks and must be from `1` through `1000000`.
- `gas` is the number of Lifting Gas units produced per input and must be from `1` through `10000000`.
- Gasifying consumes ordinary furnace fuel separately; `burn_time` describes how long the feedstock takes to process.

Convention tags are useful for broad compatibility:

```json
{
  "type": "mctradepost:gasifying",
  "input": { "tag": "c:dusts/wood" },
  "burn_time": 200,
  "gas": 250
}
```

For a direct item supplied by an optional mod, guard the recipe so its absence does not produce a broken recipe:

```json
{
  "type": "mctradepost:gasifying",
  "input": { "item": "examplemod:biomass" },
  "burn_time": 200,
  "gas": 500,
  "neoforge:conditions": [
    { "type": "neoforge:mod_loaded", "modid": "examplemod" },
    { "type": "neoforge:item_exists", "item": "examplemod:biomass" }
  ]
}
```

To alter a built-in feedstock, override its recipe at the same resource location. To remove one, replace it with an override using a
condition that is always false, or use your pack's normal datapack recipe-removal facility. Recipe changes take effect on datapack
reload; reopen JEI if its displayed recipe list does not refresh immediately.

### Research Trees And Effects

Folders:

```text
data/mctradepost/researches/economic.json
data/mctradepost/researches/economic/*.json
data/mctradepost/researches/effects/*.json
```

These are MineColonies research data files, so they can be overridden like other MineColonies datapack content.

Use them to rebalance:

- research requirements
- research costs
- parent dependencies
- granted effect levels

This is the right place to move Trade Post progression later or earlier in a pack.

### Loot Modifiers And Pet Loot Tables

The mod uses both global loot modifiers and explicit loot tables.

Global loot modifier:

```text
data/neoforge/loot_modifiers/global_loot_modifiers.json
data/mctradepost/loot_modifiers/add_trade_coin_entities.json
```

The included modifier grants trade coins to entities matching `#mctradepost:coindroppers`.

Pet scavenging checks for custom loot tables at these paths:

```text
data/mctradepost/loot_table/pet/amphibious_scavenge/*.json
data/mctradepost/loot_table/pet/mushroom_scavenge/*.json
data/mctradepost/loot_table/pet/vegetation_scavenge/fruit/*.json
data/mctradepost/loot_table/pet/vegetation_scavenge/leaves/*.json
data/mctradepost/loot_table/pet/vegetation_scavenge/groundcover/*.json
```

The associated trigger tags are:

- `#mctradepost:amphibious_scavenge` -> `pet/amphibious_scavenge/<block_path>.json`
- `#mctradepost:mushroom_scavenge` -> `pet/mushroom_scavenge/<block_path>.json`
- `#mctradepost:scavenge_fruit` -> `pet/vegetation_scavenge/fruit/<block_path>.json`
- `#mctradepost:scavenge_leaves` -> `pet/vegetation_scavenge/leaves/<block_path>.json`
- `#mctradepost:scavenge_groundcover` -> `pet/vegetation_scavenge/groundcover/<block_path>.json`

Adding a block to one of these scavenge tags does not require a custom pet loot table. When no custom table exists, harvesting
falls back to the block's normal drops for its actual state. Provide a matching custom table only when you want to change pet
harvest yields. Custom tables replace that fallback rather than adding to its drops.

Only the block path is used when resolving these tables; the source block namespace is discarded. For example,
`othermod:blue_mushroom` resolves to
`data/mctradepost/loot_table/pet/mushroom_scavenge/blue_mushroom.json`. Two mods that define blocks with the same path therefore
share the same Trade Post scavenge table and cannot be configured independently through this mechanism.

#### Mushroom Forage Loot

Mushroom scavenging has two target types:

- Existing blocks in `#mctradepost:mushroom_scavenge` are harvested and use
  `pet/mushroom_scavenge/<block_path>.json` when present, otherwise their normal block drops.
- Empty locations use the shared `mctradepost:pet/mushroom_scavenge/forage` table when the location has a raw brightness below 8
  and is above a block in `#minecraft:dirt` or `#minecraft:mushroom_grow_block`.

Override the shared table here:

```text
data/mctradepost/loot_table/pet/mushroom_scavenge/forage.json
```

It is a standard loot table, so a pack can add or remove results, adjust their weights, apply loot functions, or control the chance
of finding nothing with an `empty` entry. A compact example is:

```json
{
  "type": "minecraft:generic",
  "pools": [
    {
      "rolls": 1,
      "entries": [
        { "type": "empty", "weight": 4 },
        { "type": "item", "name": "minecraft:red_mushroom", "weight": 8 },
        { "type": "item", "name": "minecraft:brown_mushroom", "weight": 8 },
        { "type": "item", "name": "othermod:blue_mushroom", "weight": 2 }
      ]
    }
  ]
}
```

All generated drops are awarded to the pet. At an empty forage location, the first generated result that is both a block item and
whose block belongs to `#mctradepost:mushroom_scavenge` is also planted, provided its default block state can survive there.
Non-block results remain valid loot but are not planted. To make a custom mushroom discoverable and plantable, add its block to the
tag, add its item to `forage.json`, and ensure its default block state can survive on the eligible ground.

## Tag-Driven Logic

Tags are the most important integration layer for modpacks.

### Currency And Economy

- `data/mctradepost/tags/item/base_currency.json`
  - valid trade currencies for `tradeCurrency`
- `data/mctradepost/tags/item/rarefinds_tier0.json`
- `data/mctradepost/tags/item/rarefinds_tier1.json`
- `data/mctradepost/tags/item/rarefinds_tier2.json`
- `data/mctradepost/tags/item/rarefinds_tier3.json`
- `data/mctradepost/tags/item/rarefinds_tier4.json`
- `data/mctradepost/tags/item/rarefinds_blacklist.json`
- `data/mctradepost/tags/item/rarefinds_unique_purchase.json`

Rare Finds notes:

- Tier 0 is eligible only for Retained Search and subscriptions created from a successful search; it never enters random Rare Finds rolls
- Each tier has a 20% chance to roll directly from its tag before falling back to chest/fishing/wandering-trader sources
- If an item appears in multiple rarefinds tiers, the mod treats the highest tier as owner and logs a warning
- `rarefinds_blacklist` blocks an item from appearing even if other sources would roll it.
- `rarefinds_unique_purchase` allows an item to appear normally, including through Retained Search, but prevents subscriptions
  and causes each purchase to consume the offer even when Bottomless Inventory research would normally preserve it.
- The effective tier tags include optional generator-owned companions named `rarefinds_generated_tier0` through
  `rarefinds_generated_tier4`. Direct/manual membership remains definitive; generated membership only fills unclassified items.

#### Rare Finds Blacklist

Rare Finds supports both the existing item tag and reloadable blacklist rule files. Existing datapacks that extend
`#mctradepost:rarefinds_blacklist` continue to work without migration.

Rule folder:

```text
data/<namespace>/rarefinds_blacklist/*.json
```

The folder may be placed under your datapack's own namespace; it does not have to be under `mctradepost`. To exclude every item
registered by a mod, add a namespace rule:

```json
{
  "replace": false,
  "deny": [
    { "type": "namespace", "id": "examplemod" }
  ]
}
```

`namespace`, `mod`, and `modid` are equivalent rule types. The namespace is the part before the colon in an item registry ID,
so the rule above matches `examplemod:artifact`, `examplemod:machine`, and every other loaded item from that mod. An absent mod
simply contributes no matching items.

Rare Finds rule files use the same schema as the Recycling Blacklist:

- `item`: matches one item registry ID
- `tag`: matches every item in an item tag
- `namespace`, `mod`, or `modid`: matches every item registered in that namespace
- `predicate`: matches a built-in predicate; currently `is_food` is available
- `rules`: convenience alias for additional deny rules
- `replace: true`: clears rules accumulated from files processed earlier

For a namespace rule, `"id": "*"` matches every item namespace. This can be combined with namespace `allow` rules to make
Rare Finds opt-in by mod:

```json
{
  "replace": false,
  "deny": [
    { "type": "namespace", "id": "*" }
  ],
  "allow": [
    { "type": "namespace", "id": "minecraft" },
    { "type": "namespace", "id": "approvedmod" }
  ]
}
```

`allow` rules override matches from rule-file `deny` entries. This permits a broad namespace exclusion with selected exceptions:

```json
{
  "replace": false,
  "deny": [
    { "type": "modid", "id": "examplemod" }
  ],
  "allow": [
    { "type": "item", "id": "examplemod:approved_relic" }
  ]
}
```

Membership in `#mctradepost:rarefinds_blacklist` is an unconditional deny and cannot be undone by an `allow` rule. This keeps
legacy item-tag blacklists authoritative. The effective blacklist is enforced for random offers, tier classification, Tier 0,
Retained Search selection, and active retained-search promotion. It is synchronized to clients on login and datapack reload so
the Marketplace picker uses the same result as the server.

Use `/reload` after changing rule files or the legacy item tag. Rule files are processed in sorted resource-ID order.

#### Unique Purchases

Use `#mctradepost:rarefinds_unique_purchase` for Rare Finds that should remain occasional purchases rather than renewable
supplies. The tag is independent of tier classification: an item still needs membership in `rarefinds_tier0` through
`rarefinds_tier4` to qualify for Retained Search and subscriptions under the normal Rare Finds rules. Adding it to the unique
purchase tag then removes only the subscription option and the Bottomless Inventory benefit.

Stacks carrying active enchantments are also treated as unique purchases automatically, without requiring tag membership. This
covers enchanted armor, weapons, tools, bows, fishing rods, and modded equipment that uses Minecraft's standard enchantment
component. The restriction applies when the offered stack is enchanted; an unenchanted stack of the same registry item remains
eligible under the normal subscription rules. Curses count as enchantments.

To extend the tag from a modpack datapack:

```json
{
  "replace": false,
  "values": [
    "othermod:exceptional_artifact"
  ]
}
```

Place that file at `data/mctradepost/tags/item/rarefinds_unique_purchase.json`. The built-in tag initially contains
`minecraft:enchanted_book`, so every enchanted book is a unique purchase. Enchanted books store their enchantments separately
from the active enchantments used by equipment, which is why the built-in tag remains necessary. Minecraft item tags match
registry items rather than individual data-component variants; they cannot distinguish a Mending book from an enchanted book
carrying another enchantment.

The restriction is enforced by the server as well as the Marketplace interface. If a datapack reload adds an item that already
has an active subscription, the subscription is removed during the next natural daily subscription-processing pass and the
colony is notified. Removing an item from this tag permits new subscriptions again, but does not recreate a subscription that was
previously canceled.

### Generated Rare Finds Tiers

The pack-level analyzer can propose tiers for modded items without consulting chunks, players, colonies, or other world state:

```text
/mctp generateRareFindTiers dryRun
/mctp generateRareFindTiers
```

The generator uses definitive manual Rare Finds tags, the blacklist, explicit generator rules, item values, food properties, non-common item rarity,
MineColonies block tiers, recipe ingredient progression, structure-template NBT loot-table references, and statically discoverable
loot-table outputs. It is conservative and leaves items without positive evidence unclassified. Tier 4 requires an authoritative
signal or corroborating independent evidence.

Generation writes only generator-owned files beneath `<world>/datapacks/mctp_generated`:

```text
data/mctradepost/tags/item/rarefinds_generated_tier0.json
data/mctradepost/tags/item/rarefinds_generated_tier1.json
data/mctradepost/tags/item/rarefinds_generated_tier2.json
data/mctradepost/tags/item/rarefinds_generated_tier3.json
data/mctradepost/tags/item/rarefinds_generated_tier4.json
data/mctradepost/tags/item/rarefinds_generated_blacklist.json
data/mctradepost/tags/item/spawn_eggs.json
data/mctradepost/tags/item/rarefinds_generated_tier_without_value.json
data/mctradepost/reports/rare_find_generation.json
```

Every item in a generated tag is written with `"required": false`. If that datapack is later used without one of the mods that
contributed items, Minecraft skips each missing item individually instead of dropping the entire generated companion tag.

The built-in `#mctradepost:spawn_eggs` tag is always present and is referenced by `rarefinds_blacklist`. During generation, every
loaded item implemented as a Minecraft `SpawnEggItem` is excluded immediately and written as an optional entry to the generated
`spawn_eggs.json`. Explicit blacklist entries remain appropriate for custom mod items that behave like eggs without extending the
standard spawn-egg item class.

The `rarefinds_generated_tier_without_value` tag records classified items with no positive entry in `item_values.json`. Such items
cannot be selected for Retained Search until a value is assigned, and the tag can be used as input to later economy tuning.

#### Recommended Full-Pack Generation Workflow

For a new modpack, generate recipe values first, use those values while classifying Rare Finds, and then fill the remaining
Tier 2-4 pricing gaps from the generated tiers:

```text
/mctp generateItemValues
/reload
/mctp generateRareFindTiers
/reload
/mctp generateItemValues deriveFromTier
/reload
```

Each reload makes the files written by the preceding command available through Minecraft's active datapack resources and tags.
The final value pass references the loaded manual and generated Rare Finds tags directly, merges its tier-derived inputs into the
normal generated `item_values.json`, and reruns recipe propagation. If `generateRareFindTiers` has not been run for the pack, the
option sees only built-in and other already-loaded datapack tiers; an unpriced item with no loaded Tier 2-4 assignment remains
unpriced. Either `dryRun deriveFromTier` or `deriveFromTier dryRun` can preview the final pass without writing files.

Positive values below the Tier 2 threshold generate Tier 0. Food items also generate Tier 0 regardless of automated evidence or
namespace floors; a definitive manual Tier 1-4 assignment still wins. A successful Tier 0 search replaces a Tier 1 roll, supplies
the item's maximum stack size, and costs twice the configured value of that stack. Tier 0 subscriptions retain that stack size and
use the configured subscription multiplier without a Tier 1 price floor.

Generator configuration is loaded from `data/mctradepost/rare_find_generation_rules.json`. Files merge in datapack order;
`replace: true` clears earlier structure and item rules. Default value thresholds follow Trade Post coin denominations:

```json
{
  "replace": false,
  "value_thresholds": {
    "tier2": 1000,
    "tier3": 8000,
    "tier4": 64000
  },
  "blacklisted_namespaces": [
    "allthecompressed"
  ],
  "namespace_tier_floors": {
    "apothic_enchanting": 2
  },
  "structure_tiers": {
    "othermod:sky_temple/*": 4
  },
  "item_tiers": {
    "othermod:known_relic": 3
  }
}
```

`blacklisted_namespaces` is a generator-specific setting: it expands every currently loaded item whose registry namespace matches into the optional
`rarefinds_generated_blacklist` companion tag. A namespace whose mod is absent simply contributes no items. This avoids relying
on a non-standard per-mod "all items" tag and safely adapts when a mod adds or removes items between pack versions. For ordinary
runtime blacklisting that does not depend on running the generator, prefer a `rarefinds_blacklist/*.json` namespace rule.

`namespace_tier_floors` assigns a minimum generated tier to every non-blacklisted item in a loaded registry namespace. It promotes
unclassified items and derived classifications below the floor, but never lowers a higher derived tier. Definitive manual tier
tags remain absolute and are not promoted. Floors apply only to items in the named namespace and do not propagate through recipes
to outputs in other namespaces. An absent namespace matches nothing and does not cause a loading error.

Structure rules accept exact IDs or trailing-`*` prefix matches. The report includes unmatched structure templates, the
structure-to-loot-table reverse map, manual/derived disagreements, multiple-manual-tier conflicts, evidence for every classified
item, and summary counts. Direct NBT scanning does not discover loot assigned by procedural Java structure pieces; cover those
cases with explicit rules.

### Crafting And Food Categories

- `data/mctradepost/tags/item/fruit.json`
- `data/mctradepost/tags/item/vegetable.json`
- `data/mctradepost/tags/item/meat.json`
- `data/mctradepost/tags/item/seasoning.json`
- `data/mctradepost/tags/item/fermentables.json`
- `data/mctradepost/tags/item/dairy.json`
- `data/mctradepost/tags/item/stew_ingredients.json`
- `data/mctradepost/tags/item/bar_nut_seeds.json`

These drive multiple recipes and worker behaviors. If you add food items from other mods, extending these tags is usually better than rewriting recipes one by one.

### MineColonies Crafter Integration

Trade Post adds MineColonies crafter tag hooks for its own workers.

Folders:

```text
data/mctradepost/tags/item/bartender_ingredient.json
data/mctradepost/tags/item/bartender_ingredient_excluded.json
data/mctradepost/tags/item/bartender_product.json
data/mctradepost/tags/item/bartender_product_excluded.json
data/mctradepost/tags/item/dairyworker_ingredient.json
data/mctradepost/tags/item/dairyworker_ingredient_excluded.json
data/mctradepost/tags/item/dairyworker_product.json
data/mctradepost/tags/item/dairyworker_product_excluded.json
```

The mod also ships MineColonies crafter recipe files under:

```text
data/minecolonies/crafterrecipes/bartender/*.json
data/minecolonies/crafterrecipes/dairyworker/*.json
data/minecolonies/crafterrecipes/enchanter/*.json
```

Use these together:

- crafter recipes define specific worker recipes
- crafter tags control what each worker is allowed to accept as inputs and outputs

### Multimodal Trade Routes

Station connections are no longer limited to a single continuous rail path. A route can combine:

- rail on blocks in `#mctradepost:track`
- roads on blocks in `#mctradepost:trade_roads`
- player-charted, navigable surface-water lanes between Trade Docks when the exporting colony has Maritime Trade research
- Trade Interchanges for rail/road handoffs
- dimensional linkage transfers, including Overworld-to-Overworld routes through the Nether

For each same-dimension leg, the route finder tests rail and road connections and uses the shorter available path. It can route through
registered Trade Docks and Trade Interchanges to change modes. Road paths allow one-block elevation changes, are bounded searches, and
do not load unloaded chunks. Water is different: ordinary station route discovery never searches arbitrary dock pairs. A player must
use a Navigation Chart on two Trade Docks to commission a persistent, bidirectional lane. Charting runs as a bounded multi-tick job,
and succeeds only when surface water with unobstructed space above it connects the docks within the station
`maximumWaterRouteDistance` config value.

Navigation Charts may connect docks in the same colony, different colonies, or outside colony borders. A successful survey consumes
the Chart and saves both the linkage and its exact water path in per-dimension world data. A dock may participate in at most 32 lanes.
Removing either endpoint dock is the only way to remove a linkage and removes every lane involving that dock.

Right-click a Trade Dock with an empty hand to inspect its lanes. The read-only screen reports each destination, length, last
validation age, and one of these states:

- `Operational`: every currently inspected part of the saved path is navigable.
- `Operational — partially unverified`: unloaded portions are accepted optimistically and have not recently been inspected.
- `Broken`: a loaded part of the saved path is obstructed or the dock's water-facing endpoint changed.
- `Destination dock missing`: a loaded endpoint no longer contains its Trade Dock.
- `Over current distance limit`: the configured maximum was lowered below the saved path length.

Click a broken entry to highlight its recorded break interval with the trade-route overlay. A broken lane never searches for or adopts
an alternate path automatically. Repairing the original saved path can restore it; selecting a different course requires removing an
endpoint dock, replacing it, and spending a new Navigation Chart. Stationmasters also raise a rate-limited interaction when their
normal route validation encounters a broken shipping lane.

For server safety, charting limits concurrent jobs, node expansions per tick, total visited positions, and asynchronously requested
chunks. Failed, cancelled, interrupted, duplicate, over-limit, or resource-capped surveys do not consume the Chart. In-progress jobs
are intentionally not persisted across server restarts; completed lanes are.

#### The `trade_roads` Tags

The block and item tags have the same id but serve different registries and purposes:

- `data/mctradepost/tags/block/trade_roads.json`
  - defines blocks that road route discovery and cached-route validation may traverse
  - is included by the shipped `#minecolonies:pathblocks` block tag, so the same blocks are also recognized as MineColonies paths
- `data/mctradepost/tags/item/trade_roads.json`
  - defines items accepted by the Expansion research cost (`16` items)
  - should normally mirror the block tag for placeable road blocks, but it does not affect route pathfinding

Both built-in tags contain Trade Post road blocks and optionally include `#via_romana:path_block`,
`reliableroutes:reliableroutes_road`, and `reliableroutes:dynamic_road` with `"required": false`. Reliable Routes stairs are deliberately
excluded to match the other stair-free road entries. To add another modded road, extend both tags in your datapack if it should work as
a route and satisfy the research cost:

```text
data/mctradepost/tags/block/trade_roads.json
data/mctradepost/tags/item/trade_roads.json
```

```json
{
  "replace": false,
  "values": [
    "othermod:stone_road",
    { "id": "#othermod:roads", "required": false }
  ]
}
```

Use the block version of the referenced tag in the block-tag file and the item version in the item-tag file. A block appearing only in
`#minecolonies:pathblocks` is not automatically a Trade Post road: the inclusion runs from `#mctradepost:trade_roads` into
`#minecolonies:pathblocks`, not the other way around.

When replacing the block tag, keep every surface that should remain usable by existing station routes. Cached road segments validate
their loaded interior blocks against the live tag, so a datapack reload that removes a road block can invalidate those routes when the
affected chunks are loaded and the station next validates its connection.

### Outposts, Stations, Lamps, And Pets

- `data/mctradepost/tags/item/outpost_crops.json`
  - the scout/outpost logic keeps one of each tagged crop behind so replanting still works
- `data/mctradepost/tags/block/track.json`
  - blocks counted as valid rail segments in station routes
- `data/mctradepost/tags/block/lamp_bases.json`
  - extra support blocks that lamps may attach to
- `data/mctradepost/tags/block/scavenge_fruit.json`
- `data/mctradepost/tags/block/scavenge_leaves.json`
- `data/mctradepost/tags/block/scavenge_groundcover.json`
- `data/mctradepost/tags/block/amphibious_scavenge.json`
- `data/mctradepost/tags/block/mushroom_scavenge.json`
  - pet trainer scavenging targets
- `data/mctradepost/tags/block/icy.json`
  - used by pathing helpers
- `data/mctradepost/tags/entity_type/coindroppers.json`
  - entity types eligible for trade coin drops via the global loot modifier

There is also a `trained_pets` entity tag in the data pack, but in this codebase it does not appear to be wired into gameplay yet.

### MineColonies Block Tags

The mod also contributes to MineColonies tags under `data/minecolonies/tags/block/...`.

Examples:

- `tier1blocks` through `tier5blocks`
- `pathblocks`
- `cropblocks`

These are worth overriding if your pack changes building material progression or wants MineColonies to treat additional blocks as valid path or crop blocks.
The shipped `pathblocks` tag includes `#mctradepost:trade_roads`; extending MineColonies `pathblocks` alone does not extend Trade Post
road routing.

## Practical Modpack Strategies

### If You Want A Different Currency

1. Add your currency item to `#mctradepost:base_currency`
2. Set `tradeCurrency` in `mctradepost-common.toml`
3. Adjust `tradeCoinValue` and your `item_values.json`
4. Review recipes like `to_tradecoin.json` if you want exchange behavior to match your economy

### If You Want Better Cross-Mod Food Support

1. Extend `fruit`, `vegetable`, `meat`, `dairy`, `seasoning`, and `stew_ingredients`
2. Extend bartender and dairyworker ingredient/product tags
3. Review burnout remedies so resort demand lines up with your food additions

### If You Want Custom Rare Finds

1. Put your desired items in the `rarefinds_tier*` tags
2. Remove individual unsuitable results through `#mctradepost:rarefinds_blacklist`
3. Exclude a whole mod through a namespace rule in `data/<namespace>/rarefinds_blacklist/*.json`
4. Put occasional, non-renewable finds in `rarefinds_unique_purchase`
5. Avoid tagging the same item in more than one tier

### If You Want Pack-Specific Pet Scavenging

1. Add blocks to the scavenge block tags
2. Use normal block drops, or add matching tables under the corresponding `pet/...` folders to customize pet yields
3. Customize `pet/mushroom_scavenge/forage.json` to control discoveries in empty mushroom-growing locations
4. For plantable forage results, add the block to `#mctradepost:mushroom_scavenge` and verify its default state can survive there
5. Test harvest/reset behavior for fruit-bearing plants with unusual blockstate properties

### If You Want Custom Trade Roads

1. Extend `#mctradepost:trade_roads` in both the block and item registries
2. The block tag controls traversable road surfaces and the item tag allows them to qualify for the Expansion research cost

### If You Want To Lock Down Recycler Abuse

1. Add blacklist rules by item, tag, namespace, or `is_food`
2. Use `allow` sparingly for exceptions
3. Prefer tag- or namespace-based rules over long item lists when possible

## Suggested Testing Checklist

- Reload datapacks and confirm logs do not show missing tags or invalid ids
- Verify marketplace currency still resolves correctly
- Test one resort burnout cure per skill you changed
- Test recycler blacklist allow/deny precedence
- Test Rare Finds namespace blacklist exceptions and confirm the Retained Search picker updates after `/reload`
- Test one rarefinds roll from each tier
- For tagged or enchanted unique-purchase Rare Finds, verify the subscription control is disabled and a purchase consumes the offer with Bottomless Inventory unlocked
- If changing the unique-purchase tag in an existing world, verify affected active subscriptions are canceled on the next natural daily pass
- Test rail, road, and intended handoffs for station routes if you changed `#mctradepost:track`, either `#mctradepost:trade_roads` tag,
  or `maximumWaterRouteDistance`
- Chart a water lane, restart the server, and verify that both docks still list the same bidirectional linkage
- Obstruct a loaded position on the saved water path, run station validation, and verify the dock screen, break highlight, and
  Stationmaster interaction identify the affected interval without finding a replacement route
- Remove one linked Trade Dock and verify that all of its linkages disappear from the other endpoint docks
- Use `/mctp tradepath <start> <end>` to display a fresh same-dimension route (this diagnostic bypasses colony research restrictions),
  and `/mctp tradepath clear` to remove its overlay
- Use `/mctp station routes` to inspect the segmented routes stations actually have cached
- Test one pet scavenge target for every new block tag you added
- After `/reload`, check JEI's possible pet-foraging outputs and test a focus item supplied by a referenced loot table
- For fruit focus targets, verify immature plants are skipped and mature, reachable plants are selected
- Test both an existing mushroom target and an empty, dim mushroom forage location if you changed mushroom scavenging
- Confirm custom mushroom forage results are awarded and that intended block results are planted
- Restart a dedicated server once if you changed rituals
