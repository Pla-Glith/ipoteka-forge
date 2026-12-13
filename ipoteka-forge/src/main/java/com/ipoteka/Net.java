package com.ipoteka;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Пакеты сервер -> клиент. */
public final class Net {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new Identifier(IpotekaMod.ID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private Net() {
    }

    /** Один тип пакета: либо синхронизация данных, либо команда открыть телефон. */
    public static final class Msg {
        boolean open;
        long balance, debt, due, loot;
        String home = "";
        int jail, heat;

        static void encode(Msg m, PacketByteBuf b) {
            b.writeBoolean(m.open);
            if (m.open) return;
            b.writeLong(m.balance);
            b.writeLong(m.debt);
            b.writeLong(m.due);
            b.writeString(m.home);
            b.writeInt(m.jail);
            b.writeInt(m.heat);
            b.writeLong(m.loot);
        }

        static Msg decode(PacketByteBuf b) {
            Msg m = new Msg();
            m.open = b.readBoolean();
            if (m.open) return m;
            m.balance = b.readLong();
            m.debt = b.readLong();
            m.due = b.readLong();
            m.home = b.readString();
            m.jail = b.readInt();
            m.heat = b.readInt();
            m.loot = b.readLong();
            return m;
        }

        static void handle(Msg m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                if (m.open) {
                    com.ipoteka.client.IpotekaClient.openPhone();
                } else {
                    com.ipoteka.client.ClientState.set(m.balance, m.debt, m.due, m.home, m.jail, m.heat, m.loot);
                }
            }));
            ctx.get().setPacketHandled(true);
        }
    }

    public static void init() {
        CHANNEL.registerMessage(0, Msg.class, Msg::encode, Msg::decode, Msg::handle);
    }

    public static void sync(ServerPlayerEntity p, Account a) {
        Msg m = new Msg();
        m.balance = a.balance;
        m.debt = a.debt();
        m.due = a.dueToday();
        m.home = a.homeText();
        m.jail = a.jailLeft;
        m.heat = a.heat;
        m.loot = a.loot;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), m);
    }

    public static void openPhone(ServerPlayerEntity p) {
        Msg m = new Msg();
        m.open = true;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), m);
    }
}
