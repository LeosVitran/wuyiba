package com.wuyiba.network;

import com.wuyiba.WuYiBaMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record QtePromptPayload(
        int promptId,
        int qteTypeOrdinal,
        int durationTicks,
        float holdZoneStart,
        float holdZoneEnd
) implements CustomPacketPayload {
    public static final Type<QtePromptPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "qte_prompt"));

    public static final StreamCodec<FriendlyByteBuf, QtePromptPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, QtePromptPayload::promptId,
            ByteBufCodecs.VAR_INT, QtePromptPayload::qteTypeOrdinal,
            ByteBufCodecs.VAR_INT, QtePromptPayload::durationTicks,
            ByteBufCodecs.FLOAT, QtePromptPayload::holdZoneStart,
            ByteBufCodecs.FLOAT, QtePromptPayload::holdZoneEnd,
            QtePromptPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
