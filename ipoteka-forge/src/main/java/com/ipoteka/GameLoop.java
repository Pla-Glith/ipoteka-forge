package com.ipoteka;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Random;

/**
 * Каждые полсекунды синхронизирует HUD, каждую секунду двигает таймеры и СИЗО,
 * а при смене игрового дня списывает платежи и запускает случайные события.
 */
public final class GameLoop {
    private static final Random RNG = new Random();

    private GameLoop() {
    }

    public static void tick(MinecraftServer server) {
        int t = server.getTicks();
        if (t % 10 != 0) return;

        BankState st = BankState.get(server);

        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Net.sync(p, st.acc(p.getUuid()));
        }

        if (t % 20 != 0) return;

        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Account a = st.acc(p.getUuid());
            if (a.workCd > 0) a.workCd--;
            if (a.stealCd > 0) a.stealCd--;

            if (a.jailLeft > 0) {
                a.jailLeft--;
                if (p.squaredDistanceTo(a.jx, a.jy, a.jz) > 9) {
                    p.teleport(server.getOverworld(), a.jx, a.jy, a.jz, p.getYaw(), p.getPitch());
                }
                if (a.jailLeft == 0) {
                    msg(p, "Тебя выпустили из СИЗО. Веди себя хорошо.", Formatting.GREEN);
                } else {
                    p.sendMessage(Text.literal("СИЗО: осталось " + a.jailLeft + " с").formatted(Formatting.GRAY), true);
                }
            }
        }

        // Смена игрового дня
        long day = server.getOverworld().getTimeOfDay() / 24000L;
        if (st.lastDay < 0) {
            st.lastDay = day;
            st.markDirty();
        } else if (day != st.lastDay) {
            st.lastDay = day;
            st.markDirty();
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                processDay(server, p, st.acc(p.getUuid()), st, day + 1);
            }
        }
    }

    /** Посадить игрока в СИЗО. */
    public static void arrest(MinecraftServer server, ServerPlayerEntity p, Account a, BankState st, int seconds) {
        a.jailLeft = seconds;
        if (st.hasJail) {
            a.jx = st.jx;
            a.jy = st.jy;
            a.jz = st.jz;
            p.teleport(server.getOverworld(), a.jx, a.jy, a.jz, p.getYaw(), p.getPitch());
        } else {
            a.jx = p.getX();
            a.jy = p.getY();
            a.jz = p.getZ();
        }
        msg(p, "Тебя задержали! СИЗО на " + seconds + " с.", Formatting.RED);
    }

    private static void processDay(MinecraftServer server, ServerPlayerEntity p, Account a, BankState st, long dayNumber) {
        msg(p, "=== День " + dayNumber + ": платежи ===", Formatting.GOLD);
        boolean missed = false;
        Property prop = Property.byId(a.property);

        if (prop != null) {
            long util = prop.utilities();
            if (a.balance >= util) {
                a.balance -= util;
                msg(p, "Коммуналка: -" + IpotekaMod.rub(util), Formatting.GRAY);
            } else {
                missed = true;
                msg(p, "Не хватило на коммуналку!", Formatting.RED);
            }

            if (a.mortgageMonths > 0) {
                long pay = a.mortgagePayment;
                if (a.balance >= pay) {
                    a.balance -= pay;
                    long interest = Math.round(a.mortgageLeft * IpotekaMod.MORTGAGE_RATE);
                    a.mortgageLeft = Math.max(0, a.mortgageLeft - (pay - interest));
                    a.mortgageMonths--;
                    if (a.mortgageMonths == 0) {
                        a.mortgageLeft = 0;
                        a.mortgagePayment = 0;
                        msg(p, "Ипотека полностью погашена! Жильё теперь твоё.", Formatting.GREEN);
                    } else {
                        msg(p, "Платёж по ипотеке: -" + IpotekaMod.rub(pay)
                                + " (осталось платежей: " + a.mortgageMonths + ")", Formatting.YELLOW);
                    }
                } else {
                    missed = true;
                    long penalty = pay / 10;
                    a.mortgageLeft += penalty;
                    msg(p, "Просрочка по ипотеке! Штраф " + IpotekaMod.rub(penalty) + " добавлен к долгу.", Formatting.RED);
                }
            }
        }

        if (a.loanLeft > 0) {
            long due = Math.round(a.loanLeft * (1 + IpotekaMod.LOAN_RATE));
            if (a.balance >= due) {
                a.balance -= due;
                a.loanLeft = 0;
                msg(p, "Микрозайм погашен: -" + IpotekaMod.rub(due), Formatting.YELLOW);
            } else {
                missed = true;
                a.loanLeft = due;
                msg(p, "Микрозайм не оплачен, долг вырос до " + IpotekaMod.rub(due) + "!", Formatting.RED);
            }
        }

        if (missed) a.missed++;
        else a.missed = 0;

        if (a.missed >= 2) collectors(p, a);

        if (a.missed >= 4 && prop != null && a.mortgageMonths > 0) {
            msg(p, "Банк забрал жильё за долги. Первый взнос пропал.", Formatting.DARK_RED);
            a.property = "";
            a.flat = 0;
            a.floor = 0;
            a.mortgageLeft = 0;
            a.mortgagePayment = 0;
            a.mortgageMonths = 0;
            a.missed = 0;
        }

        randomEvent(server, p, a, st, prop);
    }

    private static void collectors(ServerPlayerEntity p, Account a) {
        long seized = a.balance / 5;
        a.balance -= seized;
        msg(p, "К тебе пришли коллекторы! Забрали " + IpotekaMod.rub(seized) + " и дали по шее.", Formatting.DARK_RED);
        p.damage(p.getServerWorld().getDamageSources().generic(), 6.0f);
    }

    private static void randomEvent(MinecraftServer server, ServerPlayerEntity p, Account a, BankState st, Property prop) {
        int r = RNG.nextInt(100);

        if (r < 15 && prop != null) {
            long cost = Math.min(a.balance, 20_000);
            a.balance -= cost;
            p.setOnFireFor(3);
            msg(p, "Пожар в квартире! Ремонт обошёлся в " + IpotekaMod.rub(cost) + ".", Formatting.RED);
            msg(p, "Пожар потушен! Соседи даже не вышли посмотреть.", Formatting.GREEN);
        } else if (r < 30 && prop != null) {
            long cost = Math.min(a.balance, 10_000);
            a.balance -= cost;
            msg(p, "Соседи сверху затопили тебя. Ущерб: " + IpotekaMod.rub(cost) + ".", Formatting.RED);
        } else if (r < 50 && a.heat > 0) {
            int sec = Math.min(150, 30 * a.heat);
            long fine = Math.min(a.balance, 5_000L * a.heat);
            a.balance -= fine;
            a.heat = 0;
            msg(p, "Приехала полиция! Штраф " + IpotekaMod.rub(fine) + ".", Formatting.RED);
            arrest(server, p, a, st, sec);
        } else if (r < 60) {
            long bonus = 3_000 + RNG.nextInt(4_000);
            a.balance += bonus;
            msg(p, "Премия на работе: +" + IpotekaMod.rub(bonus), Formatting.GREEN);
        }
    }

    private static void msg(ServerPlayerEntity p, String s, Formatting f) {
        p.sendMessage(Text.literal(s).formatted(f), false);
    }
}
