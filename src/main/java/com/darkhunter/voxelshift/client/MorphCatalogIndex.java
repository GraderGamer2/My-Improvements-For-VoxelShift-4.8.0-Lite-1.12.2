package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.morph.MorphTarget;
import com.darkhunter.voxelshift.morph.MorphTargets;
import com.darkhunter.voxelshift.morph.MorphTraits;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityList;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class MorphCatalogIndex {
    record Entry(MorphTarget target, String name, String mod, String search) {}
    record Variant(int value, String name) {}

    private static final Map<MorphTarget.Kind, List<Entry>> CATALOG = new EnumMap<>(MorphTarget.Kind.class);

    static void invalidate() {
        CATALOG.clear();
    }

    static List<Entry> list(MorphTarget.Kind kind) {
        return CATALOG.computeIfAbsent(kind, MorphCatalogIndex::index);
    }

    private static List<Entry> index(MorphTarget.Kind kind) {
        var ids = switch (kind) {
            case LIVING -> MorphTraits.catalog();
            case BLOCK -> ForgeRegistries.BLOCKS.getKeys();
            case ITEM -> ForgeRegistries.ITEMS.getKeys();
            case OBJECT -> ForgeRegistries.ENTITIES.getKeys();
        };
        var entries = new ArrayList<Entry>(ids.size());
        for (var id : ids) {
            var target = new MorphTarget(kind, id, 0);
            if (MorphTargets.support(target) != MorphTargets.Support.UNSUPPORTED) {
                entries.add(entry(target));
            }
        }
        entries.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(entry -> entry.target().id().toString()));
        return List.copyOf(entries);
    }

    static Entry entry(MorphTarget target) {
        String name = name(target);
        String mod = modName(target);
        String searchable = (name + " " + target.id() + " " + mod).toLowerCase(Locale.ROOT);
        return new Entry(target, name, mod, searchable);
    }

    private static String modName(MorphTarget target) {
        String namespace = target.id().getNamespace();
        if ("minecraft".equals(namespace)) return "Minecraft";
        var container = Loader.instance().getIndexedModList().get(namespace);
        return container == null ? namespace : container.getName();
    }

    static String name(MorphTarget target) {
        String fallback = MorphTraits.prettyName(target.id());
        try {
            String key = switch (target.kind()) {
                case LIVING, OBJECT -> {
                    String name = EntityList.getTranslationName(target.id());
                    yield name == null ? "" : "entity." + name + ".name";
                }
                case BLOCK -> {
                    var block = ForgeRegistries.BLOCKS.getValue(target.id());
                    yield block == null ? "" : block.getTranslationKey() + ".name";
                }
                case ITEM -> {
                    var item = ForgeRegistries.ITEMS.getValue(target.id());
                    yield item == null ? "" : item.getTranslationKey() + ".name";
                }
            };
            return key.isEmpty() || !I18n.hasKey(key) ? fallback : I18n.format(key);
        } catch (RuntimeException | LinkageError failure) {
            return fallback;
        }
    }

    static List<Variant> variants(MorphTarget target) {
        var result = new ArrayList<Variant>();
        switch (target.kind()) {
            case LIVING -> result.add(new Variant(0, "Default"));
            case BLOCK -> {
                for (int meta = 0; meta <= 15; meta++) {
                    var variant = new MorphTarget(target.kind(), target.id(), meta);
                    var visual = MorphTargets.block(variant);
                    if (visual != null) {
                        result.add(new Variant(meta, meta == 0 ? "Default" : "Metadata " + meta));
                    }
                }
            }
            case ITEM -> {
                for (int meta : MorphTargets.itemVariants(target.id())) {
                    var variant = new MorphTarget(target.kind(), target.id(), meta);
                    var stack = MorphTargets.item(variant);
                    String label = "Metadata " + meta;
                    try {
                        if (!stack.isEmpty()) label = stack.getDisplayName() + " (" + meta + ")";
                    } catch (RuntimeException | LinkageError ignored) {
                    }
                    result.add(new Variant(meta, label));
                }
            }
            case OBJECT -> {
                int lastVariant = MorphTargets.lastObjectVariant(target.id());
                for (int i = 0; i <= lastVariant; i++) {
                    String label = "Default";
                    if ("minecraft:boat".equals(target.id().toString())) {
                        label = switch (i) {
                            case 1 -> "Spruce";
                            case 2 -> "Birch";
                            case 3 -> "Jungle";
                            case 4 -> "Acacia";
                            case 5 -> "Dark oak";
                            default -> "Oak";
                        };
                    } else if ("minecraft:falling_block".equals(target.id().toString())) {
                        label = i == 2 ? "Gravel" : i == 1 ? "Red sand" : "Sand";
                    }
                    result.add(new Variant(i, label));
                }
            }
        }
        return result.isEmpty() ? List.of(new Variant(0, "Default")) : result;
    }

    private MorphCatalogIndex() {}
}
