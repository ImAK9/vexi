package com.ak.vexi.net.codec;

import net.minecraft.resources.ResourceLocation;

/** What is sent between client and server. Minecraft has this itself from 1.20.5 on, under the same name. */
public interface CustomPacketPayload {
    Type<? extends CustomPacketPayload> type();

    record Type<T extends CustomPacketPayload>(ResourceLocation id) {}
}
