package com.wuyiba.network;

import com.wuyiba.client.ClientDuelState;
import com.wuyiba.duel.DuelManager;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        // C2S
        registrar.playToServer(StartCatDuelPayload.TYPE, StartCatDuelPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    DuelManager.tryStartCatDuel(sp, payload.catEntityId());
                }
            });
        });

        registrar.playToServer(QteInputPayload.TYPE, QteInputPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    DuelManager.handleQteInput(sp, payload.promptId(), payload.resultCode());
                }
            });
        });

        registrar.playToServer(DuelSurrenderPayload.TYPE, DuelSurrenderPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    DuelManager.handleSurrender(sp);
                }
            });
        });

        // S2C
        registrar.playToClient(DuelStartPayload.TYPE, DuelStartPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientDuelState.onDuelStart(payload)));

        registrar.playToClient(QtePromptPayload.TYPE, QtePromptPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientDuelState.onQtePrompt(payload)));

        registrar.playToClient(DuelSyncPayload.TYPE, DuelSyncPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientDuelState.onDuelSync(payload)));

        registrar.playToClient(DuelEndPayload.TYPE, DuelEndPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientDuelState.onDuelEnd(payload)));

        registrar.playToClient(SyncShamePayload.TYPE, SyncShamePayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientDuelState.onSyncShame(payload)));

        registrar.playToClient(SyncDuelPosePayload.TYPE, SyncDuelPosePayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientDuelState.onSyncDuelPose(payload)));
    }

    public static void sendToServer(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToTrackingAndSelf(Entity entity, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload);
    }
}
