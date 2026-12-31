package com.wuyiba.client;

import com.wuyiba.config.WuYiBaConfig;
import com.wuyiba.data.ShameData;
import com.wuyiba.duel.QteType;
import com.wuyiba.network.DuelEndPayload;
import com.wuyiba.network.DuelSyncPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public final class DuelHudOverlay {
    private DuelHudOverlay() {}

    public static void render(GuiGraphics gui, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        int sw = gui.guiWidth();
        int sh = gui.guiHeight();
        Font font = mc.font;

        // 1) Local player's own permanent shame reminder badge (top-right)
        ShameData ownShame = ClientDuelState.getShameFor(mc.player.getId());
        if (ownShame.hasShame() && !ClientDuelState.isInDuel()) {
            Component text = Component.translatable("wuyiba.hud.shame_indicator",
                    Component.literal("【").append(ownShame.getDisplayComponent()).append("】"));
            int tw = font.width(text);
            int x = sw - tw - 12;
            int y = 10;
            gui.fill(x - 6, y - 4, sw - 6, y + 13, 0xB86A0C0C);
            gui.renderOutline(x - 6, y - 4, tw + 12, 17, 0xFFFFCC33);
            gui.drawString(font, text, x, y, 0xFFFFE047, true);
        }

        // 2) End-of-duel short result banner
        if (!ClientDuelState.isInDuel() && ClientDuelState.endBannerTicks > 0) {
            Component banner = (ClientDuelState.endBannerOutcome == DuelEndPayload.OUTCOME_WIN)
                    ? Component.literal("★ 吴服了！ ★")
                    : Component.literal("✖ 哈不过了！ ✖");
            int color = (ClientDuelState.endBannerOutcome == DuelEndPayload.OUTCOME_WIN) ? 0xFF55FF55 : 0xFFFF5555;
            int bw = font.width(banner);
            int bx = (sw - bw) / 2;
            int by = sh / 3;
            gui.fill(bx - 14, by - 8, bx + bw + 14, by + 16, 0xAA000000);
            gui.drawString(font, banner, bx, by, color, true);
        }

        // 3) Crosshair hover / second-tap prompt when outside duel
        if (!ClientDuelState.isInDuel()) {
            renderHoverHint(gui, font, sw, sh);
            return;
        }

        // 4) Active duel cinematic bars + momentum bar + QTE prompt
        if (WuYiBaConfig.CLIENT.enableCinemaCamera.get()) {
            gui.fill(0, 0, sw, 26, 0xCC000000);
            gui.fill(0, sh - 26, sw, sh, 0xCC000000);
        }

        renderMomentumBar(gui, font, sw);

        if (ClientDuelState.introTicksLeft > 0) {
            Component intro = ClientDuelState.isPvp
                    ? Component.translatable("wuyiba.hud.intro_pvp_banner")
                    : Component.translatable("wuyiba.hud.intro_banner");
            int iw = font.width(intro);
            int ix = (sw - iw) / 2;
            int iy = sh / 2 - 22;
            gui.fill(ix - 16, iy - 8, ix + iw + 16, iy + 18, 0xCC1A0E0E);
            gui.renderOutline(ix - 16, iy - 8, iw + 32, 26, 0xFFFFC83D);
            gui.drawString(font, intro, ix, iy + 1, 0xFFFFE566, true);
        } else {
            renderActiveQte(gui, font, sw, sh);
        }

        // Feedback popup
        if (ClientDuelState.feedbackTicks > 0) {
            String popText = switch (ClientDuelState.feedbackCode) {
                case DuelSyncPayload.FEEDBACK_PERFECT -> "完美老吴！";
                case DuelSyncPayload.FEEDBACK_HIT -> "气势压制！";
                case DuelSyncPayload.FEEDBACK_SLAMMED -> "吃了一记撼地掌！";
                case DuelSyncPayload.FEEDBACK_MISS -> "哈气破音！";
                default -> "";
            };
            if (!popText.isEmpty()) {
                int popColor = (ClientDuelState.feedbackCode == DuelSyncPayload.FEEDBACK_PERFECT
                        || ClientDuelState.feedbackCode == DuelSyncPayload.FEEDBACK_HIT)
                        ? 0xFF66FF88
                        : 0xFFFF5555;
                int pw = font.width(popText);
                gui.drawString(font, popText, (sw - pw) / 2, sh / 2 - 42, popColor, true);
            }
        }

        // Surrender hint in bottom letterbox
        Component surrender = Component.translatable("wuyiba.hud.surrender_hint");
        gui.drawString(font, surrender, (sw - font.width(surrender)) / 2, sh - 17, 0xFFBBBBBB, false);
    }

    private static void renderHoverHint(GuiGraphics gui, Font font, int sw, int sh) {
        if (DoubleTapShiftHandler.isAwaitingSecondTap()) {
            Component confirm = Component.translatable("wuyiba.hud.hint_confirm");
            int cw = font.width(confirm);
            int cx = (sw - cw) / 2;
            int cy = sh / 2 + 16;
            gui.fill(cx - 8, cy - 3, cx + cw + 8, cy + 15, 0xB02B1400);
            gui.drawString(font, confirm, cx, cy, 0xFFFFD84D, true);

            float ratio = DoubleTapShiftHandler.getConfirmRemainingRatio();
            int barW = cw + 12;
            int bx = (sw - barW) / 2;
            gui.fill(bx, cy + 12, bx + barW, cy + 14, 0x80000000);
            gui.fill(bx, cy + 12, bx + Math.round(barW * ratio), cy + 14, 0xFFFFC83D);
        } else if (DoubleTapShiftHandler.isHoveringCat()) {
            Component hint = Component.translatable("wuyiba.hud.hint_hover");
            int hw = font.width(hint);
            int hx = (sw - hw) / 2;
            int hy = sh / 2 + 16;
            gui.fill(hx - 6, hy - 2, hx + hw + 6, hy + 11, 0x88000000);
            gui.drawString(font, hint, hx, hy, 0xFFEFEFEF, true);
        }
    }

    private static void renderMomentumBar(GuiGraphics gui, Font font, int sw) {
        int barW = 220;
        int barH = 14;
        int x = (sw - barW) / 2;
        int y = 34;

        String leftLabel = "你";
        String rightLabel = ClientDuelState.opponentName;
        String timerStr = String.format("%.1fs", Math.max(0, ClientDuelState.remainingTicks) / 20.0f);

        gui.drawString(font, leftLabel, x, y - 12, 0xFF66CCFF, true);
        int rw = font.width(rightLabel);
        int rightColor = ClientDuelState.isKingCat ? 0xFFFFD700 : 0xFFFF7777;
        gui.drawString(font, rightLabel, x + barW - rw, y - 12, rightColor, true);
        gui.drawString(font, timerStr, (sw - font.width(timerStr)) / 2, y - 12, 0xFFFFFFFF, true);

        // Background + split bar
        gui.fill(x - 2, y - 2, x + barW + 2, y + barH + 2, 0xCC000000);
        int split = Math.round(barW * (Mth.clamp(ClientDuelState.momentum, 0, 100) / 100.0f));
        gui.fill(x, y, x + split, y + barH, 0xFF3399FF);
        gui.fill(x + split, y, x + barW, y + barH, ClientDuelState.isKingCat ? 0xFFD98A00 : 0xFFCC3344);
        // Center marker & spark line
        gui.fill(x + barW / 2 - 1, y - 2, x + barW / 2 + 1, y + barH + 2, 0x88FFFFFF);
        gui.fill(x + split - 2, y - 3, x + split + 2, y + barH + 3, 0xFFFFEE55);

        if (ClientDuelState.combo >= 2) {
            Component comboTxt = Component.translatable("wuyiba.hud.combo", ClientDuelState.combo);
            gui.drawString(font, comboTxt, (sw - font.width(comboTxt)) / 2, y + barH + 5, 0xFFFFD84D, true);
        }
    }

    private static void renderActiveQte(GuiGraphics gui, Font font, int sw, int sh) {
        QteType qte = ClientDuelState.activeQte;
        if (qte == null || ClientDuelState.promptSubmitted) {
            return;
        }

        Component promptText = switch (qte) {
            case TILT_LEFT -> Component.translatable("wuyiba.hud.qte.tilt_left");
            case TILT_RIGHT -> Component.translatable("wuyiba.hud.qte.tilt_right");
            case HOLD_LAOWU -> Component.translatable("wuyiba.hud.qte.hold_laowu");
            case PARRY_SLAM -> Component.translatable("wuyiba.hud.qte.parry_slam");
        };

        int boxW = Math.max(210, font.width(promptText) + 32);
        int boxH = (qte == QteType.HOLD_LAOWU) ? 48 : 36;
        int bx = (sw - boxW) / 2;
        int by = sh - 92;

        boolean urgent = (qte == QteType.PARRY_SLAM);
        int bgColor = urgent ? 0xCC5C0D0D : 0xCC111827;
        int borderColor = urgent ? 0xFFFF3333 : 0xFF66CCFF;

        gui.fill(bx, by, bx + boxW, by + boxH, bgColor);
        gui.renderOutline(bx, by, boxW, boxH, borderColor);
        gui.drawString(font, promptText, (sw - font.width(promptText)) / 2, by + 8, urgent ? 0xFFFFE066 : 0xFFFFFFFF, true);

        // Prompt remaining timer bar
        int innerW = boxW - 24;
        int ix = bx + 12;
        float leftRatio = Mth.clamp(1.0f - (float) ClientDuelState.promptElapsedTicks / (float) Math.max(1, ClientDuelState.promptTotalTicks), 0.0f, 1.0f);
        gui.fill(ix, by + 23, ix + innerW, by + 28, 0x88000000);
        gui.fill(ix, by + 23, ix + Math.round(innerW * leftRatio), by + 28, urgent ? 0xFFFF4444 : 0xFF55DDFF);

        // Extra charge zone gauge for HOLD_LAOWU
        if (qte == QteType.HOLD_LAOWU) {
            int gy = by + 33;
            gui.fill(ix, gy, ix + innerW, gy + 8, 0xAA000000);
            int zStart = Math.round(innerW * ClientDuelState.holdZoneStart);
            int zEnd = Math.round(innerW * ClientDuelState.holdZoneEnd);
            gui.fill(ix + zStart, gy, ix + zEnd, gy + 8, 0xFF44DD55);

            int cursor = Math.round(innerW * Mth.clamp(ClientDuelState.holdChargeProgress, 0.0f, 1.0f));
            gui.fill(ix + cursor - 2, gy - 2, ix + cursor + 2, gy + 10, 0xFFFFFFFF);
        }
    }
}
