package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.VoxelShiftMod;
import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphTarget;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Set;

final class MorphFavorites {
    private static final int LIMIT = 4096;
    private static final Set<MorphTarget> FAVORITES = new LinkedHashSet<>();
    private static final Set<MorphTarget> VIEW = java.util.Collections.unmodifiableSet(FAVORITES);
    private static boolean loaded;
    private static boolean warned;

    static Set<MorphTarget> get() {
        if (!loaded) {
            loaded = true;
            Path path = file();
            try {
                if (Files.isRegularFile(path) && Files.size(path) <= 1024 * 1024) {
                    try (var lines = Files.lines(path)) {
                        lines.limit(LIMIT).forEach(MorphFavorites::loadLine);
                    }
                }
            } catch (IOException | java.io.UncheckedIOException error) {
                warn(error);
            }
        }
        return VIEW;
    }

    private static void loadLine(String line) {
        String[] fields = line.split("\\t", 3);
        if (fields.length != 3) return;
        var kind = MorphTarget.Kind.fromToken(fields[0]);
        var id = MorphData.parseKey(fields[1]);
        try {
            if (id != null && kind != null) FAVORITES.add(new MorphTarget(kind, id, Integer.parseInt(fields[2])));
        } catch (IllegalArgumentException ignored) {
        }
    }

    static void toggle(MorphTarget target) {
        get();
        if (!FAVORITES.remove(target)) {
            if (FAVORITES.size() >= LIMIT) return;
            FAVORITES.add(target);
        }
        Path path = file();
        Path temporary = null;
        try {
            Files.createDirectories(path.getParent());
            temporary = Files.createTempFile(path.getParent(), "voxelshift-favorites", ".tmp");
            Files.write(temporary, FAVORITES.stream().map(form ->
                    form.kind().token() + "\t" + form.id() + "\t" + form.variant()).toList());
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            warned = false;
        } catch (IOException error) {
            warn(error);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static Path file() {
        return Minecraft.getMinecraft().gameDir.toPath().resolve("config/voxelshift-favorites.txt");
    }

    private static void warn(Exception error) {
        if (!warned) {
            warned = true;
            VoxelShiftMod.LOG.warn("Could not read or save VoxelShift favorites", error);
        }
    }

    private MorphFavorites() {}
}
