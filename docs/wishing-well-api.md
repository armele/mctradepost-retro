# Wishing Well add-ons

Compile against the matching Trade Post jar and its Minecraft, NeoForge and MineColonies dependencies.
For a local development build, put the Trade Post jar in your add-on's `libs` folder and add
`implementation files("libs/mctradepost.jar")` to Gradle's dependencies, adjusting the filename.
Declare `mctradepost` as a required dependency in `META-INF/neoforge.mods.toml` for a dedicated add-on.
Register on both sides so the JEI client recognizes your effect. Keep client classes out of handlers.

## Register an effect

Import the API from `com.deathfrog.mctradepost.api.wishingwell`. Attach the following listener to
your mod event bus with `modBus.addListener(this::commonSetup)`.

```java
private void commonSetup(FMLCommonSetupEvent event)
{
    event.enqueueWork(() -> RitualHandlerRegistry.register(
        ResourceLocation.parse("example:celebrate"), context -> {
            context.showRitualEffect();
            return RitualResult.COMPLETED;
        }));
}
```

The handler instance is shared by every colony and world. Use your own namespace. Registering a
duplicate ID throws during setup. Unqualified effects belong to Trade Post. One handler can serve
many definitions. Registration persists across datapack reloads.

## Supply a ritual

Place this file in `data/example/rituals/events/festival.json`.

```json
{
  "companion_item": "minecraft:firework_rocket",
  "companion_item_count": 1,
  "effect_type": "example:celebrate",
  "target": "festival",
  "radius": 0,
  "coin_cost": 1,
  "coin_type": "mctradepost:mctp_coin",
  "parameters": { "require_player": false }
}
```

Use a unique companion item. Conflicting definitions are disabled together. The coin type is
a registry ID such as `mctradepost:mctp_coin_gold`. Well detection requires a coin even for
zero-cost definitions. Trade Post owns the companion and coin entities throughout execution.
Read their selected companion stacks through `context.companionItems()`. Changes to the copies
do not modify payment.

The optional `parameters` object is synchronized to clients. Keep it small and public.
A class implementing `IRitualHandler` can override `validate(ResourceLocation, IRitualDefinition)`
and throw `IllegalArgumentException` during reload for unsupported targets or invalid parameters.
Use `context.definition().parameters()` to read a copy. The simple example ignores parameters.
To enforce the optional player requirement, add this before the effect in the example.

```java
JsonObject options = context.definition().parameters();
if (options.has("require_player") && options.get("require_player").getAsBoolean()
    && context.offeringPlayerId().isEmpty())
{
    return RitualResult.FAILED;
}
```

Trade Post uses the observed player owner of the required companion stacks. Coin donors do
not count. Automated drops, unresolved owners and detectable mixed contributions produce
an empty ID. Vanilla stack merging can obscure ownership. Treat attribution as best effort
and verify permissions separately. The UUID survives retries. The online player returned by
`offeringPlayer()` can disconnect or change dimensions.

## JEI description

In `assets/example/lang/en_us.json`, supply a plain translation without arguments.

```json
{
  "ritual.example.events.festival.description": "Celebrate the festival at the Wishing Well."
}
```

Use `ritual.<namespace>.<path>.description` from the **definition ID**, replacing path slashes
with dots. The example ID is `example:events/festival`. JEI uses the shared well image.
Translations take precedence over built-in descriptions. Registered effects without a
translation display their effect ID. Unknown effects receive a diagnostic and cannot execute.

## Pending work

Return `PENDING` to escrow payment and retry on a future well scan. For example, to wait
until a game tick deadline, use the following body in `execute`.

```java
final String deadline = "Deadline";
if (!context.pending())
{
    context.data().putLong(deadline, context.startedGameTime() + 200L);
}
if (context.level().getGameTime() < context.data().getLong(deadline))
{
    return RitualResult.PENDING;
}
context.showRitualEffect();
return RitualResult.COMPLETED;
```

- The first attempt is 1. Override `maxAttempts()` (default 6, range 1?100) and
  `retryIntervalTicks()` (default 0, range 0?72000). Trade Post clamps and saves both at
  the first attempt. Intervals are minimums. Loaded wells are scanned every 100 game ticks.
- Store small, serializable progress markers in `context.data()`. Recheck world conditions
  after a restart. Never retain the context, block the server thread or consume payment yourself.
- `COMPLETED` commits payment. Initial failure ejects items. Pending failure, timeout,
  invalidation, removal or definition changes refund escrow. Use `onCancelled` for temporary
  resources created while pending. Cleanup receives the original definition when available.
  A removed handler cannot receive callbacks.
- Runtime exceptions are logged and treated as failures. Make work safe to repeat and defer
  irreversible changes until success. Trade Post cannot undo arbitrary world changes.
