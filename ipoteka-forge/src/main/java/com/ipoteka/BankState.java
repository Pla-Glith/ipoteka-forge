package com.ipoteka;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Сохраняемое в мире состояние: счета, СИЗО, точки города, номер последнего игрового дня. */
public class BankState extends PersistentState {
    public final Map<UUID, Account> accounts = new HashMap<>();
    /** Точки города для такси: ключ -> {x, y, z}. */
    public final Map<String, double[]> pois = new LinkedHashMap<>();

    public boolean hasJail;
    public double jx, jy, jz;
    public long lastDay = -1;

    public Account acc(UUID id) {
        markDirty();
        return accounts.computeIfAbsent(id, k -> new Account());
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtList list = new NbtList();
        for (Map.Entry<UUID, Account> e : accounts.entrySet()) {
            NbtCompound c = e.getValue().toNbt();
            c.putUuid("id", e.getKey());
            list.add(c);
        }
        nbt.put("accounts", list);

        NbtList pl = new NbtList();
        for (Map.Entry<String, double[]> e : pois.entrySet()) {
            NbtCompound c = new NbtCompound();
            c.putString("n", e.getKey());
            c.putDouble("x", e.getValue()[0]);
            c.putDouble("y", e.getValue()[1]);
            c.putDouble("z", e.getValue()[2]);
            pl.add(c);
        }
        nbt.put("pois", pl);

        nbt.putBoolean("hasJail", hasJail);
        nbt.putDouble("jx", jx);
        nbt.putDouble("jy", jy);
        nbt.putDouble("jz", jz);
        nbt.putLong("lastDay", lastDay);
        return nbt;
    }

    public static BankState fromNbt(NbtCompound nbt) {
        BankState s = new BankState();
        NbtList list = nbt.getList("accounts", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound c = list.getCompound(i);
            s.accounts.put(c.getUuid("id"), Account.fromNbt(c));
        }
        NbtList pl = nbt.getList("pois", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < pl.size(); i++) {
            NbtCompound c = pl.getCompound(i);
            s.pois.put(c.getString("n"), new double[]{c.getDouble("x"), c.getDouble("y"), c.getDouble("z")});
        }
        s.hasJail = nbt.getBoolean("hasJail");
        s.jx = nbt.getDouble("jx");
        s.jy = nbt.getDouble("jy");
        s.jz = nbt.getDouble("jz");
        s.lastDay = nbt.contains("lastDay") ? nbt.getLong("lastDay") : -1;
        return s;
    }

    public static BankState get(MinecraftServer server) {
        return server.getOverworld()
                .getPersistentStateManager()
                .getOrCreate(BankState::fromNbt, BankState::new, "ipoteka_bank");
    }
}
