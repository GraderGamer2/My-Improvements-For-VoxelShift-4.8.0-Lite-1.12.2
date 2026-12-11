package com.darkhunter.voxelshift.morph;

import com.darkhunter.voxelshift.VoxelShiftMod;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

public final class MorphTargets {
    private static final Set<String> BLOCK_ITEM_RENDERERS = Set.of("chest", "trapped_chest", "ender_chest", "standing_banner",
            "wall_banner", "standing_sign", "wall_sign", "bed", "skull", "shulker_box", "white_shulker_box",
            "orange_shulker_box", "magenta_shulker_box", "light_blue_shulker_box", "yellow_shulker_box",
            "lime_shulker_box", "pink_shulker_box", "gray_shulker_box", "silver_shulker_box", "cyan_shulker_box",
            "purple_shulker_box", "blue_shulker_box", "brown_shulker_box", "green_shulker_box", "red_shulker_box",
            "black_shulker_box");

    private static final Map<Item, List<Integer>> ITEM_VARIANTS = new ConcurrentHashMap<>();

    public enum Support { SUPPORTED, SPECIAL_RENDERER, UNSUPPORTED }

    public record Dimensions(float width, float height) {}

    public record BlockVisual(IBlockState state, Support support) {}

    private record ObjectInfo(int lastVariant, Dimensions size) {}

    private static final Dimensions CART = new Dimensions(0.98F, 0.7F);
    private static final Map<String, ObjectInfo> OBJECTS = Map.ofEntries(
            Map.entry("armor_stand", new ObjectInfo(0, new Dimensions(0.5F, 1.975F))),
            Map.entry("boat", new ObjectInfo(5, new Dimensions(1.375F, 0.5625F))),
            Map.entry("minecart", new ObjectInfo(0, CART)),
            Map.entry("chest_minecart", new ObjectInfo(0, CART)),
            Map.entry("furnace_minecart", new ObjectInfo(0, CART)),
            Map.entry("hopper_minecart", new ObjectInfo(0, CART)),
            Map.entry("tnt_minecart", new ObjectInfo(0, CART)),
            Map.entry("item_frame", new ObjectInfo(0, new Dimensions(0.5F, 0.5F))),
            Map.entry("painting", new ObjectInfo(0, new Dimensions(1.0F, 1.0F))),
            Map.entry("falling_block", new ObjectInfo(2, new Dimensions(0.98F, 0.98F))),
            Map.entry("item", new ObjectInfo(0, new Dimensions(0.4F, 0.4F)))
    );

    public static Support support(MorphTarget target) {
        if (isListed(target.id(), MorphConfig.excluded)) {
            return Support.UNSUPPORTED;
        }
        return switch (target.kind()) {
            case LIVING -> target.variant() == 0 && MorphTraits.isSupported(target.id())
                    ? Support.SUPPORTED : Support.UNSUPPORTED;
            case BLOCK -> {
                var visual = block(target);
                yield visual == null ? Support.UNSUPPORTED : visual.support();
            }
            case ITEM -> validItem(target) == null ? Support.UNSUPPORTED : Support.SUPPORTED;
            case OBJECT -> object(target) == null ? Support.UNSUPPORTED : Support.SPECIAL_RENDERER;
        };
    }

    public static BlockVisual block(MorphTarget target) {
        if (target.variant() > 15 || !ForgeRegistries.BLOCKS.containsKey(target.id())) {
            return null;
        }
        Block block = ForgeRegistries.BLOCKS.getValue(target.id());
        if (block == null || block == Blocks.AIR) {
            return null;
        }
        try {
            IBlockState state = block.getStateFromMeta(target.variant());
            if (block.getMetaFromState(state) != target.variant()) {
                if (target.variant() != 0) return null;
                state = block.getDefaultState();
            }
            EnumBlockRenderType renderType = state.getRenderType();
            if (renderType == EnumBlockRenderType.MODEL) {
                return new BlockVisual(state, Support.SUPPORTED);
            }
            if (renderType == EnumBlockRenderType.ENTITYBLOCK_ANIMATED
                    && "minecraft".equals(target.id().getNamespace())
                    && BLOCK_ITEM_RENDERERS.contains(target.id().getPath()) && !blockItem(state).isEmpty()) {
                return new BlockVisual(state, Support.SPECIAL_RENDERER);
            }
            if (renderType == EnumBlockRenderType.LIQUID) {
                return null;
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Legacy metadata converters may reject unused values.
        }
        return null;
    }

    public static ItemStack blockItem(IBlockState state) {
        Block block = state.getBlock();
        Item item = Item.getItemFromBlock(block);
        if (item == Items.AIR) {
            if (block == Blocks.STANDING_BANNER || block == Blocks.WALL_BANNER) item = Items.BANNER;
            else if (block == Blocks.STANDING_SIGN || block == Blocks.WALL_SIGN) item = Items.SIGN;
            else if (block == Blocks.BED) item = Items.BED;
            else if (block == Blocks.SKULL) item = Items.SKULL;
        }
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item, 1, block.damageDropped(state));
    }

    private static Item validItem(MorphTarget target) {
        Item item = ForgeRegistries.ITEMS.getValue(target.id());
        if (item == null || item == Items.AIR
                || target.variant() != 0 && !variants(item).contains(target.variant())) {
            return null;
        }
        return item;
    }

    public static ItemStack item(MorphTarget target) {
        Item item = validItem(target);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, 1, target.variant());
    }

    public static List<Integer> itemVariants(ResourceLocation id) {
        Item item = ForgeRegistries.ITEMS.getValue(id);
        return item == null || item == Items.AIR ? List.of() : variants(item);
    }

    private static List<Integer> variants(Item item) {
        return item.getHasSubtypes() ? ITEM_VARIANTS.computeIfAbsent(item, MorphTargets::discoverItemVariants) : List.of(0);
    }

    private static List<Integer> discoverItemVariants(Item item) {
        var metadata = new TreeSet<Integer>();
        metadata.add(0);
        try {
            var stacks = NonNullList.<ItemStack>create();
            item.getSubItems(CreativeTabs.SEARCH, stacks);
            for (ItemStack stack : stacks) {
                int variant = stack.getMetadata();
                if (stack.getItem() == item && variant >= 0 && variant <= MorphTarget.MAX_VARIANT) {
                    metadata.add(variant);
                }
            }
        } catch (RuntimeException | LinkageError failure) {
            VoxelShiftMod.LOG.debug("VoxelShift could not enumerate variants for {}", item.getRegistryName(), failure);
        }
        return List.copyOf(metadata);
    }

    public static int lastObjectVariant(ResourceLocation id) {
        ObjectInfo object = object(new MorphTarget(MorphTarget.Kind.OBJECT, id, 0));
        return object == null ? -1 : object.lastVariant();
    }

    private static ObjectInfo object(MorphTarget target) {
        ResourceLocation id = target.id();
        if (!ForgeRegistries.ENTITIES.containsKey(id)) {
            return null;
        }
        ObjectInfo adapter = "minecraft".equals(id.getNamespace()) ? OBJECTS.get(id.getPath()) : null;
        if (adapter != null) {
            return target.variant() <= adapter.lastVariant() ? adapter : null;
        }
        if (target.variant() != 0 || !isListed(id, MorphConfig.extraVehicles)) {
            return null;
        }
        Class<? extends Entity> type = EntityList.getClass(id);
        if (type != null && EntityBoat.class.isAssignableFrom(type)) {
            return OBJECTS.get("boat");
        }
        return type != null && EntityMinecart.class.isAssignableFrom(type) ? OBJECTS.get("minecart") : null;
    }

    static Dimensions dimensions(MorphTarget target) {
        return switch (target.kind()) {
            case BLOCK -> {
                BlockVisual visual = block(target);
                if (visual == null) yield new Dimensions(0.9F, 0.9F);
                String name = target.id().getPath();
                if (name.endsWith("slab") && !name.contains("double")) yield new Dimensions(0.95F, 0.5F);
                if (name.endsWith("fence") || name.endsWith("wall")) yield new Dimensions(0.6F, 1.0F);
                if (visual.state().getBlock() == Blocks.CHEST || visual.state().getBlock() == Blocks.TRAPPED_CHEST
                        || visual.state().getBlock() == Blocks.ENDER_CHEST) yield new Dimensions(0.9F, 0.875F);
                yield new Dimensions(0.98F, 1.0F);
            }
            case ITEM -> new Dimensions(0.45F, 0.7F);
            case OBJECT -> {
                var adapter = object(target);
                yield adapter == null ? new Dimensions(0.6F, 0.8F) : adapter.size();
            }
            case LIVING -> throw new IllegalArgumentException("Living forms require a world profile");
        };
    }

    private static boolean isListed(ResourceLocation id, String[] entries) {
        if (entries.length == 0) {
            return false;
        }
        String name = id.toString();
        for (String entry : entries) {
            if (name.equals(entry.trim())) {
                return true;
            }
        }
        return false;
    }

    private MorphTargets() {}
}
