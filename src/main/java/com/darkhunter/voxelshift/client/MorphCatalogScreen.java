package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphManager;
import com.darkhunter.voxelshift.morph.MorphTraits;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class MorphCatalogScreen extends GuiScreen {
    private static final Set<String> FAVORITES = new HashSet<String>();
    private static final float[] SCALE_PRESETS = {0.1F, 0.25F, 0.5F, 1.0F, 2.0F, 4.0F, 8.0F};
    private static final UUID PREVIEW_UUID = UUID.nameUUIDFromBytes("voxelshift:lite_preview_112".getBytes());

    private List<ResourceLocation> allCreatures = new ArrayList<ResourceLocation>();
    private final List<ResourceLocation> filtered = new ArrayList<ResourceLocation>();
    private GuiTextField searchBox;
    private int tab = 0;
    private int scrollRow = 0;
    private ResourceLocation selected = null;
    private float draftScale = 1.0F;
    private boolean draftBaby = false;
    private int panelX, panelY, panelW, panelH, gridX, gridY, gridW, gridH;

    @Override
    public void initGui() {
        this.buttonList.clear();
        Minecraft mc = Minecraft.getMinecraft();
        allCreatures = MorphTraits.getAllLivingEntities(mc.world);
        if (mc.player != null) {
            MorphData cur = MorphManager.getClient(mc.player.getUniqueID());
            draftScale = cur.scale();
            draftBaby = cur.baby();
            selected = cur.entityKey();
        }
        panelW = Math.min(440, this.width - 24);
        panelH = Math.min(270, this.height - 24);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        int leftW = (int) (panelW * 0.60F);
        gridX = panelX + 8;
        gridY = panelY + 54;
        gridW = leftW - 12;
        gridH = panelH - 62;

        searchBox = new GuiTextField(100, this.fontRenderer, gridX, panelY + 20, gridW, 14);
        searchBox.setFocused(false);

        String[] tabNames = {"All", "Hostile", "Passive", "Boss", "Fav"};
        int tx = gridX;
        int tw = Math.max(36, (gridW - 6) / tabNames.length);
        for (int i = 0; i < tabNames.length; i++) {
            this.buttonList.add(new GuiButton(10 + i, tx, panelY + 36, tw - 2, 14, tabNames[i]));
            tx += tw;
        }

        int rx = panelX + leftW + 4;
        int rw = panelW - leftW - 12;
        int btnY = panelY + panelH - 72;
        int px = rx;
        int pw = Math.max(18, rw / SCALE_PRESETS.length);
        for (int i = 0; i < SCALE_PRESETS.length; i++) {
            this.buttonList.add(new GuiButton(20 + i, px, btnY, pw - 1, 15, MorphData.formatScale(SCALE_PRESETS[i])));
            px += pw;
        }
        this.buttonList.add(new GuiButton(40, rx, btnY + 18, rw / 2 - 2, 16, "Baby"));
        this.buttonList.add(new GuiButton(41, rx + rw / 2 + 2, btnY + 18, rw / 2 - 2, 16, "Fav"));
        this.buttonList.add(new GuiButton(42, rx, btnY + 38, rw / 2 - 2, 18, "Morph"));
        this.buttonList.add(new GuiButton(43, rx + rw / 2 + 2, btnY + 38, rw / 2 - 2, 18, "Human"));

        rebuildList();
    }

    private void rebuildList() {
        filtered.clear();
        String q = searchBox == null ? "" : searchBox.getText().trim().toLowerCase(Locale.ROOT);
        Minecraft mc = Minecraft.getMinecraft();
        for (ResourceLocation id : allCreatures) {
            MorphTraits.Profile p = MorphTraits.of(id, mc.world);
            if (tab == 1 && p.category != MorphTraits.Category.HOSTILE) continue;
            if (tab == 2 && p.category != MorphTraits.Category.PASSIVE) continue;
            if (tab == 3 && p.category != MorphTraits.Category.BOSS) continue;
            if (tab == 4 && !FAVORITES.contains(id.toString())) continue;
            String nm = MorphTraits.prettyName(id).toLowerCase(Locale.ROOT);
            if (!q.isEmpty() && !nm.contains(q) && !id.toString().toLowerCase(Locale.ROOT).contains(q)) continue;
            filtered.add(id);
        }
        if (selected == null && !filtered.isEmpty()) selected = filtered.get(0);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id >= 10 && button.id < 15) {
            tab = button.id - 10;
            scrollRow = 0;
            rebuildList();
        } else if (button.id >= 20 && button.id < 20 + SCALE_PRESETS.length) {
            draftScale = SCALE_PRESETS[button.id - 20];
            VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_SCALE, "", draftScale, false);
        } else if (button.id == 40) {
            draftBaby = !draftBaby;
            VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_BABY, "", 0.0F, draftBaby);
        } else if (button.id == 41 && selected != null) {
            if (!FAVORITES.remove(selected.toString())) FAVORITES.add(selected.toString());
            rebuildList();
        } else if (button.id == 42 && selected != null) {
            VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_MORPH, selected.toString(), draftScale, draftBaby);
            this.mc.displayGuiScreen(null);
        } else if (button.id == 43) {
            VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_UNMORPH, "", 1.0F, false);
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Gui.drawRect(0, 0, this.width, this.height, 0x99090D16);
        Gui.drawRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xEE0F172A);
        Gui.drawRect(panelX, panelY, panelX + panelW, panelY + 2, 0xFF38BDF8);

        this.fontRenderer.drawStringWithShadow("VoxelShift 4.8.0 Lite  (" + filtered.size() + ")", panelX + 8, panelY + 6, 0xFFF8FAFC);
        searchBox.drawTextBox();

        int cols = 2;
        int cellW = gridW / cols;
        int cellH = 18;
        int visRows = Math.max(1, gridH / cellH);
        int startIdx = scrollRow * cols;
        for (int r = 0; r < visRows; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = startIdx + r * cols + c;
                if (idx >= filtered.size()) break;
                ResourceLocation id = filtered.get(idx);
                int cx = gridX + c * cellW;
                int cy = gridY + r * cellH;
                boolean sel = id.equals(selected);
                boolean hov = mouseX >= cx && mouseX < cx + cellW - 2 && mouseY >= cy && mouseY < cy + cellH - 2;
                int bg = sel ? 0xDD1D4ED8 : (hov ? 0xCC1E293B : 0xAA111827);
                Gui.drawRect(cx, cy, cx + cellW - 2, cy + cellH - 2, bg);
                String label = (FAVORITES.contains(id.toString()) ? "* " : "") + MorphTraits.prettyName(id);
                if (this.fontRenderer.getStringWidth(label) > cellW - 8) {
                    label = this.fontRenderer.trimStringToWidth(label, cellW - 12) + "..";
                }
                this.fontRenderer.drawStringWithShadow(label, cx + 4, cy + 5, 0xFFE2E8F0);
            }
        }

        int leftW = (int) (panelW * 0.60F);
        int rx = panelX + leftW + 4;
        int rw = panelW - leftW - 12;
        int stageY = panelY + 20;
        int stageH = panelH - 98;
        Gui.drawRect(rx, stageY, rx + rw, stageY + stageH, 0xCC0B1120);

        if (selected != null && this.mc.world != null) {
            EntityLivingBase preview = VoxelShiftClient.getOrCreateDummy(PREVIEW_UUID, selected, this.mc.world);
            if (preview != null) {
                if (preview instanceof EntityAgeable) ((EntityAgeable) preview).setGrowingAge(draftBaby ? -24000 : 0);
                else if (preview instanceof EntityZombie) ((EntityZombie) preview).setChild(draftBaby);
                float h = Math.max(0.5F, preview.height);
                float w = Math.max(0.5F, preview.width);
                int pScale = (int) MathHelper.clamp(Math.min((stageH * 0.52F) / h, (rw * 0.42F) / w), 10.0F, 52.0F);
                int pcx = rx + rw / 2;
                int pcy = stageY + stageH - 18;
                try {
                    GuiInventory.drawEntityOnScreen(pcx, pcy, pScale, (float) (pcx - mouseX), (float) (pcy - pScale - mouseY), preview);
                } catch (Throwable ignored) {
                }
            }
            MorphTraits.Profile prof = MorphTraits.of(selected, this.mc.world);
            this.drawCenteredString(this.fontRenderer, MorphTraits.prettyName(selected), rx + rw / 2, stageY + 4, 0xFFFFFFFF);
            this.drawCenteredString(this.fontRenderer, "HP: " + Math.round(prof.maxHealth) + "  Scale: " + MorphData.formatScale(draftScale) + "x", rx + rw / 2, stageY + stageH - 12, 0xFF38BDF8);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        searchBox.mouseClicked(mouseX, mouseY, mouseButton);
        int cols = 2;
        int cellW = gridW / cols;
        int cellH = 18;
        int visRows = Math.max(1, gridH / cellH);
        if (mouseX >= gridX && mouseX < gridX + gridW && mouseY >= gridY && mouseY < gridY + gridH) {
            int c = (mouseX - gridX) / cellW;
            int r = (mouseY - gridY) / cellH;
            if (c >= 0 && c < cols && r >= 0 && r < visRows) {
                int idx = (scrollRow + r) * cols + c;
                if (idx >= 0 && idx < filtered.size()) {
                    ResourceLocation picked = filtered.get(idx);
                    if (picked.equals(selected) && mouseButton == 0) {
                        VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_MORPH, picked.toString(), draftScale, draftBaby);
                        this.mc.displayGuiScreen(null);
                        return;
                    }
                    selected = picked;
                    return;
                }
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (searchBox.textboxKeyTyped(typedChar, keyCode)) {
            scrollRow = 0;
            rebuildList();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int d = Mouse.getEventDWheel();
        if (d != 0) {
            int cols = 2;
            int visRows = Math.max(1, gridH / 18);
            int maxRows = Math.max(0, (filtered.size() + cols - 1) / cols - visRows);
            scrollRow = MathHelper.clamp(scrollRow + (d > 0 ? -1 : 1), 0, maxRows);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
