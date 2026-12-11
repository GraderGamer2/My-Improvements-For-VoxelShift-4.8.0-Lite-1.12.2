package com.darkhunter.voxelshift.morph;

import net.minecraft.util.ResourceLocation;

public enum MorphSkill {
    ENDER_BLINK("Ender Blink", 30),
    CREEPER_BLAST("Creeper Blast", 90),
    BLAZE_FIREBALL("Blaze Fireball", 25),
    GHAST_FIREBALL("Ghast Fireball", 45),
    WITHER_SKULL("Wither Skull", 25),
    DRAGON_BREATH("Dragon Breath", 45),
    ARROW_SHOT("Arrow Shot", 20),
    SNOWBALL_THROW("Snowball Throw", 12),
    SEISMIC_SLAM("Seismic Slam", 60),
    PREDATOR_LEAP("Predator Leap", 35),
    MEGA_BOUNCE("Mega Bounce", 30),
    WINGBEAT("Wingbeat", 28),
    SWIM_DASH("Swim Dash", 24),
    CHARGE("Charge", 36),
    QUICK_STEP("Quick Step", 24);

    private final String label;
    private final int cooldown;

    MorphSkill(String label, int cooldown) {
        this.label = label;
        this.cooldown = cooldown;
    }

    public String label() {
        return label;
    }

    public int cooldown() {
        return cooldown;
    }

    static MorphSkill forForm(ResourceLocation id, boolean swims, boolean flies, boolean leaps,
                              boolean bounces, boolean heavy, boolean hostile) {
        if ("minecraft".equals(id.getNamespace())) {
            MorphSkill vanilla = switch (id.getPath()) {
                case "enderman" -> ENDER_BLINK;
                case "creeper" -> CREEPER_BLAST;
                case "blaze" -> BLAZE_FIREBALL;
                case "ghast" -> GHAST_FIREBALL;
                case "wither" -> WITHER_SKULL;
                case "ender_dragon" -> DRAGON_BREATH;
                case "skeleton", "stray", "illusion_illager" -> ARROW_SHOT;
                case "snowman" -> SNOWBALL_THROW;
                case "villager_golem" -> SEISMIC_SLAM;
                default -> null;
            };
            if (vanilla != null) return vanilla;
        }
        if (swims) return SWIM_DASH;
        if (flies) return WINGBEAT;
        if (bounces) return MEGA_BOUNCE;
        if (leaps) return PREDATOR_LEAP;
        if (heavy) return CHARGE;
        return hostile ? PREDATOR_LEAP : QUICK_STEP;
    }
}
