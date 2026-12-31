package com.wuyiba.network;

import com.wuyiba.WuYiBaMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DuelSyncPayload(
        int momentum,
        int remainingTicks,
        int combo,
        int feedbackCode
) implements CustomPacketPayload {
    public static final int FEEDBACK_NONE = 0;
    public static final int FEEDBACK_HIT = 1;
    public static final int FEEDBACK_PERFECT = 2;
    public static final int FEEDBACK_MISS = 3;
    public static final int FEEDBACK_SLAMMED = 4;

    public static final Type<DuelSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "duel_sync"));

    public static final StreamCodec<FriendlyByteBuf, DuelSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DuelSyncPayload::momentum,
            ByteBufCodecs.VAR_INT, DuelSyncPayload::remainingTicks,
            ByteBufCodecs.VAR_INT, DuelSyncPayload::combo,
            ByteBufCodecs.VAR_INT, DuelSyncPayload::feedbackCode,
            DuelSyncPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
