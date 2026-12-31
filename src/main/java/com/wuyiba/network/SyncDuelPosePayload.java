package com.wuyiba.network;

import com.wuyiba.WuYiBaMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Broadcast to tracking clients so everyone in multiplayer sees prone duelists, head tilts, and slamming poses.
 */
public record SyncDuelPosePayload(
        int entityId,
        boolean dueling,
        int targetEntityId,
        int tiltDir,
        int tiltDurationTicks,
        boolean slamming,
        boolean isKingCat
) implements CustomPacketPayload {
    public static final Type<SyncDuelPosePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "sync_duel_pose"));

    public static final StreamCodec<FriendlyByteBuf, SyncDuelPosePayload> STREAM_CODEC = StreamCodec.of(
            (buf, msg) -> {
                buf.writeVarInt(msg.entityId);
                buf.writeBoolean(msg.dueling);
                buf.writeVarInt(msg.targetEntityId);
                buf.writeByte(msg.tiltDir);
                buf.writeVarInt(msg.tiltDurationTicks);
                buf.writeBoolean(msg.slamming);
                buf.writeBoolean(msg.isKingCat);
            },
            buf -> new SyncDuelPosePayload(
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readByte(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readBoolean()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
