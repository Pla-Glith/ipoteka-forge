package com.ipoteka.client;

import com.ipoteka.IpotekaMod;
import net.minecraft.client.MinecraftClient;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Клиентская часть: HUD, телефон, перехват сообщений сервера. Грузится только на клиенте. */
@Mod.EventBusSubscriber(modid = IpotekaMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class IpotekaClient {
    private IpotekaClient() {
    }

    public static void openPhone() {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.setScreen(new PhoneScreen());
    }

    @SubscribeEvent
    public static void onHud(RenderGuiOverlayEvent.Post e) {
        if (e.getOverlay() == VanillaGuiOverlay.HOTBAR.type()) {
            HudOverlay.render(e.getGuiGraphics(), e.getPartialTick());
        }
    }

    /** Ответы сервера на команды показываем в телефоне. */
    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent.System e) {
        if (!e.isOverlay()) ClientState.lastMessage = e.getMessage();
    }
}
