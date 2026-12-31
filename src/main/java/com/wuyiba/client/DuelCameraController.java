package com.wuyiba.client;

import com.wuyiba.config.WuYiBaConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

public final class DuelCameraController {
    private static CameraType savedCameraType = null;
    private static float blend = 0.0f;

    private DuelCameraController() {}

    public static void tick(Minecraft mc) {
        if (ClientDuelState.pendingCameraStart) {
            ClientDuelState.pendingCameraStart = false;
            if (WuYiBaConfig.CLIENT.enableCinemaCamera.get()) {
                savedCameraType = mc.options.getCameraType();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                blend = 0.0f;
            }
        }
        if (ClientDuelState.pendingCameraRestore) {
            ClientDuelState.pendingCameraRestore = false;
            if (savedCameraType != null) {
                mc.options.setCameraType(savedCameraType);
                savedCameraType = null;
            }
            blend = 0.0f;
        }
        if (ClientDuelState.isInDuel() && WuYiBaConfig.CLIENT.enableCinemaCamera.get()) {
            blend = Math.min(1.0f, blend + 0.12f);
        }
    }

    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }

        // Screen shake on slam / hit / defeat
        if (ClientDuelState.screenShakeTicks > 0) {
            float intensity = (ClientDuelState.screenShakeTicks / 14.0f) * 3.8f;
            float t = (float) (player.tickCount + event.getPartialTick());
            event.setRoll(event.getRoll() + Mth.sin(t * 2.7f) * intensity);
        }

        if (!ClientDuelState.isInDuel() || !WuYiBaConfig.CLIENT.enableCinemaCamera.get()) {
            return;
        }

        Entity opponent = mc.level.getEntity(ClientDuelState.opponentEntityId);
        if (opponent == null) {
            return;
        }

        Vec3 delta = opponent.position().subtract(player.position());
        float facingYaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        // Side-angle standoff framing both prone player and opponent
        float targetYaw = facingYaw + 58.0f;
        float targetPitch = 16.0f;

        float currentYaw = event.getYaw();
        float currentPitch = event.getPitch();
        event.setYaw(Mth.rotLerp(blend, currentYaw, targetYaw));
        event.setPitch(Mth.lerp(blend, currentPitch, targetPitch));
    }

    public static void reset() {
        savedCameraType = null;
        blend = 0.0f;
    }
}
