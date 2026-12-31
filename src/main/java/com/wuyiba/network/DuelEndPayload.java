package com.wuyiba.network;

import com.wuyiba.WuYiBaMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DuelEndPayload(int outcomeCode) implements CustomPacketPayload {
    public static final int OUTCOME_INTERRUPTED = 0;
    public static final int OUTCOME_WIN = 1;
    public static final int OUTCOME_LOSE = 2;

    public static final Type<DuelEndPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "duel_end"));

    public static final StreamCodec<FriendlyByteBuf, DuelEndPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DuelEndPayload::outcomeCode,
            DuelEndPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
