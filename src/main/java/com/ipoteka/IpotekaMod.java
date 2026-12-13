package com.ipoteka;

import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.Locale;

@Mod(IpotekaMod.ID)
public class IpotekaMod {
    public static final String ID = "ipoteka";

    /** Ставка по ипотеке за игровой день. */
    public static final double MORTGAGE_RATE = 0.015;
    /** Срок ипотеки: столько игровых дней (платежей). */
    public static final int MORTGAGE_DAYS = 24;
    /** Процент по микрозайму за игровой день. */
    public static final double LOAN_RATE = 0.30;
    public static final long MAX_LOAN = 30_000;
    public static final long START_BALANCE = 5_000;
    public static final long TAXI_PRICE = 150;

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final RegistryObject<Item> PHONE =
            ITEMS.register("phone", () -> new PhoneItem(new Item.Settings().maxCount(1)));

    public IpotekaMod() {
        var modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        modBus.addListener(this::onCreativeTab);
        Net.init();
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void onCreativeTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == ItemGroups.TOOLS) e.accept(PHONE);
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent e) {
        BankCommands.register(e.getDispatcher(), e.getBuildContext(), e.getCommandSelection());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        GameLoop.tick(server);
        CityBuilder.tick(server);
    }

    /** Каждому новому игроку выдаём смартфон. */
    @SubscribeEvent
    public void onJoin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayerEntity p && p.getServer() != null) {
            Account a = BankState.get(p.getServer()).acc(p.getUuid());
            if (!a.gotPhone) {
                a.gotPhone = true;
                p.getInventory().offerOrDrop(new ItemStack(PHONE.get()));
            }
        }
    }

    /** В СИЗО блоки ломать нельзя. */
    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent e) {
        if (e.getPlayer() instanceof ServerPlayerEntity sp && sp.getServer() != null) {
            Account a = BankState.get(sp.getServer()).acc(sp.getUuid());
            if (a.jailLeft > 0) e.setCanceled(true);
        }
    }

    public static String rub(long n) {
        return String.format(Locale.US, "%,d", n).replace(',', ' ') + " ₽";
    }
}
