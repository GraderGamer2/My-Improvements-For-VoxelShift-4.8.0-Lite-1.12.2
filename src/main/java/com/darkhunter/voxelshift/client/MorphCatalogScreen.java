package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphTarget;
import com.darkhunter.voxelshift.morph.MorphTargets;
import com.darkhunter.voxelshift.morph.MorphTraits;
import com.darkhunter.voxelshift.morph.PlayerMorph;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeSet;

public final class MorphCatalogScreen extends GuiScreen {
    private static final int TEXT = 0xFFE8E8E8;
    private static final int MUTED = 0xFFABADB0;
    private static final int ACCENT = 0xFF38BDF8;
    private static final int CELL_HEIGHT = 19;
    private static final int SCALE_ID = 27;
    private static final int SETTINGS_ID = 28;
    private static final int SCROLLBAR_WIDTH = 7;

    private enum Tab {
        MOBS("Mobs", MorphTarget.Kind.LIVING), BLOCKS("Blocks", MorphTarget.Kind.BLOCK),
        ITEMS("Items", MorphTarget.Kind.ITEM), OBJECTS("Objects", MorphTarget.Kind.OBJECT), FAVORITES("Favorites", null);

        private final String title;
        private final MorphTarget.Kind kind;

        Tab(String title, MorphTarget.Kind kind) {
            this.title = title;
            this.kind = kind;
        }
    }

    private enum Picker { MOD, VARIANT, MOB_GROUP }

    private static final String[] GROUPS = {"All mobs", "Hostile", "Passive", "Boss"};
    private static final Tab[] TABS = Tab.values();

    private final List<MorphCatalogIndex.Entry> filtered = new ArrayList<>();
    private final StudioPreview preview = new StudioPreview();
    private List<String> namespaces = List.of("");
    private List<MorphCatalogIndex.Variant> variants = List.of();
    private Tab tab = Tab.MOBS;
    private MorphTarget selected;
    private MorphCatalogIndex.Entry selection;
    private String namespace = "";
    private int mobGroup;
    private int scroll;
    private int scrollGrab = -1;
    private int gridX, gridY, gridW, gridH, columns;
    private int panelX, panelY, panelW, panelH;
    private int rightX, rightW, previewY, previewH;
    private int pickerScroll;
    private GuiButton modButton, groupButton, variantButton, favoriteButton, morphButton, modeButton;
    private MorphTargets.Support selectionSupport;
    private Picker picker;
    private GuiButton pickerAnchor;
    private GuiTextField search;
    private float draftScale = 1.0F;
    private boolean draftBaby, draftDisguise, initialized;

    @Override
    public void initGui() {
        String query = search == null ? "" : search.getText();
        if (!initialized && mc.player != null) {
            initialized = true;
            var state = PlayerMorph.of(mc.player);
            if (state != null) {
                MorphData form = state.form();
                selected = form.target();
                draftScale = form.scale();
                draftBaby = form.baby();
                draftDisguise = form.disguise();
                if (selected != null) {
                    for (Tab candidate : TABS) {
                        if (candidate.kind == selected.kind()) tab = candidate;
                    }
                }
            }
        }
        picker = null;
        scrollGrab = -1;
        buttonList.clear();
        panelW = Math.min(590, width - 12);
        panelH = Math.min(332, height - 12);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        gridX = panelX + 8;
        gridW = (panelW - 21) * 57 / 100;
        gridY = panelY + 85;
        gridH = panelH - 112;
        columns = gridW >= 150 ? 3 : 2;
        rightX = gridX + gridW + 5;
        rightW = panelX + panelW - 8 - rightX;
        previewY = panelY + 64;
        previewH = panelH - 158;

        addButton(new GuiButton(0, panelX + panelW - 24, panelY + 4, 16, 15, "X"));
        search = new GuiTextField(1, fontRenderer, gridX, panelY + 23, panelW - 16, 14);
        search.setMaxStringLength(100);
        search.setText(query);
        int tabWidth = (panelW - 14) / TABS.length;
        for (Tab candidate : TABS) {
            int index = candidate.ordinal();
            addButton(new GuiButton(10 + index, gridX + tabWidth * index, panelY + 42, tabWidth - 2, 17, candidate.title));
        }
        int filterWidth = (gridW - 3) / 2;
        modButton = addButton(new GuiButton(20, gridX, panelY + 64, filterWidth, 16, ""));
        groupButton = addButton(new GuiButton(21, gridX + filterWidth + 3, panelY + 64, gridW - filterWidth - 3, 16, ""));
        variantButton = addButton(new GuiButton(22, rightX, panelY + panelH - 68, rightW, 15, ""));
        addButton(new ScaleButton(rightX, panelY + panelH - 50, rightW));
        int half = (rightW - 3) / 2;
        modeButton = addButton(new GuiButton(26, rightX, panelY + panelH - 33, rightW, 13, ""));
        favoriteButton = addButton(new GuiButton(23, rightX, panelY + panelH - 18, half, 15, "Favorite"));
        morphButton = addButton(new GuiButton(24, rightX + half + 3, panelY + panelH - 18, rightW - half - 3, 15, "Morph"));
        addButton(new GuiButton(25, gridX, panelY + panelH - 21, Math.min(gridW, 120), 17, "Return to Human"));
        addButton(new GuiButton(SETTINGS_ID, panelX + panelW - 90, panelY + 4, 62, 15, "Settings"));
        variants = List.of();
        reloadTab();
    }

    private List<MorphCatalogIndex.Entry> entries() {
        if (tab != Tab.FAVORITES) return MorphCatalogIndex.list(tab.kind);
        return MorphFavorites.get().stream()
                .filter(target -> MorphTargets.support(target) != MorphTargets.Support.UNSUPPORTED)
                .map(MorphCatalogIndex::entry).toList();
    }

    private void reloadTab() {
        var mods = new TreeSet<String>();
        mods.add("");
        for (var entry : entries()) mods.add(entry.target().id().getNamespace());
        namespaces = List.copyOf(mods);
        if (!mods.contains(namespace)) namespace = "";
        refilter();
    }

    private void refilter() {
        String query = search.getText().trim().toLowerCase(Locale.ROOT);
        filtered.clear();
        for (var entry : entries()) {
            if (!namespace.isEmpty() && !entry.target().id().getNamespace().equals(namespace)) continue;
            if (!entry.search().contains(query)) continue;
            if (tab == Tab.MOBS && mobGroup > 0) {
                if (MorphTraits.category(entry.target().id()).ordinal() != mobGroup - 1) continue;
            }
            filtered.add(entry);
        }
        scroll = Math.clamp(scroll, 0, maxScroll());
        if (selected != null) {
            for (var entry : filtered) {
                if (sameEntry(entry.target(), selected)) {
                    select(entry, selected.variant());
                    return;
                }
            }
        }
        select(filtered.isEmpty() ? null : filtered.getFirst(), filtered.isEmpty() ? 0 : filtered.getFirst().target().variant());
    }

    private boolean sameEntry(MorphTarget left, MorphTarget right) {
        return right != null && left.kind() == right.kind() && left.id().equals(right.id())
                && (tab != Tab.FAVORITES || left.variant() == right.variant());
    }

    private void select(MorphCatalogIndex.Entry entry, int preferredVariant) {
        var previous = selected;
        selection = entry;
        selected = entry == null ? null : new MorphTarget(entry.target().kind(), entry.target().id(), preferredVariant);
        selectionSupport = selected == null ? MorphTargets.Support.UNSUPPORTED : MorphTargets.support(selected);
        if (selected == null || previous == null || previous.kind() != selected.kind() || !previous.id().equals(selected.id())
                || variants.isEmpty()) {
            variants = selected == null ? List.of() : MorphCatalogIndex.variants(selected);
        }
        if (previous != null && selected != null && previous.kind() != selected.kind()) {
            draftBaby = false;
            draftDisguise = false;
        }
        refreshControls();
    }

    private void refreshControls() {
        modButton.displayString = fit("Mod: " + (namespace.isEmpty() ? "All" : namespace) + " v", modButton.width - 6);
        groupButton.visible = tab == Tab.MOBS;
        groupButton.displayString = fit(GROUPS[mobGroup] + " v", groupButton.width - 6);
        morphButton.enabled = selectionSupport != MorphTargets.Support.UNSUPPORTED;
        favoriteButton.enabled = selected != null;
        favoriteButton.displayString = selected != null && MorphFavorites.get().contains(selected) ? "Favorited" : "Favorite";
        modeButton.enabled = selected != null;
        modeButton.displayString = selected == null ? "" : selected.kind() == MorphTarget.Kind.LIVING
                ? (draftBaby ? "Baby: On" : "Baby: Off") : (draftDisguise ? "Disguise: On" : "Disguise: Off");
        variantButton.enabled = variants.size() > 1;
        variantButton.displayString = selected == null ? "Variant" : fit("Variant: " + variantLabel() + " v", rightW - 6);
    }

    private String variantLabel() {
        for (var variant : variants) {
            if (variant.value() == selected.variant()) return variant.name();
        }
        return "Metadata " + selected.variant();
    }

    private int rows() {
        return Math.max(1, gridH / CELL_HEIGHT);
    }

    private int maxScroll() {
        return Math.max(0, (filtered.size() + columns - 1) / columns - rows());
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id >= 10 && button.id < 10 + TABS.length) {
            tab = TABS[button.id - 10];
            scroll = 0;
            reloadTab();
            return;
        }
        switch (button.id) {
            case 0 -> mc.displayGuiScreen(null);
            case 20 -> openPicker(Picker.MOD, button);
            case 21 -> openPicker(Picker.MOB_GROUP, button);
            case 22 -> openPicker(Picker.VARIANT, button);
            case 23 -> {
                if (selected != null) {
                    MorphFavorites.toggle(selected);
                    if (tab == Tab.FAVORITES) reloadTab(); else refreshControls();
                }
            }
            case 24 -> morph();
            case 25 -> {
                VoxelShiftNetwork.sendAction(Action.UNMORPH);
                mc.displayGuiScreen(null);
            }
            case SETTINGS_ID -> mc.displayGuiScreen(VoxelShiftGuiFactory.settings(this));
            case 26 -> {
                if (selected.kind() == MorphTarget.Kind.LIVING) draftBaby = !draftBaby;
                else draftDisguise = !draftDisguise;
                refreshControls();
            }
            default -> { }
        }
    }

    private void morph() {
        if (selected != null && MorphTargets.support(selected) != MorphTargets.Support.UNSUPPORTED) {
            VoxelShiftNetwork.sendMorph(new MorphData(selected, draftScale, draftBaby, draftDisguise));
            mc.displayGuiScreen(null);
        }
    }

    private void openPicker(Picker kind, GuiButton anchor) {
        picker = kind;
        pickerAnchor = anchor;
        pickerScroll = 0;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, width, height, 0xB8111111);
        drawRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xFF1B1C1E);
        drawRect(panelX, panelY, panelX + panelW, panelY + 2, ACCENT);
        fontRenderer.drawStringWithShadow("Universal Morph Studio", gridX, panelY + 8, TEXT);
        search.drawTextBox();
        if (!search.isFocused() && search.getText().isEmpty()) {
            fontRenderer.drawStringWithShadow("Search name, registry ID or mod", gridX + 4, panelY + 26, MUTED);
        }

        drawGrid(mouseX, mouseY);
        drawStage();
        super.drawScreen(mouseX, mouseY, partialTicks);
        GuiButton active = buttonList.get(1 + tab.ordinal());
        drawRect(active.x + 2, active.y + active.height - 2, active.x + active.width - 2, active.y + active.height - 1, ACCENT);
        drawPicker(mouseX, mouseY);
    }

    private void drawGrid(int mouseX, int mouseY) {
        drawRect(gridX, gridY, gridX + gridW, gridY + gridH, 0xFF111214);
        int cellW = (gridW - SCROLLBAR_WIDTH) / columns;
        int limit = Math.min(filtered.size(), (scroll + rows()) * columns);
        var favorites = MorphFavorites.get();
        for (int index = scroll * columns; index < limit; index++) {
            var entry = filtered.get(index);
            int x = gridX + index % columns * cellW;
            int y = gridY + (index / columns - scroll) * CELL_HEIGHT;
            boolean hovered = mouseX >= x && mouseX < x + cellW - 2 && mouseY >= y && mouseY < y + CELL_HEIGHT - 1;
            int color = sameEntry(entry.target(), selected) ? 0xFF345265 : hovered ? 0xFF3A3C3F : 0xFF262729;
            drawRect(x + 1, y + 1, x + cellW - 1, y + CELL_HEIGHT - 1, color);
            String name = favorites.contains(entry.target()) ? "* " + entry.name() : entry.name();
            fontRenderer.drawStringWithShadow(fit(name, cellW - 7), x + 4, y + 5, TEXT);
        }
        int max = maxScroll();
        if (max > 0) {
            int x = gridX + gridW - SCROLLBAR_WIDTH;
            int thumb = StudioScrollbar.thumbHeight(gridH, rows(), max);
            int y = gridY + StudioScrollbar.thumbOffset(gridH - thumb, scroll, max);
            drawRect(x, gridY, gridX + gridW, gridY + gridH, 0xFF303235);
            drawRect(x + 1, y, gridX + gridW - 1, y + thumb, ACCENT);
        } else if (filtered.isEmpty()) {
            fontRenderer.drawStringWithShadow("No matching forms", gridX + 5, gridY + 7, MUTED);
        }
    }

    private void drawStage() {
        drawRect(rightX, previewY, rightX + rightW, previewY + previewH, 0xFF111214);
        if (selected == null) return;
        int ratio = new ScaledResolution(mc).getScaleFactor();
        boolean drew = preview.draw(new MorphData(selected, draftScale, draftBaby, draftDisguise), mc.world,
                rightX, previewY, rightW, previewH, ratio);
        if (!drew) fontRenderer.drawStringWithShadow("Preview unavailable", rightX + 5, previewY + 6, MUTED);
        else if (selectionSupport == MorphTargets.Support.SPECIAL_RENDERER) {
            fontRenderer.drawStringWithShadow("Renderer adapter", rightX + 5, previewY + 5, MUTED);
        }
        int y = previewY + previewH + 2;
        fontRenderer.drawStringWithShadow(fit(selection.name(), rightW - 2), rightX, y, TEXT);
        fontRenderer.drawStringWithShadow(fit("Mod: " + selection.mod(), rightW - 2), rightX, y + 10, MUTED);
    }

    private int pickerSize() {
        return switch (picker) {
            case MOD -> namespaces.size();
            case VARIANT -> variants.size();
            case MOB_GROUP -> GROUPS.length;
        };
    }

    private int pickerRows() {
        return Math.min(6, pickerSize());
    }

    private int pickerY() {
        return Math.min(pickerAnchor.y + pickerAnchor.height, panelY + panelH - 2 - 14 * pickerRows());
    }

    private int pickerWidth() {
        return Math.min(panelW - (pickerAnchor.x - panelX) - 4, Math.max(122, pickerAnchor.width));
    }

    private void drawPicker(int mouseX, int mouseY) {
        if (picker == null) return;
        int x = pickerAnchor.x;
        int y = pickerY();
        int w = pickerWidth();
        drawRect(x, y, x + w, y + 14 * pickerRows(), 0xFF3A3C3F);
        for (int i = 0; i < pickerRows(); i++) {
            int index = i + pickerScroll;
            int rowY = y + i * 14;
            if (mouseX >= x && mouseX < x + w && mouseY >= rowY && mouseY < rowY + 14) {
                drawRect(x + 1, rowY, x + w - 1, rowY + 14, 0xFF345265);
            }
            String label = switch (picker) {
                case MOD -> namespaces.get(index).isEmpty() ? "All mods" : namespaces.get(index);
                case VARIANT -> variants.get(index).name();
                case MOB_GROUP -> GROUPS[index];
            };
            fontRenderer.drawStringWithShadow(fit(label, w - 7), x + 4, rowY + 3, TEXT);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (picker != null) {
            int y = pickerY();
            int x = pickerAnchor.x;
            if (mouseX >= x && mouseX < x + pickerWidth() && mouseY >= y && mouseY < y + 14 * pickerRows()) {
                int index = pickerScroll + (mouseY - y) / 14;
                switch (picker) {
                    case MOD -> { namespace = namespaces.get(index); scroll = 0; refilter(); }
                    case VARIANT -> select(selection, variants.get(index).value());
                    case MOB_GROUP -> { mobGroup = index; scroll = 0; refilter(); }
                }
            }
            picker = null;
            return;
        }
        search.mouseClicked(mouseX, mouseY, button);
        int scrollX = gridX + gridW - SCROLLBAR_WIDTH;
        if (button == 0 && mouseX >= scrollX && mouseX < gridX + gridW && mouseY >= gridY && mouseY < gridY + gridH) {
            int max = maxScroll();
            if (max > 0) {
                int thumb = StudioScrollbar.thumbHeight(gridH, rows(), max);
                int offset = mouseY - gridY - StudioScrollbar.thumbOffset(gridH - thumb, scroll, max);
                scrollGrab = offset >= 0 && offset < thumb ? offset : thumb / 2;
                dragScrollbar(mouseY);
            }
            return;
        }
        if (button == 0 && mouseX >= gridX && mouseX < scrollX && mouseY >= gridY && mouseY < gridY + gridH) {
            int cellW = (gridW - SCROLLBAR_WIDTH) / columns;
            int row = (mouseY - gridY) / CELL_HEIGHT;
            int column = (mouseX - gridX) / cellW;
            int index = (scroll + row) * columns + column;
            if (row < rows() && column < columns && index < filtered.size()) {
                var entry = filtered.get(index);
                select(entry, sameEntry(entry.target(), selected) ? selected.variant() : entry.target().variant());
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private void dragScrollbar(int mouseY) {
        int max = maxScroll();
        int travel = gridH - StudioScrollbar.thumbHeight(gridH, rows(), max);
        scroll = StudioScrollbar.rowAt(mouseY - gridY - scrollGrab, travel, max);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long elapsed) {
        if (button == 0 && scrollGrab >= 0) {
            dragScrollbar(mouseY);
        } else {
            super.mouseClickMove(mouseX, mouseY, button, elapsed);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int button) {
        if (button == 0) scrollGrab = -1;
        super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char character, int keyCode) throws IOException {
        if (picker != null && keyCode == org.lwjgl.input.Keyboard.KEY_ESCAPE) {
            picker = null;
        } else if (search.textboxKeyTyped(character, keyCode)) {
            scroll = 0;
            refilter();
        } else {
            super.keyTyped(character, keyCode);
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int shift = (wheel > 0 ? -1 : 1) * Math.max(1, Math.abs(wheel) / 120);
        if (picker != null) {
            pickerScroll = Math.clamp(pickerScroll + shift, 0, pickerSize() - pickerRows());
        } else {
            scroll = Math.clamp(scroll + shift, 0, maxScroll());
        }
    }

    @Override
    public void onGuiClosed() {
        preview.close();
        MorphRenderer.finishPreview();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private String fit(String label, int width) {
        return fontRenderer.getStringWidth(label) <= width ? label
                : fontRenderer.trimStringToWidth(label, Math.max(0, width - 6)) + "..";
    }

    private final class ScaleButton extends GuiButton {
        private static final double RANGE = Math.log(MorphData.MAX_SCALE / MorphData.MIN_SCALE);
        private boolean dragging;
        private float dragStart;
        private String label = "";

        ScaleButton(int x, int y, int width) {
            super(SCALE_ID, x, y, width, 15, "");
            updateLabel();
        }

        private void updateLabel() {
            label = "Scale: " + String.format(Locale.ROOT, "%.2fx", draftScale);
        }

        private void setFromMouse(int mouseX) {
            double fraction = Math.clamp((mouseX - x - 5) / (double) (width - 10), 0.0, 1.0);
            float value = (float) (MorphData.MIN_SCALE * Math.exp(fraction * RANGE));
            draftScale = Math.abs(value - 1.0F) < 0.045F ? 1.0F : Math.round(value * 100) / 100.0F;
            updateLabel();
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
            super.drawButton(mc, mouseX, mouseY, partialTicks);
            drawCenteredString(fontRenderer, label, x + width / 2, y + 1, TEXT);
            int thumb = x + 5 + (int) ((width - 10) * Math.log(draftScale / MorphData.MIN_SCALE) / RANGE);
            drawRect(x + 5, y + 11, x + width - 4, y + 12, MUTED);
            drawRect(thumb - 1, y + 9, thumb + 2, y + 14, ACCENT);
        }

        @Override
        public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
            dragging = super.mousePressed(mc, mouseX, mouseY);
            if (dragging) {
                dragStart = draftScale;
                setFromMouse(mouseX);
            }
            return dragging;
        }

        @Override
        protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
            if (dragging) setFromMouse(mouseX);
        }

        @Override
        public void mouseReleased(int mouseX, int mouseY) {
            if (!dragging) return;
            dragging = false;
            setFromMouse(mouseX);
            var state = mc.player == null ? null : PlayerMorph.of(mc.player);
            if (draftScale != dragStart && state != null && selected != null && Objects.equals(state.form().target(), selected)) {
                VoxelShiftNetwork.sendScale(draftScale);
            }
        }
    }
}
