package com.ipoteka;

import java.util.ArrayList;
import java.util.List;

/** Недвижимость, которую можно купить в ипотеку. floors = 0 значит частный дом. */
public enum Property {
    KHRUSHCHEVKA("hrush", "Хрущёвка", 5, 250_000),
    PANELKA("panelka", "Панелька", 10, 450_000),
    NOVOSTROYKA("novostroyka", "Муравейник (новостройка)", 16, 700_000),
    ELITE("elite", "Элитный ЖК Бельведер", 14, 1_800_000),
    RUBLEVKA("rublevka", "Дом на Рублёвке", 0, 5_000_000);

    public final String id;
    public final String title;
    public final int floors;
    public final long price;

    Property(String id, String title, int floors, long price) {
        this.id = id;
        this.title = title;
        this.floors = floors;
        this.price = price;
    }

    /** Первый взнос: 15%. */
    public long down() {
        return price * 15 / 100;
    }

    /** Коммуналка за игровой день. */
    public long utilities() {
        return price / 200;
    }

    /** Аннуитетный платёж за игровой день. */
    public long payment() {
        double r = IpotekaMod.MORTGAGE_RATE;
        long p = price - down();
        return Math.round(p * r / (1 - Math.pow(1 + r, -IpotekaMod.MORTGAGE_DAYS)));
    }

    public static Property byId(String id) {
        for (Property p : values()) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    public static List<String> ids() {
        List<String> l = new ArrayList<>();
        for (Property p : values()) l.add(p.id);
        return l;
    }
}
