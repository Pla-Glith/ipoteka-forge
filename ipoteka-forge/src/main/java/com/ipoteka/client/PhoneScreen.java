package com.ipoteka.client;

import com.ipoteka.IpotekaMod;
import com.ipoteka.Property;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;

/** Экран смартфона: приложения банка, ипотеки, казино, такси и т.д. */
public class PhoneScreen extends Screen {
    private enum Page { HOME, BANK, MORTGAGE, CASINO, CHICKENS, SHADY, TAXI }

    private static final int W = 160;
    private static final int H = 250;

    private Page page = Page.HOME;
    private int chicken = 1;
    private int px;
    private int py;

    public PhoneScreen() {
        super(Text.literal("Смартфон"));
    }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = (height - H) / 2;
        build();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ---------- построение страниц ----------

    private void go(Page p) {
        page = p;
        build();
    }

    private void build() {
        clearChildren();
        switch (page) {
            case HOME -> {
                btn(0, "Банк и займы", () -> go(Page.BANK));
                btn(1, "Жильё и ипотека", () -> go(Page.MORTGAGE));
                btn(2, "Казино", () -> go(Page.CASINO));
                btn(3, "Подработка (Пятёрочка)", () -> cmd("bank work"));
                btn(4, "Тёмные дела", () -> go(Page.SHADY));
                btn(5, "Такси", () -> go(Page.TAXI));
                btn(6, "Адвокат (залог 20 000)", () -> cmd("bank bail"));
            }
            case BANK -> {
                btn(0, "Займ 5 000 ₽", () -> cmd("bank loan take 5000"));
                btn(1, "Займ 15 000 ₽", () -> cmd("bank loan take 15000"));
                btn(2, "Займ 30 000 ₽", () -> cmd("bank loan take 30000"));
                btn(3, "Погасить займ", () -> cmd("bank loan repay"));
                btn(4, "Мой счёт", () -> cmd("bank balance"));
                back(6);
            }
            case MORTGAGE -> {
                int row = 0;
                for (Property pr : Property.values()) {
                    String label = shortName(pr) + " — " + ClientState.fmt(pr.price);
                    btn(row++, label, () -> cmd("bank mortgage take " + pr.id));
                }
                btn(5, "Продать жильё", () -> cmd("bank mortgage sell"));
                back(6);
            }
            case CASINO -> {
                btn2(0, "Обезьянка 100", () -> cmd("bank slots 100"), "500", () -> cmd("bank slots 500"));
                btn2(1, "1 000", () -> cmd("bank slots 1000"), "5 000", () -> cmd("bank slots 5000"));
                btn(3, "Куриные бега", () -> go(Page.CHICKENS));
                back(6);
            }
            case CHICKENS -> {
                String[] names = {"Бройлер", "Несушка", "Петя", "Табака", "Рябушка"};
                for (int i = 0; i < 5; i++) {
                    final int n = i + 1;
                    String mark = (n == chicken) ? "> " : "";
                    btn(i, mark + "№" + n + " " + names[i], () -> {
                        chicken = n;
                        build();
                    });
                }
                btn2(5, "Ставка 500", () -> cmd("bank bet " + chicken + " 500"),
                        "2 000", () -> cmd("bank bet " + chicken + " 2000"));
                back(6);
            }
            case SHADY -> {
                btn(0, "Украсть у прохожего", () -> cmd("bank steal"));
                btn(1, "Сдать в ломбард", () -> cmd("bank pawn"));
                back(6);
            }
            case TAXI -> {
                btn(0, "Площадь", () -> cmd("bank taxi plaza"));
                btn(1, "ДолгоБанк", () -> cmd("bank taxi bank"));
                btn(2, "Казино", () -> cmd("bank taxi casino"));
                btn(3, "Ломбард", () -> cmd("bank taxi pawn"));
                btn(4, "Пятёрочка", () -> cmd("bank taxi shop"));
                btn(5, "Домой", () -> cmd("bank taxi home"));
                back(6);
            }
        }
    }

    private static String shortName(Property pr) {
        return switch (pr) {
            case KHRUSHCHEVKA -> "Хрущёвка";
            case PANELKA -> "Панелька";
            case NOVOSTROYKA -> "Муравейник";
            case ELITE -> "Бельведер";
            case RUBLEVKA -> "Рублёвка";
        };
    }

    private void back(int row) {
        btn(row, "Назад", () -> go(Page.HOME));
    }

    private void btn(int row, String label, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                .dimensions(px + 10, py + 36 + row * 24, W - 20, 20)
                .build());
    }

    private void btn2(int row, String l1, Runnable r1, String l2, Runnable r2) {
        int hw = (W - 24) / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal(l1), b -> r1.run())
                .dimensions(px + 10, py + 36 + row * 24, hw, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(l2), b -> r2.run())
                .dimensions(px + 14 + hw, py + 36 + row * 24, hw, 20).build());
    }

    private void cmd(String command) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.networkHandler.sendChatCommand(command);
        }
    }

    // ---------- отрисовка ----------

    private String pageTitle() {
        return switch (page) {
            case HOME -> "Услуги";
            case BANK -> "Банк";
            case MORTGAGE -> "Ипотека";
            case CASINO -> "Казино";
            case CHICKENS -> "Куриные бега";
            case SHADY -> "Тёмные дела";
            case TAXI -> "Такси " + ClientState.fmt(IpotekaMod.TAXI_PRICE);
        };
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx);

        // корпус телефона
        ctx.fill(px - 4, py - 4, px + W + 4, py + H + 4, 0xFF0B0B0F);
        ctx.fill(px, py, px + W, py + H, 0xFF18243A);
        ctx.fill(px + W / 2 - 16, py - 4, px + W / 2 + 16, py + 2, 0xFF0B0B0F);

        // шапка: баланс и название раздела
        ctx.drawText(textRenderer, ClientState.fmt(ClientState.balance), px + 8, py + 10, 0xFF55FF55, true);
        String title = pageTitle();
        ctx.drawText(textRenderer, title, px + W - 8 - textRenderer.getWidth(title), py + 10, 0xFFFFD34D, true);
        ctx.fill(px + 6, py + 24, px + W - 6, py + 25, 0xFF3A4C70);

        // строка статуса: последнее сообщение сервера
        ctx.fill(px + 6, py + H - 44, px + W - 6, py + H - 6, 0xFF0F1626);
        if (ClientState.lastMessage != null) {
            List<OrderedText> lines = textRenderer.wrapLines(ClientState.lastMessage, W - 24);
            for (int i = 0; i < Math.min(3, lines.size()); i++) {
                ctx.drawText(textRenderer, lines.get(i), px + 10, py + H - 40 + i * 11, 0xFFFFFFFF, false);
            }
        }

        super.render(ctx, mouseX, mouseY, delta);
    }
}
