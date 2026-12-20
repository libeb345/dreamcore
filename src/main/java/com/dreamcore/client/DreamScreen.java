package com.dreamcore.client;

import com.dreamcore.config.DreamConfig;
import com.dreamcore.net.ModPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The dream is read, not played. Dark page, one heading, a few lines that type themselves in, and
 * one decision at the bottom when the dream offers it.
 *
 * Everything is drawn with a drop shadow on an opaque page and scaled up when the GUI gives the
 * window enough room, because a dark background under thin text is where a dream becomes unreadable.
 *
 * <p>Text arrives as components and is resolved here, so the typewriter runs at the pace of the
 * player's own language rather than of whatever the server was built in.
 */
public class DreamScreen extends Screen {

    private static final int BG = 0xFF0A0713;
    private static final int RULE = 0x55B69CFF;
    private static final int INK = 0xFFF2EDFB;
    private static final int DIM = 0xFFC3BAD6;
    private static final int ACCENT = 0xFFCBAEFF;
    private static final int CHOICE = 0xFFE6DDF7;
    private static final int CHOICE_HOVER = 0xFFFFFFFF;
    private static final int CHOICE_FILL = 0x1FFFFFFF;
    private static final int CHOICE_FILL_HOVER = 0x33FFFFFF;
    private static final int CHOICE_BORDER = 0x66B69CFF;
    private static final int CHOICE_BORDER_HOVER = 0xCCD9C8FF;
    private static final int LINE_HEIGHT = 14;
    private static final int LINE_GAP = 8;
    private static final int COLUMN_CAP = 760;

    private final ModPayloads.ScriptPayload payload;
    private final List<int[]> choiceBoxes = new ArrayList<>();
    private int page;
    private long pageStart = System.currentTimeMillis();
    private boolean revealedAll;
    private float uiScale = 1.0F;
    private int hovered = -1;

    public DreamScreen(ModPayloads.ScriptPayload payload) {
        super(Component.translatable("dreamcore.hud.title"));
        this.payload = payload;
    }

    @Override
    protected void init() {
        // GUI scale already handles small windows; only stretch text where there is room to spare.
        uiScale = this.height >= 900 ? 1.5F : this.height >= 640 ? 1.25F : 1.0F;
    }

    private ModPayloads.PageView current() {
        return payload.pages().get(Mth.clamp(page, 0, payload.pages().size() - 1));
    }

    private int charMillis() {
        return Math.max(0, DreamConfig.revealCharMillis());
    }

    private static boolean showPageProgress() {
        return DreamConfig.showPageProgress();
    }

    private int visibleChars() {
        int perChar = charMillis();
        if (perChar == 0 || revealedAll) {
            return Integer.MAX_VALUE;
        }
        return (int) ((System.currentTimeMillis() - pageStart) / perChar);
    }

    private boolean revealed() {
        return visibleChars() >= pageLength();
    }

    private int pageLength() {
        ModPayloads.PageView view = current();
        int total = view.heading().getString().length();
        for (Component line : view.lines()) {
            total += line.getString().length();
        }
        return total;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, BG);
        choiceBoxes.clear();

        graphics.pose().pushPose();
        graphics.pose().scale(uiScale, uiScale, 1.0F);
        int viewWidth = Math.round(this.width / uiScale);
        int viewHeight = Math.round(this.height / uiScale);
        int centerX = viewWidth / 2;
        int columnWidth = Math.min((int) (viewWidth * 0.74), COLUMN_CAP);
        int left = centerX - columnWidth / 2;
        int y = Math.max(20, (int) (viewHeight * 0.12));

        ModPayloads.PageView view = current();
        String heading = reveal(view.heading().getString(), 0);
        if (!heading.isEmpty()) {
            graphics.drawCenteredString(this.font, Component.literal(heading).withStyle(ChatFormatting.BOLD),
                    centerX, y, ACCENT);
        }
        y += LINE_HEIGHT + 8;
        graphics.fill(left, y, left + columnWidth, y + 1, RULE);
        y += LINE_GAP + 2;

        int budget = view.heading().getString().length();
        for (Component line : view.lines()) {
            String full = line.getString();
            String shown = reveal(full, budget);
            budget += full.length();
            for (FormattedCharSequence wrapped : this.font.split(FormattedText.of(shown), columnWidth)) {
                graphics.drawString(this.font, wrapped, left, y, INK, true);
                y += LINE_HEIGHT;
            }
            y += LINE_GAP;
        }

        drawChoices(graphics, view, centerX, viewHeight);

        if (showPageProgress()) {
            Component progress = Component.translatable(
                    payload.deep() ? "dreamcore.hud.progress.deep" : "dreamcore.hud.progress.nap",
                    page + 1, payload.pages().size());
            graphics.drawString(this.font, progress, left, viewHeight - LINE_HEIGHT - 8, DIM, true);
        }
        graphics.pose().popPose();

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawChoices(GuiGraphics graphics, ModPayloads.PageView view, int centerX, int viewHeight) {
        if (view.choices().isEmpty()) {
            Component hint = revealed()
                    ? Component.translatable("dreamcore.hud.continue")
                    : Component.translatable("dreamcore.hud.waiting");
            graphics.drawCenteredString(this.font, hint.copy().withStyle(ChatFormatting.ITALIC),
                    centerX, viewHeight - 70, DIM);
            return;
        }
        int boxHeight = LINE_HEIGHT + 12;
        int firstY = viewHeight - 58 - (view.choices().size() - 1) * (boxHeight + 6);
        for (int i = 0; i < view.choices().size(); i++) {
            String label = view.choices().get(i).getString();
            boolean active = hovered == i;
            int boxWidth = Math.min(this.font.width(label) + 36, 420);
            int boxX = centerX - boxWidth / 2;
            int boxY = firstY + i * (boxHeight + 6);
            graphics.fill(boxX, boxY, boxX + boxWidth, boxY + boxHeight, active ? CHOICE_FILL_HOVER : CHOICE_FILL);
            int border = active ? CHOICE_BORDER_HOVER : CHOICE_BORDER;
            graphics.fill(boxX, boxY, boxX + boxWidth, boxY + 1, border);
            graphics.fill(boxX, boxY + boxHeight - 1, boxX + boxWidth, boxY + boxHeight, border);
            graphics.fill(boxX, boxY, boxX + 1, boxY + boxHeight, border);
            graphics.fill(boxX + boxWidth - 1, boxY, boxX + boxWidth, boxY + boxHeight, border);
            graphics.drawCenteredString(this.font, Component.literal(label), centerX, boxY + 6,
                    active ? CHOICE_HOVER : CHOICE);
            choiceBoxes.add(new int[]{boxX, boxY, boxWidth, boxHeight});
        }
    }

    private String reveal(String text, int offset) {
        int visible = visibleChars() - offset;
        if (visible <= 0) {
            return "";
        }
        return visible >= text.length() ? text : text.substring(0, visible);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        hovered = hitChoice(mouseX, mouseY);
        super.mouseMoved(mouseX, mouseY);
    }

    private int hitChoice(double mouseX, double mouseY) {
        double x = mouseX / uiScale;
        double y = mouseY / uiScale;
        for (int i = 0; i < choiceBoxes.size(); i++) {
            int[] box = choiceBoxes.get(i);
            if (x >= box[0] && x <= box[0] + box[2] && y >= box[1] && y <= box[1] + box[3]) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (!current().choices().isEmpty()) {
            int hit = hitChoice(mouseX, mouseY);
            if (hit >= 0) {
                PacketDistributor.sendToServer(new ModPayloads.ChoicePayload(page, hit));
                advance();
            }
            return true;
        }
        if (!revealed()) {
            revealAll();
            return true;
        }
        advance();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 32 || keyCode == 257 || keyCode == 335) {
            if (!revealed()) {
                revealAll();
                return true;
            }
            if (current().choices().isEmpty()) {
                advance();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void revealAll() {
        revealedAll = true;
    }

    private void advance() {
        if (page + 1 < payload.pages().size()) {
            page++;
            pageStart = System.currentTimeMillis();
            revealedAll = false;
            hovered = -1;
            return;
        }
        PacketDistributor.sendToServer(new ModPayloads.FinishPayload());
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void onClose() {
        PacketDistributor.sendToServer(new ModPayloads.FinishPayload());
        super.onClose();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return DreamConfig.allowEscClose();
    }
}
