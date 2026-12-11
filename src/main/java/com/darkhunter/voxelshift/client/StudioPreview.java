package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.VoxelShiftMod;
import com.darkhunter.voxelshift.morph.MorphData;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.world.World;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

final class StudioPreview implements AutoCloseable {
    private static final long REFRESH_NS = 33_333_333L;
    private static final int MAX_SIDE = 768;

    private final java.nio.IntBuffer viewport = BufferUtils.createIntBuffer(4);
    private final java.nio.FloatBuffer clearColor = BufferUtils.createFloatBuffer(4);

    private Framebuffer buffer;
    private Tessellator quad;
    private MorphData lastForm;
    private World lastWorld;
    private long lastFrame;
    private boolean drewModel;
    private boolean failed;

    boolean draw(MorphData form, World world, int x, int y, int width, int height, int pixelRatio) {
        if (failed || world == null || width <= 0 || height <= 0 || !OpenGlHelper.isFramebufferEnabled()) return false;

        int pixels = Math.min(pixelRatio * Math.max(width, height), MAX_SIDE);
        int bufferWidth = Math.max(1, width * pixels / Math.max(width, height));
        int bufferHeight = Math.max(1, height * pixels / Math.max(width, height));
        long now = System.nanoTime();
        try {
            if (buffer == null || buffer.framebufferWidth != bufferWidth || buffer.framebufferHeight != bufferHeight
                    || !form.equals(lastForm) || world != lastWorld || now - lastFrame >= REFRESH_NS) {
                renderToBuffer(form, world, bufferWidth, bufferHeight, now);
                lastForm = form;
                lastWorld = world;
                lastFrame = now;
            }
            if (drewModel) drawTexture(x, y, width, height);
            return drewModel;
        } catch (RuntimeException | LinkageError | AssertionError error) {
            failed = true;
            VoxelShiftMod.LOG.warn("VoxelShift could not draw the isolated Studio preview", error);
            return false;
        }
    }

    private void renderToBuffer(MorphData form, World world, int width, int height, long now) {
        int previousFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
        int projectionDepth = GL11.glGetInteger(GL11.GL_PROJECTION_STACK_DEPTH);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        try (var ignored = new RenderScope()) {
            // Clear and draw only into the private color and depth attachments.
            if (scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
            if (buffer == null) {
                buffer = new Framebuffer(width, height, true);
                buffer.setFramebufferColor(0.067F, 0.071F, 0.078F, 1.0F);
                buffer.setFramebufferFilter(GL11.GL_LINEAR);
            } else if (buffer.framebufferWidth != width || buffer.framebufferHeight != height) {
                buffer.createBindFramebuffer(width, height);
            }
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.depthMask(true);
            buffer.framebufferClear();
            buffer.bindFramebuffer(true);
            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.pushMatrix();
            GlStateManager.loadIdentity();
            GlStateManager.ortho(0, width, height, 0, -2048, 2048);
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.loadIdentity();
            GlStateManager.disableFog();
            RenderScope.disableLightmap();
            GlStateManager.enableDepth();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            float yaw = Math.floorMod(now, 12_000_000_000L) * (360.0F / 12_000_000_000L);
            drewModel = MorphRenderer.drawPreview(form, world, width / 2, height * 3 / 4, Math.min(width, height) / 2, yaw);
        } finally {
            int previousMatrix = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            for (int depth = GL11.glGetInteger(GL11.GL_PROJECTION_STACK_DEPTH); depth > projectionDepth; depth--) {
                GlStateManager.popMatrix();
            }
            GlStateManager.matrixMode(previousMatrix);
            if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST); else GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlStateManager.clearColor(clearColor.get(0), clearColor.get(1), clearColor.get(2), clearColor.get(3));
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previousFramebuffer);
            GlStateManager.viewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
        }
    }

    private void drawTexture(int x, int y, int width, int height) {
        if (quad == null) quad = new Tessellator(256);
        try (var ignored = new RenderScope()) {
            RenderScope.disableLightmap();
            GlStateManager.disableFog();
            GlStateManager.disableLighting();
            GlStateManager.disableDepth();
            GlStateManager.disableCull();
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1, 1, 1, 1);
            buffer.bindFramebufferTexture();
            float u = (float) buffer.framebufferWidth / buffer.framebufferTextureWidth;
            float v = (float) buffer.framebufferHeight / buffer.framebufferTextureHeight;
            var vertices = quad.getBuffer();
            vertices.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            vertices.pos(x, y + height, 0).tex(0, 0).endVertex();
            vertices.pos(x + width, y + height, 0).tex(u, 0).endVertex();
            vertices.pos(x + width, y, 0).tex(u, v).endVertex();
            vertices.pos(x, y, 0).tex(0, v).endVertex();
            quad.draw();
        }
    }

    @Override
    public void close() {
        if (buffer != null) {
            int previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
            buffer.deleteFramebuffer();
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
            buffer = null;
        }
        lastForm = null;
        lastWorld = null;
        failed = false;
    }
}
