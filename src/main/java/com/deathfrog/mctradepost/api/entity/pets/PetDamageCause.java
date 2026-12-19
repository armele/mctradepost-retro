package com.deathfrog.mctradepost.api.entity.pets;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

final class PetDamageCause
{
    static final String UNKNOWN = "unknown cause";

    private PetDamageCause()
    {
    }

    static String resolve(final DamageSource source)
    {
        final Entity attacker = source.getEntity();
        if (attacker instanceof Player)
        {
            return "Player";
        }
        if (attacker != null && !(attacker instanceof Projectile))
        {
            return attacker.getType().getDescription().getString();
        }
        if (attacker instanceof Projectile || source.getDirectEntity() instanceof Projectile)
        {
            return "projectile";
        }
        return source.typeHolder().unwrapKey()
            .map(key -> damageName(key.location()))
            .orElse(UNKNOWN);
    }

    static String damageName(final ResourceLocation type)
    {
        final String path = type.getPath();
        final String readable = path.replace('_', ' ').replace('/', ' ');
        if (!ResourceLocation.DEFAULT_NAMESPACE.equals(type.getNamespace()))
        {
            return readable;
        }
        return switch (path)
        {
            case "in_fire", "on_fire" -> "fire";
            case "drown" -> "drowning";
            case "fall" -> "fall damage";
            case "in_wall" -> "suffocation";
            case "starve" -> "starvation";
            case "freeze" -> "freezing";
            case "fell_out_of_world" -> "the void";
            case "fly_into_wall" -> "a collision";
            case "generic" -> UNKNOWN;
            default -> readable;
        };
    }

    static String description(final String pet, final String cause, final boolean rescued)
    {
        // MineColonies reserves semicolons and ASCII apostrophes in named statistic keys.
        return (pet + (rescued ? " saved from " : " died to ") + cause).replace(';', ',').replace('\'', '’');
    }
}
