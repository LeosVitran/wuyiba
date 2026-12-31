package com.wuyiba.network;

import com.wuyiba.WuYiBaMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DuelSurrenderPayload() implements CustomPacketPayload {
    public static final DuelSurrenderPayload INSTANCE = new DuelSurrenderPayload();

    public static final Type<DuelSurrenderPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "duel_surrender"));

    public static final StreamCodec<FriendlyByteBuf, DuelSurrenderPayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
