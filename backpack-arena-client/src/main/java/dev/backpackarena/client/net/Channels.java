package dev.backpackarena.client.net;

import net.minecraft.resources.ResourceLocation;

/** Каналы плагина Backpack Arena (ModChannel на сервере) и версия формата сообщений. */
public final class Channels {

    /** Как ZoneWire.PROTOCOL плагина: другая версия — сервер мод не слушает, мод не рисует зоны. */
    public static final int PROTOCOL = 1;
    public static final ResourceLocation HELLO = ResourceLocation.fromNamespaceAndPath("backpackarena", "hello");
    public static final ResourceLocation ZONES = ResourceLocation.fromNamespaceAndPath("backpackarena", "zones");
    public static final ResourceLocation CLICK = ResourceLocation.fromNamespaceAndPath("backpackarena", "click");

    private Channels() {
    }
}
