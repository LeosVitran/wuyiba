package com.wuyiba.network;

import com.wuyiba.WuYiBaMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DuelStartPayload(
        boolean isPvp,
        int opponentEntityId,
        String opponentName,
        boolean isKingCat,
        int initialMomentum,
        int totalDurationTicks,
        int introTicks
) implements CustomPacketPayload {
    public static final Type<DuelStartPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "duel_start"));

    public static final StreamCodec<FriendlyByteBuf, DuelStartPayload> STREAM_CODEC = StreamCodec.of(
            (buf, msg) -> {
                buf.writeBoolean(msg.isPvp);
                buf.writeVarInt(msg.opponentEntityId);
                buf.writeUtf(msg.opponentName);
                buf.writeBoolean(msg.isKingCat);
                buf.writeVarInt(msg.initialMomentum);
                buf.writeVarInt(msg.totalDurationTicks);
                buf.writeVarInt(msg.introTicks);
            },
            buf -> new DuelStartPayload(
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readUtf(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
