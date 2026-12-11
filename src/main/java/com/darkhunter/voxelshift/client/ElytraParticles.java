package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.VoxelShiftMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.util.EnumParticleTypes;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class ElytraParticles {
    private static final Particle[] PARTICLES = createParticles();
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static Tessellator tessellator;
    private static boolean failed;

    private static final class State {
        long lastFrameMs;
        long lastFlightMs;
        long lastWornMs;
        boolean worn;
        float blend;
        float stardustAge;
        float smoothSpd = 0.65F;
    }

    private record Particle(float lifeSpeed, float lifeOffset, float driftLat, float driftVert, float driftBack,
                            float latSpeed, float latPhase, float vertSpeed, float vertPhase, float latOffset,
                            float vertOffset, float twinkleSpeed, float twinklePhase, float radius,
                            int red, int green, int blue) {}

    private static Particle[] createParticles() {
        var particles = new Particle[320];
        for (int i = 0; i < particles.length; i++) {
            float h1 = ((i * 73 + 11) % 101) / 101.0F;
            float h2 = ((i * 37 + 19) % 97) / 97.0F;
            float h3 = ((i * 53 + 7) % 89) / 89.0F;
            float h4 = 29.0F / 83.0F;
            float h5 = ((i * 41 + 3) % 79) / 79.0F;
            float h6 = ((i * 67 + 17) % 73) / 73.0F;
            boolean star = h5 > 0.58F;
            int red = star ? 255 : (int) (110 + h1 * 125);
            int green = star ? (h6 > 0.5F ? 250 : 240) : (int) (130 + h2 * 105);
            int blue = star ? (h6 > 0.5F ? 255 : 205) : (int) (155 + h3 * 90);
            particles[i] = new Particle(0.38F + h5 * 0.65F, h1 * 17.3F,
                    (h1 + h6 - 1.0F) * (1.8F + h2 * 2.4F), (h3 + h5 - 1.0F) * (1.4F + h4 * 1.9F),
                    0.35F + (h2 * 0.55F + h6 * 0.45F) * 5.2F,
                    1.0F + h1 * 2.1F, h2 * 41.0F, 1.2F + h4 * 1.9F, h6 * 37.0F,
                    (h2 - 0.5F) * 0.8F, (h3 - 0.5F) * 0.7F,
                    3.5F + h5 * 6.0F, h6 * 47.0F, 0.016F + 0.020F * h6, red, green, blue);
        }
        return particles;
    }

    static void clear() {
        STATES.clear();
        failed = false;
    }

    static void retain(Set<UUID> players) {
        STATES.keySet().retainAll(players);
    }

    private static long milliseconds() {
        return System.nanoTime() / 1_000_000L;
    }

    private static boolean wearing(EntityPlayer player) {
        return player.getItemStackFromSlot(EntityEquipmentSlot.CHEST).getItem() == Items.ELYTRA;
    }

    static void tick(Minecraft mc) {
        long now = milliseconds();
        for (EntityPlayer player : mc.world.playerEntities) {
            if (player.getDistanceSq(mc.player) > 4096.0) continue;
            State state = STATES.computeIfAbsent(player.getUniqueID(), ignored -> new State());
            boolean worn = wearing(player);
            boolean flying = worn && player.isElytraFlying();
            if (worn && !state.worn && now - state.lastWornMs > 500 && !flying) {
                spawn(player, 16, 0.95, false);
            }
            state.worn = worn;
            if (worn) state.lastWornMs = now;
            if (flying) spawn(player, 6, 4.4, true);
        }
    }

    private static void spawn(EntityPlayer player, int count, double span, boolean trailing) {
        var random = player.getRNG();
        for (int i = 0; i < count; i++) {
            double x = (random.nextDouble() - 0.5) * span;
            double y = trailing ? (random.nextDouble() - 0.5) * 3.0 + 0.6 : 0.55 + random.nextDouble() * 0.95;
            double z = (random.nextDouble() - 0.5) * span;
            double trail = trailing ? 0.6 + random.nextDouble() * 2.4 : 0.0;
            player.world.spawnParticle(EnumParticleTypes.END_ROD, player.posX + x - player.motionX * trail,
                    player.posY + y - player.motionY * trail, player.posZ + z - player.motionZ * trail,
                    trailing ? (random.nextDouble() - 0.5) * 0.06 : x * 0.08,
                    trailing ? (random.nextDouble() - 0.5) * 0.05 : 0.03,
                    trailing ? (random.nextDouble() - 0.5) * 0.06 : z * 0.08);
        }
    }

    static boolean render(EntityPlayer player, double x, double y, double z) {
        if (failed || player.isInvisible()) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (player == mc.player && mc.gameSettings.thirdPersonView == 0 && mc.currentScreen == null) return false;
        boolean flying = player.isElytraFlying() && wearing(player);
        State est = STATES.get(player.getUniqueID());
        if (est == null) {
            if (!flying) return false;
            est = new State();
            STATES.put(player.getUniqueID(), est);
        }
        long now = milliseconds();
        float dt = est.lastFrameMs == 0 ? 0.016F : Math.clamp((now - est.lastFrameMs) * 0.001F, 0.0F, 0.05F);
        est.lastFrameMs = now;
        if (flying) est.lastFlightMs = now;
        boolean dissolving = flying || !player.onGround && est.lastFlightMs != 0 && now - est.lastFlightMs < 400;
        est.blend = dissolving ? Math.min(1.0F, est.blend + dt / 0.38F) : Math.max(0.0F, est.blend - dt / 0.58F);
        est.stardustAge += dt * (dissolving ? 0.46F + 0.34F * est.smoothSpd : 0.25F);
        if (est.blend <= 0.01F) return false;

        try (var ignored = new RenderScope()) {
            GlStateManager.translate(x, y, z);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            if (tessellator == null) tessellator = new Tessellator(65536);
            drawCloud(player, est, (now % 1_000_000L) * 0.001F);
            return est.blend >= 0.22F;
        } catch (RuntimeException | LinkageError | AssertionError failure) {
            failed = true;
            VoxelShiftMod.LOG.warn("VoxelShift Elytra effect disabled for this world after a rendering failure", failure);
            return false;
        }
    }

    private static void drawCloud(EntityPlayer player, State est, float timeSec) {
        var bb = tessellator.getBuffer();
        bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        float vx = (float) player.motionX, vy = (float) player.motionY, vz = (float) player.motionZ;
        float spd = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        est.smoothSpd = est.smoothSpd * 0.95F + Math.min(2.0F, Math.max(0.30F, spd)) * 0.05F;
        float fx = spd > 0.05F ? vx / spd : 0.0F;
        float fy = spd > 0.05F ? vy / spd : -0.15F;
        float fz = spd > 0.05F ? vz / spd : 1.0F;
        float rx = -fz, rz = fx;
        float rLen = (float) Math.sqrt(rx * rx + rz * rz);
        if (rLen < 0.001F) { rx = 1.0F; rz = 0.0F; } else { rx /= rLen; rz /= rLen; }
        float ux = -rz * fy;
        float uy = rz * fx - rx * fz;
        float uz = rx * fy;
        float scatter = est.blend;
        float age = est.stardustAge;
        float trailScale = 0.85F + 0.22F * est.smoothSpd;
        for (Particle particle : PARTICLES) {
            float life = (age * particle.lifeSpeed + particle.lifeOffset) % 1.0F;
            if (life < 0.0F) life += 1.0F;
            float wLat = (float) Math.sin(timeSec * particle.latSpeed + particle.latPhase) * 0.36F;
            float wVert = (float) Math.cos(timeSec * particle.vertSpeed + particle.vertPhase) * 0.32F;
            float motion = 0.2F + life * 0.85F;
            float lat = (particle.latOffset + particle.driftLat * life + wLat * motion) * scatter;
            float vert = (particle.vertOffset + particle.driftVert * life + wVert * motion) * scatter;
            float back = particle.driftBack * trailScale * life * scatter;
            float cx = -fx * back + rx * lat + ux * vert;
            float cy = 0.75F - fy * back + uy * vert;
            float cz = -fz * back + rz * lat + uz * vert;
            float twinkle = 0.58F + 0.42F * (float) Math.sin(timeSec * particle.twinkleSpeed + particle.twinklePhase);
            float env = Math.min(1.0F, life / 0.12F) * Math.min(1.0F, Math.max(0.0F, (1.0F - life) / 0.25F));
            float h = particle.radius * (0.76F + 0.32F * twinkle);
            int aCol = (int) (240.0F * Math.min(1.0F, Math.max(0.0F, env * scatter * (0.70F + 0.30F * twinkle))));
            if (aCol <= 8) continue;
            float x0 = cx - h, x1 = cx + h, y0 = cy - h, y1 = cy + h, z0 = cz - h, z1 = cz + h;
            bb.pos(x0, y1, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y1, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y1, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y1, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y0, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y0, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y0, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y0, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y1, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y0, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y0, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y1, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y1, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y0, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y0, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y1, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y1, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y0, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y0, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x0, y1, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y1, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y0, z1).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y0, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
            bb.pos(x1, y1, z0).color(particle.red, particle.green, particle.blue, aCol).endVertex();
        }
        tessellator.draw();
    }

    private ElytraParticles() {}
}
