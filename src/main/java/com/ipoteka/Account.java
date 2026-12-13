package com.ipoteka;

import net.minecraft.nbt.NbtCompound;

/** Финансовое состояние одного игрока. */
public class Account {
    public long balance = IpotekaMod.START_BALANCE;

    // Жильё и ипотека
    public String property = "";
    public int flat;
    public int floor;
    public long mortgageLeft;
    public long mortgagePayment;
    public int mortgageMonths; // осталось платежей (игровых дней)

    // Микрозайм
    public long loanLeft;

    // Просрочки подряд
    public int missed;

    // Криминал
    public long loot;
    public int heat;

    // Таймеры (секунды)
    public int jailLeft;
    public int workCd;
    public int stealCd;

    public boolean gotPhone;

    // Точка заключения
    public double jx, jy, jz;

    public long debt() {
        return mortgageLeft + loanLeft;
    }

    /** Сколько спишется в конце игрового дня. */
    public long dueToday() {
        long d = 0;
        Property p = Property.byId(property);
        if (p != null) {
            d += p.utilities();
            if (mortgageMonths > 0) d += mortgagePayment;
        }
        if (loanLeft > 0) d += Math.round(loanLeft * (1 + IpotekaMod.LOAN_RATE));
        return d;
    }

    public String homeText() {
        Property p = Property.byId(property);
        if (p == null) return "";
        if (p.floors > 0) return "кв. " + flat + ", " + floor + " эт.";
        return "дом " + flat;
    }

    public NbtCompound toNbt() {
        NbtCompound n = new NbtCompound();
        n.putLong("balance", balance);
        n.putString("property", property);
        n.putInt("flat", flat);
        n.putInt("floor", floor);
        n.putLong("mortgageLeft", mortgageLeft);
        n.putLong("mortgagePayment", mortgagePayment);
        n.putInt("mortgageMonths", mortgageMonths);
        n.putLong("loanLeft", loanLeft);
        n.putInt("missed", missed);
        n.putLong("loot", loot);
        n.putInt("heat", heat);
        n.putInt("jailLeft", jailLeft);
        n.putInt("workCd", workCd);
        n.putInt("stealCd", stealCd);
        n.putBoolean("gotPhone", gotPhone);
        n.putDouble("jx", jx);
        n.putDouble("jy", jy);
        n.putDouble("jz", jz);
        return n;
    }

    public static Account fromNbt(NbtCompound n) {
        Account a = new Account();
        a.balance = n.getLong("balance");
        a.property = n.getString("property");
        a.flat = n.getInt("flat");
        a.floor = n.getInt("floor");
        a.mortgageLeft = n.getLong("mortgageLeft");
        a.mortgagePayment = n.getLong("mortgagePayment");
        a.mortgageMonths = n.getInt("mortgageMonths");
        a.loanLeft = n.getLong("loanLeft");
        a.missed = n.getInt("missed");
        a.loot = n.getLong("loot");
        a.heat = n.getInt("heat");
        a.jailLeft = n.getInt("jailLeft");
        a.workCd = n.getInt("workCd");
        a.stealCd = n.getInt("stealCd");
        a.gotPhone = n.getBoolean("gotPhone");
        a.jx = n.getDouble("jx");
        a.jy = n.getDouble("jy");
        a.jz = n.getDouble("jz");
        return a;
    }
}
