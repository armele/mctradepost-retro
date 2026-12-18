# Animal Trainer livestock

Place a JSON file at `data/<namespace>/livestock/<name>.json` in a server datapack or mod. Its ID is `<namespace>:<name>`. Each definition lets the Animal Trainer acquire one animal per successful purchase. No Trade Post Java dependency is required.

## Example

Add `data/example/livestock/yak.json` for a hypothetical mod that supplies both registry entries.

```json
{
  "entity": "example:yak",
  "summoning": {
    "item": "example:wild_grass",
    "count": 16
  },
  "coin_cost": 4,
  "exotic_level": 1
}
```

- The entity factory must create a Minecraft `Animal` that is not a Trade Post working pet. The server creates a temporary instance to check compatibility. The trainer uses the ordinary factory and nearby safe placement. Entities requiring custom initialization may need additional mod support.
- Supply one exact registered item ID and a positive integer count. Tags and alternative ingredients are unsupported.
- Set a positive integer price in trade coins. The trainer uses the marketplace balance.
- Husbandry research is always required. The optional nonnegative integer `exotic_level` defaults to zero.
- Livestock does not occupy pet slots. Its trigger items receive no special treatment as pet food.

## Overrides and conflicts

Override an existing file at the same namespace and path in a higher priority pack. To disable cows, put `{"enabled": false}` in `data/mctradepost/livestock/cow.json`. This leaves existing cows and gathering wishes alone.

Each trigger item selects one offer regardless of count. Working pets reserve their items first. Built-in IDs follow the original order of cow, pig, chicken, sheep, horse, bee, rabbit, armadillo and frog. Other IDs follow in lexical order by full ID. The first valid definition wins. The server logs conflicting, malformed and unresolved entries and skips them individually.

Run `/reload` to apply changes. The server sends the replacement list to connected players and to players on login. Check the server log and the Pet Shop livestock tab in a colony with the necessary research. Clients still need the mods that supply the entities and items.
