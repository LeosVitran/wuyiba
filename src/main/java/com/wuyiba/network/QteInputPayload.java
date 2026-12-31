package com.wuyiba.network;

import com.wuyiba.WuYiBaMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * resultCode: 0 = FAIL, 1 = OK, 2 = PERFECT
 */
public record QteInputPayload(int promptId, int resultCode) implements CustomPacketPayload {
    public static final int RESULT_FAIL = 0;
    public static final int RESULT_OK = 1;
    public static final int RESULT_PERFECT = 2;

    public static final Type<QteInputPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "qte_input"));

    public static final StreamCodec<FriendlyByteBuf, QteInputPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, QteInputPayload::promptId,
            ByteBufCodecs.VAR_INT, QteInputPayload::resultCode,
            QteInputPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
