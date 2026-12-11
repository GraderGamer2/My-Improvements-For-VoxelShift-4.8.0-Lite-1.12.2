package com.darkhunter.voxelshift.client;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

import java.nio.FloatBuffer;

final class RenderScope implements AutoCloseable {
    private static final FloatBuffer COLOR = BufferUtils.createFloatBuffer(4);

    private final int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
    private final int modelViewDepth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
    private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    private final int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
    private final int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
    private final int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
    private final int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
    private final int alphaFunc = GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);
    private final float alphaRef = GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);
    private final boolean alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
    private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
    private final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    private final boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    private final int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    private final int shadeModel = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
    private final boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
    private final boolean rescale = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
    private final boolean colorMaterial = GL11.glIsEnabled(GL11.GL_COLOR_MATERIAL);
    private final boolean light0 = GL11.glIsEnabled(GL11.GL_LIGHT0);
    private final boolean light1 = GL11.glIsEnabled(GL11.GL_LIGHT1);
    private final float lightX = OpenGlHelper.lastBrightnessX;
    private final float lightY = OpenGlHelper.lastBrightnessY;
    private final boolean texture;
    private final int textureId;
    private final float r, g, b, a;

    RenderScope() {
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        textureId = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager.setActiveTexture(activeTexture);
        GL11.glGetFloatv(GL11.GL_CURRENT_COLOR, COLOR);
        r = COLOR.get(0);
        g = COLOR.get(1);
        b = COLOR.get(2);
        a = COLOR.get(3);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
    }

    @Override
    public void close() {
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        int depthNow = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        for (int current = depthNow; current > modelViewDepth; current--) {
            GlStateManager.popMatrix();
        }
        GlStateManager.matrixMode(matrixMode);
        GlStateManager.alphaFunc(alphaFunc, alphaRef);
        GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
        GlStateManager.depthMask(depthMask);
        GlStateManager.depthFunc(depthFunc);
        GlStateManager.shadeModel(shadeModel);
        if (alpha) GlStateManager.enableAlpha(); else GlStateManager.disableAlpha();
        if (blend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
        if (cull) GlStateManager.enableCull(); else GlStateManager.disableCull();
        if (depth) GlStateManager.enableDepth(); else GlStateManager.disableDepth();
        if (lighting) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
        if (rescale) GlStateManager.enableRescaleNormal(); else GlStateManager.disableRescaleNormal();
        if (colorMaterial) GlStateManager.enableColorMaterial(); else GlStateManager.disableColorMaterial();
        if (light0) GlStateManager.enableLight(0); else GlStateManager.disableLight(0);
        if (light1) GlStateManager.enableLight(1); else GlStateManager.disableLight(1);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        if (texture) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
        GlStateManager.bindTexture(textureId);
        GlStateManager.setActiveTexture(activeTexture);
        GlStateManager.resetColor();
        GlStateManager.color(r, g, b, a);
    }
}
