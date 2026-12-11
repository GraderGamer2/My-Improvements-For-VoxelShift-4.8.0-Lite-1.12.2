package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.VoxelShiftMod;
import com.darkhunter.voxelshift.morph.MorphConfig;
import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphTargets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.SplittableRandom;
import java.util.UUID;

final class MorphPixels {
    private static final long DURATION_NS = 680_000_000L;
    private static final int MAX_TRANSITIONS = 16;
    private static final int PIXEL_COUNT = 96;
    private static final LinkedHashMap<UUID, Transition> ACTIVE = new LinkedHashMap<>();
    private static final int[] FORM_COLORS = {0xC5906E, 0xA4AA78, 0x8AA79A, 0xBE9BC9, 0xC2AE6C, 0x9FB4CC};
    private static final int[] CUBE_CORNERS = {
            2, 6, 7, 3,
            4, 0, 1, 5,
            3, 1, 0, 2,
            6, 4, 5, 7,
            2, 0, 4, 6,
            7, 5, 1, 3
    };
    private static final Pixel[] PIXELS = createPixels();

    private static Tessellator tessellator;
    private static boolean failed;

    private record Pixel(float x, float y, float z, float outX, float outY, float outZ, float size, int shade) {}

    private record Transition(EntityPlayer player, long start, float fromWidth, float fromHeight,
                              float toWidth, float toHeight, int fromColor, int toColor) {
        float progress(long now) {
            return (float) (now - start) / DURATION_NS;
        }
    }

    static void begin(EntityPlayer player, MorphData before, MorphData after, float oldWidth, float oldHeight) {
        var client = Minecraft.getMinecraft();
        if (failed || !MorphConfig.pixelTransitions || client.player == null
                || player.getDistanceSq(client.player) > 64 * 64 || player.isInvisibleToPlayer(client.player)) return;
        if (!ACTIVE.containsKey(player.getUniqueID()) && ACTIVE.size() >= MAX_TRANSITIONS) ACTIVE.pollFirstEntry();
        ACTIVE.put(player.getUniqueID(), new Transition(player, System.nanoTime(), width(oldWidth), height(oldHeight),
                width(player.width), height(player.height), color(before, player), color(after, player)));
    }

    static void clear() {
        ACTIVE.clear();
        failed = false;
    }

    static boolean hidesModel(EntityPlayer player) {
        if (!MorphConfig.pixelTransitions || ACTIVE.isEmpty()) return false;
        var transition = ACTIVE.get(player.getUniqueID());
        return transition != null && transition.player == player && transition.progress(System.nanoTime()) < 0.83F;
    }

    static void renderWorld(float partialTicks) {
        if (ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        ACTIVE.values().removeIf(effect -> effect.player.world != mc.world || effect.progress(now) >= 1.0F);
        if (!MorphConfig.pixelTransitions || ACTIVE.isEmpty() || mc.player == null) return;
        boolean firstPerson = mc.gameSettings.thirdPersonView == 0;
        if (firstPerson && ACTIVE.size() == 1 && ACTIVE.containsKey(mc.player.getUniqueID())) return;
        var camera = mc.getRenderManager();
        try (var ignored = new RenderScope()) {
            BufferBuilder vertices = startDrawing();
            GlStateManager.enableDepth();
            GlStateManager.depthMask(false);
            for (Transition effect : ACTIVE.values()) {
                EntityPlayer player = effect.player;
                if ((firstPerson && player == mc.player) || player.isInvisibleToPlayer(mc.player)) continue;
                double x = lerp(player.lastTickPosX, player.posX, partialTicks) - camera.viewerPosX;
                double y = lerp(player.lastTickPosY, player.posY, partialTicks) - camera.viewerPosY;
                double z = lerp(player.lastTickPosZ, player.posZ, partialTicks) - camera.viewerPosZ;
                drawWorldPixels(vertices, effect, effect.progress(now), x, y, z);
            }
            tessellator.draw();
        } catch (RuntimeException | LinkageError | AssertionError error) {
            disable(error);
        }
    }

    static void renderFirstPerson(int screenWidth, int screenHeight) {
        if (ACTIVE.isEmpty() || !MorphConfig.pixelTransitions) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.currentScreen != null || mc.gameSettings.hideGUI || mc.gameSettings.thirdPersonView != 0) return;
        Transition effect = ACTIVE.get(mc.player.getUniqueID());
        if (effect == null || effect.player != mc.player) return;
        float t = effect.progress(System.nanoTime());
        if (t >= 1.0F) return;

        try (var ignored = new RenderScope()) {
            BufferBuilder vertices = startDrawing();
            GlStateManager.disableDepth();
            GlStateManager.depthMask(false);
            int color = colorAt(effect, t);
            float alpha = alpha(t);
            float spread = (float) Math.sin(Math.PI * t);
            // Use the edges of the view so the block or mob under the crosshair remains legible.
            for (int i = 0; i < PIXELS.length; i += 2) {
                Pixel pixel = PIXELS[i];
                double x = screenWidth * (0.5 + pixel.outX * (0.25 + spread * 0.28));
                double y = screenHeight * (0.5 + pixel.outZ * (0.22 + spread * 0.29) - pixel.y * 0.10);
                double side = Math.max(2, screenHeight * pixel.size * 0.14) * (0.75 + spread * 0.4);
                int opacity = (int) (alpha * 172);
                vertex(vertices, x, y + side, 0, color, pixel.shade, opacity);
                vertex(vertices, x + side, y + side, 0, color, pixel.shade, opacity);
                vertex(vertices, x + side, y, 0, color, pixel.shade, opacity);
                vertex(vertices, x, y, 0, color, pixel.shade, opacity);
            }
            tessellator.draw();
        } catch (RuntimeException | LinkageError | AssertionError error) {
            disable(error);
        }
    }

    private static void drawWorldPixels(BufferBuilder vertices, Transition effect, float t, double x, double y, double z) {
        float smooth = t * t * (3.0F - 2.0F * t);
        double width = lerp(effect.fromWidth, effect.toWidth, smooth);
        double height = lerp(effect.fromHeight, effect.toHeight, smooth);
        double spread = Math.sin(Math.PI * t) * (0.55 + 0.28 * Math.max(width, height));
        int color = colorAt(effect, smooth);
        int opacity = (int) (alpha(t) * 240.0F);
        for (Pixel pixel : PIXELS) {
            double px = x + width * pixel.x + spread * pixel.outX;
            double py = y + height * pixel.y + spread * pixel.outY;
            double pz = z + width * pixel.z + spread * pixel.outZ;
            double half = pixel.size * (0.36 + Math.min(height, 4.0) * 0.17);
            for (int corner : CUBE_CORNERS) {
                vertex(vertices, px + ((corner & 1) == 0 ? -half : half),
                        py + ((corner & 2) == 0 ? -half : half),
                        pz + ((corner & 4) == 0 ? -half : half), color, pixel.shade, opacity);
            }
        }
    }

    private static BufferBuilder startDrawing() {
        if (tessellator == null) tessellator = new Tessellator(16384);
        RenderScope.disableLightmap();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        BufferBuilder vertices = tessellator.getBuffer();
        vertices.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        return vertices;
    }

    private static void vertex(BufferBuilder buffer, double x, double y, double z, int color, int shade, int alpha) {
        int r = ((color >>> 16) & 255) * shade / 255;
        int g = ((color >>> 8) & 255) * shade / 255;
        int b = (color & 255) * shade / 255;
        buffer.pos(x, y, z).color(r, g, b, alpha).endVertex();
    }

    private static Pixel[] createPixels() {
        SplittableRandom rng = new SplittableRandom(0x5630A1L);
        Pixel[] pixels = new Pixel[PIXEL_COUNT];
        for (int i = 0; i < pixels.length; i++) {
            float angle = (float) rng.nextDouble(0, Math.PI * 2);
            float x = (float) Math.cos(angle);
            float z = (float) Math.sin(angle);
            float radial = (float) rng.nextDouble(0.25, 0.50);
            pixels[i] = new Pixel(x * radial, (float) rng.nextDouble(0.08, 0.97), z * radial,
                    x, (float) rng.nextDouble(-0.20, 0.80), z, (float) rng.nextDouble(0.045, 0.14), rng.nextInt(150, 256));
        }
        return pixels;
    }

    private static int color(MorphData form, EntityPlayer player) {
        var target = form.target();
        if (target == null) return FORM_COLORS[0];
        if (target.kind() == com.darkhunter.voxelshift.morph.MorphTarget.Kind.BLOCK) {
            try {
                var block = MorphTargets.block(target);
                if (block != null) {
                    int color = block.state().getMapColor(player.world, player.getPosition()).colorValue;
                    if (color != 0) return color;
                }
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
        return FORM_COLORS[Math.floorMod(target.id().hashCode(), FORM_COLORS.length)];
    }

    private static int colorAt(Transition effect, float fraction) {
        int start = effect.fromColor;
        int end = effect.toColor;
        int r = (int) lerp(start >>> 16, end >>> 16, fraction);
        int g = (int) lerp((start >>> 8) & 255, (end >>> 8) & 255, fraction);
        int b = (int) lerp(start & 255, end & 255, fraction);
        return (r << 16) | (g << 8) | b;
    }

    private static double lerp(double from, double to, float fraction) {
        return from + (to - from) * fraction;
    }

    private static float alpha(float t) {
        return Math.clamp(Math.min(t * 16.0F, (1.0F - t) * 5.0F), 0.0F, 1.0F);
    }

    private static float width(float value) { return Math.clamp(value, 0.28F, 7.0F); }
    private static float height(float value) { return Math.clamp(value, 0.40F, 10.0F); }

    private static void disable(Throwable error) {
        ACTIVE.clear();
        tessellator = null;
        failed = true;
        VoxelShiftMod.LOG.warn("VoxelShift disabled the morph pixel effect after a rendering failure", error);
    }

    private MorphPixels() {}
}
