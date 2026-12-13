package com.ipoteka.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/** Панель «ДолгоБанк» в левом верхнем углу. */
public final class HudOverlay {
    private static final int GOLD = 0xFFD9A93B;
    private static final int PANEL = 0xB0141B33;

    private HudOverlay() {
    }

    private record Row(String label, String value, int color) {
    }

    public static void render(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.options.hudHidden) return;
        if (mc.getDebugHud().shouldShowDebugHud() || !ClientState.received) return;

        TextRenderer tr = mc.textRenderer;

        long time = mc.world.getTimeOfDay();
        long day = time / 24000L + 1;
        long dayTime = time % 24000L;
        int hours = (int) ((dayTime / 1000L + 6) % 24);
        int minutes = (int) ((dayTime % 1000L) * 60 / 1000L);
        String clock = String.format("День %d · %02d:%02d", day, hours, minutes);

        List<Row> rows = new ArrayList<>();
        rows.add(new Row("Баланс:", ClientState.fmt(ClientState.balance), 0xFF55FF55));
        if (ClientState.debt > 0) {
            rows.add(new Row("Долг:", ClientState.fmt(ClientState.debt), 0xFFFF5555));
        }
        if (ClientState.due > 0) {
            rows.add(new Row("Платёж сегодня:", ClientState.fmt(ClientState.due), 0xFFFFFFFF));
        }
        if (!ClientState.home.isEmpty()) {
            rows.add(new Row("⌂ " + ClientState.home, "", 0xFFAAC4FF));
        }
        if (ClientState.heat > 0) {
            rows.add(new Row("Розыск: " + "★".repeat(Math.min(5, ClientState.heat)), "", 0xFFFF8855));
        }
        if (ClientState.jailLeft > 0) {
            rows.add(new Row("СИЗО: " + ClientState.jailLeft + " с", "", 0xFFFF5555));
        }

        int x = 6;
        int y = 6;
        int w = 150;
        int h = 14 + rows.size() * 11 + 4;

        ctx.fill(x, y, x + w, y + h, PANEL);
        ctx.fill(x, y, x + w, y + 1, GOLD);
        ctx.fill(x, y + h - 1, x + w, y + h, GOLD);
        ctx.fill(x, y, x + 1, y + h, GOLD);
        ctx.fill(x + w - 1, y, x + w, y + h, GOLD);

        ctx.drawText(tr, "ДолгоБанк", x + 5, y + 4, 0xFF6EA8FF, true);
        ctx.drawText(tr, clock, x + w - 5 - tr.getWidth(clock), y + 4, 0xFFFFFFFF, true);

        int ry = y + 16;
        for (Row r : rows) {
            if (!r.value().isEmpty()) {
                ctx.drawText(tr, r.label(), x + 5, ry, 0xFFC8C8D0, false);
                ctx.drawText(tr, r.value(), x + w - 5 - tr.getWidth(r.value()), ry, r.color(), false);
            } else {
                // строка без значения красится целиком
                ctx.drawText(tr, r.label(), x + 5, ry, r.color(), false);
            }
            ry += 11;
        }
    }
}
