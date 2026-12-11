package com.darkhunter.voxelshift.morph;

import net.minecraft.util.ResourceLocation;

import java.util.Objects;

public record MorphTarget(Kind kind, ResourceLocation id, int variant) {
    public static final int MAX_VARIANT = 32766;

    public MorphTarget {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(id);
        if (variant < 0 || variant > MAX_VARIANT) {
            throw new IllegalArgumentException("Morph variant out of range");
        }
    }

    public enum Kind {
        LIVING("mob", 1),
        BLOCK("block", 2),
        ITEM("item", 3),
        OBJECT("object", 4);

        private final String token;
        private final int wireId;

        Kind(String token, int wireId) {
            this.token = token;
            this.wireId = wireId;
        }

        public String token() {
            return token;
        }

        public int wireId() {
            return wireId;
        }

        public static Kind fromToken(String token) {
            return switch (token) {
                case "mob" -> LIVING;
                case "block" -> BLOCK;
                case "item" -> ITEM;
                case "object" -> OBJECT;
                default -> null;
            };
        }

        public static Kind fromWire(int wireId) {
            return switch (wireId) {
                case 1 -> LIVING;
                case 2 -> BLOCK;
                case 3 -> ITEM;
                case 4 -> OBJECT;
                default -> null;
            };
        }
    }
}
