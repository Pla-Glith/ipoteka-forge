package com.ipoteka.client;

import net.minecraft.text.Text;

import java.util.Locale;

/** Данные игрока, которые сервер присылает для HUD и телефона. */
public final class ClientState {
    public static long balance;
    public static long debt;
    public static long due;
    public static String home = "";
    public static int jailLeft;
    public static int heat;
    public static long loot;
    public static boolean received;

    /** Последнее сообщение от сервера (показывается в телефоне). */
    public static Text lastMessage;

    private ClientState() {
    }

    public static void set(long balance, long debt, long due, String home, int jailLeft, int heat, long loot) {
        ClientState.balance = balance;
        ClientState.debt = debt;
        ClientState.due = due;
        ClientState.home = home;
        ClientState.jailLeft = jailLeft;
        ClientState.heat = heat;
        ClientState.loot = loot;
        ClientState.received = true;
    }

    public static String fmt(long n) {
        return String.format(Locale.US, "%,d", n).replace(',', ' ') + " ₽";
    }
}
