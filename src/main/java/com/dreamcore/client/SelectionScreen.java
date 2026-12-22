package com.dreamcore.client;

import com.dreamcore.config.DreamConfig;
import com.dreamcore.net.ModPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The pillow conversation before the dream: pick up to N memories, decide whether to sleep deep,
 * then lie down.
 *
 * <p>Deliberately plain — a list you can read at a glance, a checkbox per row, three buttons. The
 * screen is opened by falling asleep (or by {@code /dream choose}) and the server owns the truth:
 * this only sends a list of ids back.
 */
public class SelectionScreen extends Screen {

    private static final int BG = 0xFF0A0713;
    private static final int ROW = 0xFF151024;
    private static final int ROW_HOVER = 0xFF1E1736;
    private static final int INK = 0xFFF2EDFB;
    private static final int DIM = 0xFFC3BAD6;
    private static final int ACCENT = 0xFFCBAEFF;
    private static final int CHECK = 0xFF7CE0B0;
    private static final int BORDER = 0x66B69CFF;
    private static final int BUTTON = 0xFF241C3C;
    private static final int BUTTON_HOVER = 0xFF3A2C5E;
    private static final int ROW_HEIGHT = 22;

    private final ModPayloads.OfferPayload payload;
    private final Set<String> selected = new LinkedHashSet<>();
    private final List<int[]> rowBoxes = new ArrayList<>();
    private float uiScale = 1.0F;
    private int scroll;
    private int hoveredRow = -1;
    private int hoveredButton = -1;
    private boolean deep;
    private int[] confirmBox;
    private int[] autoBox;
    private int[] deepBox;

    public SelectionScreen(ModPayloads.OfferPayload payload) {
        super(Component.translatable("dreamcore.select.title"));
        this.payload = payload;
        this.deep = payload.deepSuggested() && payload.deepAvailable();
        for (ModPayloads.OfferEntry entry : payload.entries()) {
            if (selected.size() >= payload.slots()) {
                break;
            }
            selected.add(entry.id());
        }
    }

    @Override
    protected void init() {
        uiScale = this.height >= 900 ? 1.5F : this.height >= 640 ? 1.25F : 1.0F;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    private int viewWidth() {
        return Math.round(this.width / uiScale);
    }

    private int viewHeight() {
        return Math.round(this.height / uiScale);
    }

    private int listTop() {
        return Math.max(54, (int) (viewHeight() * 0.12));
    }

    private int listBottom() {
        return viewHeight() - 92;
    }

    private int visibleRows() {
        return Math.max(1, (listBottom() - listTop()) / ROW_HEIGHT);
    }

    private int maxScroll() {
        return Math.max(0, payload.entries().size() - visibleRows());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, BG);
        rowBoxes.clear();
        scroll = Mth.clamp(scroll, 0, maxScroll());
        graphics.pose().pushPose();
        graphics.pose().scale(uiScale, uiScale, 1.0F);
        int viewWidth = viewWidth();
        int viewHeight = viewHeight();
        int centerX = viewWidth / 2;
        int columnWidth = Math.min((int) (viewWidth * 0.78), 640);
        int left = centerX - columnWidth / 2;
        int y = 20;

        graphics.drawCenteredString(this.font, Component.translatable("dreamcore.select.title")
                .withStyle(ChatFormatting.BOLD), centerX, y, ACCENT);
        y += 18;
        graphics.drawCenteredString(this.font, Component.translatable("dreamcore.select.slots",
                selected.size(), payload.slots()), centerX, y, DIM);
        graphics.fill(left, y + 14, left + columnWidth, y + 15, BORDER);
        y = listTop();

        int first = scroll;
        int last = Math.min(payload.entries().size(), first + visibleRows());
        for (int i = first; i < last; i++) {
            ModPayloads.OfferEntry entry = payload.entries().get(i);
            boolean picked = selected.contains(entry.id());
            boolean hover = hoveredRow == i;
            graphics.fill(left, y, left + columnWidth, y + ROW_HEIGHT - 2, hover ? ROW_HOVER : ROW);
            int boxX = left + 6;
            int boxY = y + 5;
            graphics.fill(boxX, boxY, boxX + 10, boxY + 10, picked ? CHECK : 0x33000000);
            graphics.fill(boxX, boxY, boxX + 10, boxY + 1, BORDER);
            graphics.fill(boxX, boxY + 9, boxX + 10, boxY + 10, BORDER);
            graphics.fill(boxX, boxY, boxX + 1, boxY + 10, BORDER);
            graphics.fill(boxX + 9, boxY, boxX + 10, boxY + 10, BORDER);
            graphics.drawString(this.font, entry.name(), left + 24, y + 6, picked ? INK : DIM, true);
            Component detail = Component.translatable("dreamcore.select.entry", entry.affinity(),
                    entry.strength(), entry.uses());
            int width = this.font.width(detail);
            graphics.drawString(this.font, detail, left + columnWidth - width - 8, y + 6,
                    picked ? DIM : 0xFF807894, false);
            rowBoxes.add(new int[]{left, y, columnWidth, ROW_HEIGHT - 2, i});
            y += ROW_HEIGHT;
        }

        drawFooter(graphics, left, columnWidth, viewHeight, centerX);
        graphics.pose().popPose();
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawFooter(GuiGraphics graphics, int left, int columnWidth, int viewHeight, int centerX) {
        int deepY = viewHeight - 84;
        deepBox = new int[]{left, deepY, columnWidth, 18};
        Component deepLabel = payload.deepAvailable()
                ? Component.translatable("dreamcore.select.deep", payload.drowsiness(), payload.threshold())
                : Component.translatable("dreamcore.select.deep_locked", payload.threshold());
        int deepColor = payload.deepAvailable() ? (deep ? ACCENT : DIM) : 0xFF6B6480;
        graphics.drawString(this.font, Component.literal(deep ? "[x] " : "[ ] ").append(deepLabel),
                left, deepY, deepColor, true);

        int buttonWidth = Math.min(160, (columnWidth - 12) / 2);
        int buttonY = viewHeight - 58;
        confirmBox = new int[]{centerX - buttonWidth - 6, buttonY, buttonWidth, 22};
        autoBox = new int[]{centerX + 6, buttonY, buttonWidth, 22};
        drawButton(graphics, confirmBox, Component.translatable("dreamcore.select.confirm"), hoveredButton == 0);
        drawButton(graphics, autoBox, Component.translatable("dreamcore.select.auto"), hoveredButton == 1);
        if (scroll > 0 || scroll < maxScroll()) {
            graphics.drawCenteredString(this.font,
                    Component.translatable("dreamcore.select.scroll", scroll + 1,
                            Math.min(payload.entries().size(), scroll + visibleRows()),
                            payload.entries().size()),
                    centerX, viewHeight - 26, DIM);
        }
    }

    private void drawButton(GuiGraphics graphics, int[] box, Component label, boolean hover) {
        graphics.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], hover ? BUTTON_HOVER : BUTTON);
        graphics.fill(box[0], box[1], box[0] + box[2], box[1] + 1, BORDER);
        graphics.fill(box[0], box[1] + box[3] - 1, box[0] + box[2], box[1] + box[3], BORDER);
        graphics.drawCenteredString(this.font, label, box[0] + box[2] / 2, box[1] + 7, INK);
    }

    private int hit(double mouseX, double mouseY) {
        double x = mouseX / uiScale;
        double y = mouseY / uiScale;
        for (int[] box : rowBoxes) {
            if (x >= box[0] && x <= box[0] + box[2] && y >= box[1] && y <= box[1] + box[3]) {
                return box[4];
            }
        }
        return -1;
    }

    private boolean inBox(int[] box, double mouseX, double mouseY) {
        if (box == null) {
            return false;
        }
        double x = mouseX / uiScale;
        double y = mouseY / uiScale;
        return x >= box[0] && x <= box[0] + box[2] && y >= box[1] && y <= box[1] + box[3];
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        hoveredRow = hit(mouseX, mouseY);
        hoveredButton = inBox(confirmBox, mouseX, mouseY) ? 0 : inBox(autoBox, mouseX, mouseY) ? 1 : -1;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (inBox(confirmBox, mouseX, mouseY)) {
            confirm();
            return true;
        }
        if (inBox(autoBox, mouseX, mouseY)) {
            send(true);
            return true;
        }
        if (inBox(deepBox, mouseX, mouseY) && payload.deepAvailable()) {
            deep = !deep;
            return true;
        }
        int row = hit(mouseX, mouseY);
        if (row >= 0) {
            String id = payload.entries().get(row).id();
            if (!selected.remove(id) && selected.size() < payload.slots()) {
                selected.add(id);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) {
            confirm();
            return true;
        }
        if (keyCode == 84) {
            if (payload.deepAvailable()) {
                deep = !deep;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void confirm() {
        if (selected.isEmpty() && !DreamConfig.allowEmptyDream()) {
            return;
        }
        send(false);
    }

    private void send(boolean auto) {
        PacketDistributor.sendToServer(new ModPayloads.PickedPayload(List.copyOf(selected), deep, auto, false));
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void onClose() {
        // Escape means "no dream tonight"; the server drops its pending picker on this packet.
        PacketDistributor.sendToServer(new ModPayloads.PickedPayload(List.of(), deep, false, true));
        super.onClose();
    }
}
