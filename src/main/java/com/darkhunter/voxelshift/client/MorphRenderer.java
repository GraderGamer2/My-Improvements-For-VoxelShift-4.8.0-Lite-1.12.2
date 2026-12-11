package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.VoxelShiftMod;
import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphTarget;
import com.darkhunter.voxelshift.morph.MorphTargets;
import com.darkhunter.voxelshift.morph.MorphTraits;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.MinecraftForgeClient;
import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class MorphRenderer {
    private static final BlockRenderLayer[] LAYERS = BlockRenderLayer.values();
    private static final EntityEquipmentSlot[] EQUIPMENT = EntityEquipmentSlot.values();
    private static final EntityBoat.Type[] BOATS = EntityBoat.Type.values();
    private static final int CACHE_LIMIT = 96;

    private static final LinkedHashMap<UUID, Visual> PLAYERS = LinkedHashMap.newLinkedHashMap(CACHE_LIMIT);
    private static final Map<MorphTarget, Boolean> FAILED = new LinkedHashMap<>(CACHE_LIMIT, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<MorphTarget, Boolean> eldest) {
            return size() > CACHE_LIMIT;
        }
    };
    private static int warnings;

    private static Visual preview;
    private static Tessellator blockBuffer;
    private static boolean drawing;

    static void clear() {
        PLAYERS.clear();
        FAILED.clear();
        preview = null;
        warnings = 0;
    }

    static void retain(Set<UUID> players) {
        PLAYERS.keySet().retainAll(players);
    }

    static void invalidate(UUID player) {
        PLAYERS.remove(player);
    }

    static void finishPreview() {
        preview = null;
    }

    static boolean drawPlayer(EntityPlayer player, MorphData form, double x, double y, double z, float partialTicks) {
        if (drawing || FAILED.containsKey(form.target()) || player.isInvisible()) return false;
        UUID id = player.getUniqueID();
        try {
            Visual visual = PLAYERS.get(id);
            if (visual == null || !visual.target.equals(form.target()) || visual.world != player.world) {
                visual = create(form.target(), player.world);
                if (PLAYERS.size() >= CACHE_LIMIT) {
                    PLAYERS.pollFirstEntry();
                }
                PLAYERS.put(id, visual);
            }
            float yaw = player.rotationYaw;
            if (form.disguise() && Math.abs(player.posX - player.prevPosX) + Math.abs(player.posZ - player.prevPosZ) < 0.02) {
                yaw = Math.round(yaw / 90.0F) * 90.0F;
                if (form.target().kind() == MorphTarget.Kind.BLOCK && form.scale() == 1.0F) {
                    x += Math.floor(player.posX) + 0.5 - player.posX;
                    z += Math.floor(player.posZ) + 0.5 - player.posZ;
                }
            }
            int brightness = player.getBrightnessForRender();
            try (var ignored = new RenderScope()) {
                drawing = true;
                GlStateManager.translate(x, y, z);
                GlStateManager.scale(form.scale(), form.scale(), form.scale());
                draw(visual, form.baby(), player, yaw, partialTicks, brightness);
            } finally {
                drawing = false;
            }
            return true;
        } catch (RuntimeException | LinkageError | AssertionError failure) {
            failed(form.target(), failure);
            PLAYERS.remove(id);
            return false;
        }
    }

    static boolean drawPreview(MorphData form, World world, int x, int y, int size, float yaw) {
        if (drawing || world == null || FAILED.containsKey(form.target())) return false;
        try {
            if (preview == null || preview.world != world || !preview.target.equals(form.target())) {
                preview = create(form.target(), world);
            }
            try (var ignored = new RenderScope()) {
                drawing = true;
                GlStateManager.enableDepth();
                GlStateManager.enableRescaleNormal();
                RenderHelper.enableStandardItemLighting();
                GlStateManager.translate(x, y, 120.0F);
                float dimensionalScale = preview.entity == null ? 1.0F
                        : Math.max(1.0F, Math.max(preview.entity.width, preview.entity.height));
                float modelScale = size / dimensionalScale * Math.min(2.5F, (float) Math.sqrt(form.scale()));
                GlStateManager.scale(modelScale, -modelScale, modelScale);
                GlStateManager.rotate(15.0F, 1.0F, 0.0F, 0.0F);
                draw(preview, form.baby(), null, yaw, 1.0F, 0xF000F0);
            } finally {
                drawing = false;
            }
            return true;
        } catch (RuntimeException | LinkageError | AssertionError failure) {
            failed(form.target(), failure);
            preview = null;
            return false;
        }
    }

    private static void failed(MorphTarget target, Throwable failure) {
        if (FAILED.put(target, true) == null && warnings++ < 12) {
            VoxelShiftMod.LOG.warn("VoxelShift will use the normal player renderer for {} {}", target.kind(), target.id(), failure);
        }
    }

    private static Visual create(MorphTarget target, World world) {
        if (MorphTargets.support(target) == MorphTargets.Support.UNSUPPORTED) {
            throw new IllegalArgumentException("Unavailable morph " + target);
        }
        return switch (target.kind()) {
            case LIVING -> entityVisual(target, world, EntityList.createEntityByIDFromName(target.id(), world));
            case BLOCK -> blockVisual(target, world, MorphTargets.block(target));
            case ITEM -> itemVisual(target, world, MorphTargets.item(target));
            case OBJECT -> {
                if ("minecraft".equals(target.id().getNamespace())) {
                    switch (target.id().getPath()) {
                        case "painting" -> { yield entityVisual(target, world, new PreviewPainting(world)); }
                        case "item_frame" -> {
                            yield entityVisual(target, world, new EntityItemFrame(world, BlockPos.ORIGIN, EnumFacing.SOUTH));
                        }
                        case "falling_block" -> {
                            IBlockState state = target.variant() == 2 ? Blocks.GRAVEL.getDefaultState()
                                    : Blocks.SAND.getStateFromMeta(target.variant());
                            yield blockVisual(target, world, new MorphTargets.BlockVisual(state, MorphTargets.Support.SUPPORTED));
                        }
                        case "item" -> { yield itemVisual(target, world, new ItemStack(Items.DIAMOND)); }
                        default -> { }
                    }
                }
                Entity entity = EntityList.createEntityByIDFromName(target.id(), world);
                if (entity instanceof EntityBoat boat) {
                    boat.setBoatType(BOATS[target.variant()]);
                }
                yield entityVisual(target, world, entity);
            }
        };
    }

    private static Visual entityVisual(MorphTarget target, World world, Entity entity) {
        if (entity == null) throw new IllegalArgumentException("Entity constructor returned no form");
        return new Visual(target, world, entity, null, ItemStack.EMPTY, 0);
    }

    private static Visual blockVisual(MorphTarget target, World world, MorphTargets.BlockVisual block) {
        if (block == null) throw new IllegalArgumentException("Block has no render model");
        IBlockState state = block.state();
        if (block.support() == MorphTargets.Support.SPECIAL_RENDERER) {
            return itemVisual(target, world, MorphTargets.blockItem(state));
        }
        int layers = 0;
        for (BlockRenderLayer layer : LAYERS) {
            if (state.getBlock().canRenderInLayer(state, layer)) {
                layers |= 1 << layer.ordinal();
            }
        }
        if (layers == 0) layers = 1 << state.getBlock().getRenderLayer().ordinal();
        return new Visual(target, world, null, state, ItemStack.EMPTY, layers);
    }

    private static Visual itemVisual(MorphTarget target, World world, ItemStack stack) {
        var renderer = Minecraft.getMinecraft().getRenderItem();
        if (stack.isEmpty() || renderer.getItemModelWithOverrides(stack, world, null)
                == renderer.getItemModelMesher().getModelManager().getMissingModel()) {
            throw new IllegalArgumentException("Item has no render model");
        }
        return new Visual(target, world, null, null, stack, 0);
    }

    private static void draw(Visual visual, boolean baby, EntityPlayer player, float yaw, float partial, int light) {
        Minecraft mc = Minecraft.getMinecraft();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 65535, light >>> 16);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        if (visual.entity != null) {
            if (visual.entity instanceof EntityLivingBase entity && visual.target.kind() == MorphTarget.Kind.LIVING) {
                MorphTraits.setBaby(entity, baby);
                if (baby && !entity.isChild()) {
                    float scale = MorphTraits.BABY_FALLBACK_SCALE;
                    GlStateManager.scale(scale, scale, scale);
                }
                if (player != null) {
                    visual.syncLiving(entity, player);
                } else {
                    entity.renderYawOffset = entity.prevRenderYawOffset = yaw;
                    entity.rotationYawHead = entity.prevRotationYawHead = yaw;
                }
            } else if (visual.entity instanceof EntityPainting || visual.entity instanceof EntityItemFrame) {
                GlStateManager.translate(0.0, 0.5, 0.0);
                GlStateManager.rotate(180.0F - yaw, 0.0F, 1.0F, 0.0F);
            }
            var manager = mc.getRenderManager();
            var renderer = manager.getEntityRenderObject(visual.entity);
            if (renderer == null) throw new IllegalArgumentException("Entity has no registered renderer");
            renderer.doRender(visual.entity, 0.0, 0.0, 0.0, yaw, partial);
            return;
        }

        GlStateManager.rotate(180.0F - yaw, 0.0F, 1.0F, 0.0F);
        if (visual.block != null) {
            drawBlock(visual, player, light);
        } else {
            GlStateManager.translate(0.0F, 0.35F, 0.0F);
            float size = visual.target.kind() == MorphTarget.Kind.BLOCK ? 1.1F : 0.72F;
            GlStateManager.scale(size, size, size);
            mc.getRenderItem().renderItem(visual.stack, ItemCameraTransforms.TransformType.FIXED);
        }
    }

    private static void drawBlock(Visual visual, EntityPlayer player, int light) {
        var mc = Minecraft.getMinecraft();
        var dispatcher = mc.getBlockRendererDispatcher();
        var model = dispatcher.getModelForState(visual.block);
        if (model == mc.getRenderItem().getItemModelMesher().getModelManager().getMissingModel()) {
            throw new IllegalArgumentException("Missing baked block model");
        }
        if (blockBuffer == null) blockBuffer = new Tessellator(32768);
        var buffer = blockBuffer.getBuffer();
        visual.access.light = light;
        if (player != null) visual.access.biome = player.world.getBiome(player.getPosition());
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableTexture2D();
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.translate(-0.5, 0.0, -0.5);
        var previous = MinecraftForgeClient.getRenderLayer();
        try {
            for (BlockRenderLayer layer : LAYERS) {
                if ((visual.layers & (1 << layer.ordinal())) == 0) continue;
                ForgeHooksClient.setRenderLayer(layer);
                if (layer == BlockRenderLayer.TRANSLUCENT) {
                    GlStateManager.enableBlend();
                    GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                    GlStateManager.depthMask(false);
                }
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
                try {
                    dispatcher.getBlockModelRenderer().renderModel(visual.access, model, visual.block, BlockPos.ORIGIN,
                            buffer, false, 0L);
                } catch (RuntimeException | LinkageError | AssertionError failure) {
                    buffer.finishDrawing();
                    buffer.reset();
                    throw failure;
                }
                blockBuffer.draw();
            }
        } finally {
            ForgeHooksClient.setRenderLayer(previous);
        }
    }

    private static final class PreviewPainting extends EntityPainting {
        PreviewPainting(World world) {
            super(world);
            art = EnumArt.KEBAB;
            hangingPosition = BlockPos.ORIGIN;
            updateFacingWithBoundingBox(EnumFacing.SOUTH);
        }
    }

    private static final class Visual {
        final MorphTarget target;
        final World world;
        final Entity entity;
        final IBlockState block;
        final ItemStack stack;
        final int layers;
        final BlockSample access;
        final ItemStack[] equipment;
        int syncedTick = Integer.MIN_VALUE;

        Visual(MorphTarget target, World world, Entity entity, IBlockState block, ItemStack stack, int layers) {
            this.target = target;
            this.world = world;
            this.entity = entity;
            this.block = block;
            this.stack = stack;
            this.layers = layers;
            access = block == null ? null : new BlockSample(block);
            equipment = target.kind() == MorphTarget.Kind.LIVING ? new ItemStack[EQUIPMENT.length] : null;
        }

        void syncLiving(EntityLivingBase dummy, EntityPlayer player) {
            if (syncedTick == player.ticksExisted) return;
            syncedTick = player.ticksExisted;
            if (dummy.posX != player.posX || dummy.posY != player.posY || dummy.posZ != player.posZ) {
                dummy.setPosition(player.posX, player.posY, player.posZ);
            }
            dummy.prevPosX = player.prevPosX;
            dummy.prevPosY = player.prevPosY;
            dummy.prevPosZ = player.prevPosZ;
            dummy.lastTickPosX = player.lastTickPosX;
            dummy.lastTickPosY = player.lastTickPosY;
            dummy.lastTickPosZ = player.lastTickPosZ;
            dummy.rotationYaw = player.rotationYaw;
            dummy.prevRotationYaw = player.prevRotationYaw;
            dummy.rotationPitch = player.rotationPitch;
            dummy.prevRotationPitch = player.prevRotationPitch;
            dummy.renderYawOffset = player.renderYawOffset;
            dummy.prevRenderYawOffset = player.prevRenderYawOffset;
            dummy.rotationYawHead = player.rotationYawHead;
            dummy.prevRotationYawHead = player.prevRotationYawHead;
            dummy.limbSwing = player.limbSwing;
            dummy.limbSwingAmount = player.limbSwingAmount;
            dummy.prevLimbSwingAmount = player.prevLimbSwingAmount;
            dummy.swingProgress = player.swingProgress;
            dummy.prevSwingProgress = player.prevSwingProgress;
            dummy.hurtTime = player.hurtTime;
            dummy.maxHurtTime = player.maxHurtTime;
            dummy.deathTime = player.deathTime;
            dummy.ticksExisted = player.ticksExisted;
            dummy.onGround = player.onGround;
            dummy.setSneaking(player.isSneaking());
            for (EntityEquipmentSlot slot : EQUIPMENT) {
                ItemStack current = player.getItemStackFromSlot(slot);
                ItemStack cached = equipment[slot.ordinal()];
                if (cached == null || !ItemStack.areItemStacksEqual(cached, current)) {
                    var snapshot = current.copy();
                    equipment[slot.ordinal()] = snapshot;
                    dummy.setItemStackToSlot(slot, snapshot.copy());
                }
            }
        }
    }

    private static final class BlockSample implements IBlockAccess {
        final IBlockState state;
        int light;
        Biome biome = net.minecraft.init.Biomes.PLAINS;

        BlockSample(IBlockState state) {
            this.state = state;
        }

        @Override public TileEntity getTileEntity(BlockPos pos) { return null; }
        @Override public int getCombinedLight(BlockPos pos, int minimum) { return Math.max(light, minimum << 4); }
        @Override public IBlockState getBlockState(BlockPos pos) { return BlockPos.ORIGIN.equals(pos) ? state : Blocks.AIR.getDefaultState(); }
        @Override public boolean isAirBlock(BlockPos pos) { return !BlockPos.ORIGIN.equals(pos); }
        @Override public Biome getBiome(BlockPos pos) { return biome; }
        @Override public int getStrongPower(BlockPos pos, EnumFacing side) { return 0; }
        @Override public WorldType getWorldType() { return WorldType.DEFAULT; }
        @Override public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean fallback) { return false; }
    }

    private MorphRenderer() {}
}
