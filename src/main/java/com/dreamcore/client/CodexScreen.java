package com.dreamcore.client;

import com.dreamcore.net.ModPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The codex: every reaction the content knows, with the ones this player has solved written out and
 * the rest left as question marks.
 *
 * <p>Knowledge is the only thing a dream produces, so it gets a page of its own rather than a line in
 * chat that scrolls away. Shards are shown as a progress bar because they are the other half of the
 * same idea: what a night did not finish, the next night adds to.
 */
public class CodexScreen extends Screen {

    private static final int BG = 0xFF0A0713;
    private static final int ROW = 0xFF151024;
    private static final int INK = 0xFFF2EDFB;
    private static final int DIM = 0xFFC3BAD6;
    private static final int ACCENT = 0xFFCBAEFF;
    private static final int UNKNOWN = 0xFF7C748F;
    private static final int BORDER = 0x66B69CFF;
    private static final int KNOWN_MARK = 0xFF7CE0B0;
    private static final int ROW_HEIGHT = 26;

    private final ModPayloads.CodexPayload payload;
    private float uiScale = 1.0F;
    private int scroll;

    public CodexScreen(ModPayloads.CodexPayload payload) {
        super(Component.translatable("dreamcore.codex.title"));
        this.payload = payload;
    }

    @Override
    protected void init() {
        uiScale = this.height >= 900 ? 1.5F : this.height >= 640 ? 1.25F : 1.0F;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int viewWidth() {
        return Math.round(this.width / uiScale);
    }

    private int viewHeight() {
        return Math.round(this.height / uiScale);
    }

    private int listTop() {
        return Math.max(62, (int) (viewHeight() * 0.13));
    }

    private int listBottom() {
        return viewHeight() - 52;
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
        scroll = Mth.clamp(scroll, 0, maxScroll());
        graphics.pose().pushPose();
        graphics.pose().scale(uiScale, uiScale, 1.0F);
        int viewWidth = viewWidth();
        int viewHeight = viewHeight();
        int centerX = viewWidth / 2;
        int columnWidth = Math.min((int) (viewWidth * 0.82), 720);
        int left = centerX - columnWidth / 2;

        graphics.drawCenteredString(this.font, Component.translatable("dreamcore.codex.title")
                .withStyle(ChatFormatting.BOLD), centerX, 18, ACCENT);
        graphics.drawCenteredString(this.font, Component.translatable("dreamcore.codex.progress",
                        payload.known(), payload.total(), payload.shards(), payload.shardsPerMemory()),
                centerX, 36, DIM);
        graphics.fill(left, 50, left + columnWidth, 51, BORDER);

        int y = listTop();
        int first = scroll;
        int last = Math.min(payload.entries().size(), first + visibleRows());
        for (int i = first; i < last; i++) {
            ModPayloads.CodexEntry entry = payload.entries().get(i);
            graphics.fill(left, y, left + columnWidth, y + ROW_HEIGHT - 3, ROW);
            int markX = left + 7;
            graphics.fill(markX, y + 8, markX + 6, y + 14, entry.known() ? KNOWN_MARK : 0xFF3A3450);
            Component product = entry.known()
                    ? entry.product().copy().withStyle(ChatFormatting.WHITE)
                    : Component.translatable("dreamcore.codex.hidden");
            graphics.drawString(this.font, product, left + 20, y + 4, entry.known() ? INK : UNKNOWN, true);
            Component detail = Component.translatable("dreamcore.codex.line", entry.aName(), entry.bName(),
                    entry.themeName(), kindName(entry.kind()));
            graphics.drawString(this.font, detail, left + 20, y + 14, entry.known() ? DIM : UNKNOWN, false);
            y += ROW_HEIGHT;
        }
        if (payload.entries().isEmpty()) {
            graphics.drawCenteredString(this.font, Component.translatable("dreamcore.codex.empty"),
                    centerX, listTop() + 12, DIM);
        } else if (scroll > 0 || scroll < maxScroll()) {
            graphics.drawCenteredString(this.font,
                    Component.translatable("dreamcore.codex.scroll", scroll + 1,
                            Math.min(payload.entries().size(), scroll + visibleRows()),
                            payload.entries().size()),
                    centerX, viewHeight - 30, DIM);
        }
        graphics.drawCenteredString(this.font, Component.translatable("dreamcore.codex.close"),
                centerX, viewHeight - 16, 0xFF807894);
        graphics.pose().popPose();
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private Component kindName(String kind) {
        return switch (kind == null ? "" : kind.toUpperCase()) {
            case "COORD" -> Component.translatable("dreamcore.codex.kind.coord");
            case "INTEL" -> Component.translatable("dreamcore.codex.kind.intel");
            default -> Component.translatable("dreamcore.codex.kind.blueprint");
        };
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 265) {
            scroll = Mth.clamp(scroll - 1, 0, maxScroll());
            return true;
        }
        if (keyCode == 264) {
            scroll = Mth.clamp(scroll + 1, 0, maxScroll());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
