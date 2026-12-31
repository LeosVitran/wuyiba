package com.wuyiba.network;

import com.wuyiba.WuYiBaMod;
import com.wuyiba.data.ShameData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SyncShamePayload(int playerEntityId, ShameData shameData) implements CustomPacketPayload {
    public static final Type<SyncShamePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "sync_shame"));

    public static final StreamCodec<FriendlyByteBuf, SyncShamePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncShamePayload::playerEntityId,
            ShameData.STREAM_CODEC, SyncShamePayload::shameData,
            SyncShamePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
