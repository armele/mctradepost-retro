/**
 * Server-side Wishing Well extensions. Register once in NeoForge common setup. Trade Post
 * matches the companion, verifies the well and payment, and dispatches a namespaced effect.
 * For example, inside a common setup listener with parameter {@code event}:
 * <pre>{@code
 * event.enqueueWork(() -> RitualHandlerRegistry.register(
 *     ResourceLocation.parse("example:celebrate"), context -> {
 *         context.showRitualEffect();
 *         return RitualResult.COMPLETED;
 *     }));
 * }</pre>
 * Supply {@code data/example/rituals/festival.json}:
 * <pre>{@code
 * {
 *     "companion_item": "minecraft:firework_rocket",
 *     "companion_item_count": 1,
 *     "coin_type": "mctradepost:mctp_coin",
 *     "coin_cost": 1,
 *     "effect_type": "example:celebrate",
 *     "target": "festival",
 *     "radius": 0
 * }
 * }</pre>
 * JEI uses the shared well image and the definition key
 * {@code ritual.example.festival.description} in {@code assets/example/lang/en_us.json}.
 * Use {@code ritual.<namespace>.<path>.description} with slashes converted to dots.
 * Untranslated registered effects fall back to their effect ID. See {@link
 * com.deathfrog.mctradepost.api.wishingwell.IRitualHandler} for lifecycle rules.
 */
package com.deathfrog.mctradepost.api.wishingwell;
