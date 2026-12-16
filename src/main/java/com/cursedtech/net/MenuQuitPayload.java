package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Optional hint about this connection only. No target, permission or game state travels from the client. */
public record MenuQuitPayload() implements CustomPayload {
    public static final MenuQuitPayload INSTANCE = new MenuQuitPayload();
    public static final Id<MenuQuitPayload> ID = new Id<>(CursedTech.id("menu_quit"));
    public static final PacketCodec<RegistryByteBuf, MenuQuitPayload> CODEC = PacketCodec.unit(INSTANCE);

    @Override public Id<MenuQuitPayload> getId() { return ID; }
}
