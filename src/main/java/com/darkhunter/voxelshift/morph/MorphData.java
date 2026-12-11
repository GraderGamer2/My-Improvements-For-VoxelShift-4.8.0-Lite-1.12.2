package com.darkhunter.voxelshift.morph;

import net.minecraft.util.ResourceLocation;

import java.util.Locale;
import java.util.regex.Pattern;

public record MorphData(MorphTarget target, float scale, boolean baby, boolean disguise) {
    public static final float MIN_SCALE = 0.05F;
    public static final float MAX_SCALE = 16.0F;
    public static final int MAX_ID_LENGTH = 128;
    public static final MorphData HUMAN = new MorphData(null, 1.0F, false, false);

    private static final Pattern ENTITY_ID = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");

    public MorphData {
        scale = sanitizeScale(scale);
        baby = target != null && target.kind() == MorphTarget.Kind.LIVING && baby;
        disguise = target != null && target.kind() != MorphTarget.Kind.LIVING && disguise;
    }

    public static ResourceLocation parseKey(String raw) {
        if (raw == null || raw.length() > MAX_ID_LENGTH || !ENTITY_ID.matcher(raw).matches()) {
            return null;
        }
        return new ResourceLocation(raw);
    }

    public static float sanitizeScale(float raw) {
        if (!Float.isFinite(raw) || raw <= 0.0F || Math.abs(raw - 1.0F) <= 0.002F) {
            return 1.0F;
        }
        return Math.clamp(raw, MIN_SCALE, MAX_SCALE);
    }

    public String entityId() {
        return isHuman() ? "" : target.id().toString();
    }

    public ResourceLocation entityKey() {
        return target != null && target.kind() == MorphTarget.Kind.LIVING ? target.id() : null;
    }

    public boolean isHuman() {
        return target == null;
    }

    public boolean isProp() {
        return target != null && target.kind() != MorphTarget.Kind.LIVING;
    }

    public boolean hasCustomScale() {
        return scale != 1.0F;
    }

    public boolean isDefaultHuman() {
        return isHuman() && !hasCustomScale();
    }

    public MorphData withScale(float newScale) {
        return new MorphData(target, newScale, baby, disguise);
    }

    public MorphData withBaby(boolean newBaby) {
        return new MorphData(target, scale, newBaby, disguise);
    }

    public MorphData withDisguise(boolean enabled) {
        return new MorphData(target, scale, baby, enabled);
    }

    public static String formatScale(float scale) {
        return scale >= 10.0F || Math.abs(scale - Math.round(scale)) < 0.02F
                ? String.format(Locale.ROOT, "%.0f", scale)
                : String.format(Locale.ROOT, "%.2f", scale);
    }
}
