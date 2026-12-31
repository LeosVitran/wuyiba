package com.wuyiba.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wuyiba.data.ShameData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Handles:
 * 1) Client-side forced prone stance (Pose.SWIMMING) sync so LocalPlayer.updatePlayerPose() does not override it
 * 2) Prone duelist head-tilt & wiggle animations (visible to all multiplayer observers)
 * 3) Dueling cat puffed-up scale, mirrored tilt, and slam lunge animation
 * 4) Huge floating 3D shame title above defeated players: 【哈不过基米】 / 【哈不过 <胜者>】
 */
public final class DuelPoseRenderer {
    private static final double SHAME_RENDER_DIST_SQ = 24.0 * 24.0;
    private static final Set<Integer> FORCED_PRONE_PLAYERS = new HashSet<>();
    private static boolean pushedPlayerPose = false;
    private static boolean pushedCatPose = false;

    private DuelPoseRenderer() {}

    /**
     * Runs on ClientTickEvent.Pre (before LocalPlayer/RemotePlayer tick) so forcedPose=SWIMMING
     * is active before updateSwimAmount() and updatePlayerPose() run.
     */
    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            FORCED_PRONE_PLAYERS.clear();
            return;
        }

        Set<Integer> activeProneIds = new HashSet<>();
        LocalPlayer localPlayer = mc.player;
        if (localPlayer != null && ClientDuelState.isInDuel()) {
            activeProneIds.add(localPlayer.getId());
            Entity opponent = mc.level.getEntity(ClientDuelState.opponentEntityId);
            if (opponent != null && opponent.isAlive()) {
                Vec3 delta = opponent.position().subtract(localPlayer.position());
                if (delta.horizontalDistanceSqr() > 1.0E-4) {
                    float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
                    localPlayer.setYRot(yaw);
                    localPlayer.setYHeadRot(yaw);
                    localPlayer.setYBodyRot(yaw);
                    localPlayer.setXRot(0.0F);
                }
            }
        }

        for (Map.Entry<Integer, ClientDuelState.EntityPoseState> entry : ClientDuelState.getPoseMap().entrySet()) {
            if (entry.getValue().dueling) {
                Entity e = mc.level.getEntity(entry.getKey());
                if (e instanceof Player) {
                    activeProneIds.add(entry.getKey());
                }
            }
        }

        for (int entityId : activeProneIds) {
            Entity e = mc.level.getEntity(entityId);
            if (e instanceof Player player) {
                player.setForcedPose(Pose.SWIMMING);
                if (!player.hasPose(Pose.SWIMMING)) {
                    player.setPose(Pose.SWIMMING);
                }
                FORCED_PRONE_PLAYERS.add(entityId);
            }
        }

        Iterator<Integer> it = FORCED_PRONE_PLAYERS.iterator();
        while (it.hasNext()) {
            int entityId = it.next();
            if (!activeProneIds.contains(entityId)) {
                Entity e = mc.level.getEntity(entityId);
                if (e instanceof Player player) {
                    player.setForcedPose(null);
                }
                it.remove();
            }
        }
    }

    /**
     * Re-asserts Pose.SWIMMING at ClientTickEvent.Post so other mods cannot reset forcedPose/DATA_POSE.
     */
    public static void tickPost(Minecraft mc) {
        if (mc.level == null) {
            return;
        }
        for (int entityId : FORCED_PRONE_PLAYERS) {
            Entity e = mc.level.getEntity(entityId);
            if (e instanceof Player player && isPlayerDueling(player)) {
                player.setForcedPose(Pose.SWIMMING);
                if (!player.hasPose(Pose.SWIMMING)) {
                    player.setPose(Pose.SWIMMING);
                }
            }
        }
    }

    public static void onClientPlayerTick(Player player) {
        if (isPlayerDueling(player)) {
            player.setForcedPose(Pose.SWIMMING);
            if (!player.hasPose(Pose.SWIMMING)) {
                player.setPose(Pose.SWIMMING);
            }
        }
    }

    /**
     * Runs at EventPriority.HIGHEST on RenderPlayerEvent.Pre right before PlayerRenderer.setupRotations()
     * and HumanoidModel.setupAnim(). Prevents any mid-tick pose packet or other mod from flickering
     * isVisuallySwimming() to false (which causes translate(0, -1, 0.3) and head pitch to snap on/off).
     */
    public static void onRenderPlayerGuard(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!isPlayerDueling(player)) {
            return;
        }
        player.setForcedPose(Pose.SWIMMING);
        if (!player.hasPose(Pose.SWIMMING)) {
            player.setPose(Pose.SWIMMING);
        }
        event.getRenderer().getModel().crouching = false;
    }

    private static boolean isPlayerDueling(Player player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && player.getId() == mc.player.getId() && ClientDuelState.isInDuel()) {
            return true;
        }
        ClientDuelState.EntityPoseState pose = ClientDuelState.getPoseFor(player.getId());
        return pose != null && pose.dueling;
    }

    public static void reset(Minecraft mc) {
        if (mc.level != null) {
            for (int entityId : FORCED_PRONE_PLAYERS) {
                Entity e = mc.level.getEntity(entityId);
                if (e instanceof Player player) {
                    player.setForcedPose(null);
                }
            }
        }
        if (mc.player != null) {
            mc.player.setForcedPose(null);
        }
        FORCED_PRONE_PLAYERS.clear();
    }

    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        pushedPlayerPose = false;
        Player player = event.getEntity();
        if (!isPlayerDueling(player)) {
            return;
        }
        player.setForcedPose(Pose.SWIMMING);
        if (!player.hasPose(Pose.SWIMMING)) {
            player.setPose(Pose.SWIMMING);
        }
        event.getRenderer().getModel().crouching = false;

        ClientDuelState.EntityPoseState pose = ClientDuelState.getPoseFor(player.getId());
        if (pose == null || !pose.dueling) {
            return;
        }

        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        pushedPlayerPose = true;
        float partialTick = event.getPartialTick();
        float time = player.tickCount + partialTick;
        float baseWiggle = Mth.sin(time * 0.45f) * 4.0f;
        float tiltBoost = pose.tiltDir * 18.0f * Math.min(1.0f, pose.tiltTicksLeft / 6.0f);
        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float yawRot = 180.0F - bodyYaw;

        // Roll around the prone player's local forward axis near belly centerline so it works in any compass direction
        stack.translate(0.0, 0.25, 0.0);
        stack.mulPose(Axis.YP.rotationDegrees(yawRot));
        stack.mulPose(Axis.ZP.rotationDegrees(baseWiggle + tiltBoost));
        stack.mulPose(Axis.YP.rotationDegrees(-yawRot));
        stack.translate(0.0, -0.25, 0.0);
        if (pose.slamming) {
            stack.translate(0.0, 0.08, 0.0);
        }
    }

    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (pushedPlayerPose) {
            event.getPoseStack().popPose();
            pushedPlayerPose = false;
        }
        Player player = event.getEntity();
        ShameData shame = ClientDuelState.getShameFor(player.getId());
        if (!shame.hasShame()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        // Hide in first-person for self (shown in HUD badge instead), show in F5 and for all other players
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(player.position()) > SHAME_RENDER_DIST_SQ) {
            return;
        }

        renderFloatingShameTitle(
                player,
                shame.getDisplayComponent(),
                event.getPoseStack(),
                event.getMultiBufferSource(),
                event.getPackedLight(),
                event.getPartialTick()
        );
    }

    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Cat cat)) {
            return;
        }
        pushedCatPose = false;
        ClientDuelState.EntityPoseState pose = ClientDuelState.getPoseFor(cat.getId());
        if (pose == null || !pose.dueling) {
            return;
        }

        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        pushedCatPose = true;
        float partialTick = event.getPartialTick();
        float time = cat.tickCount + partialTick;

        // Puffed-up arched look + mirrored rhythmic head/body tilt around cat's local forward axis
        float scale = pose.isKingCat ? 1.24f : 1.12f;
        stack.scale(scale, scale, scale);

        float idleTilt = Mth.sin(time * 0.38f) * 10.0f;
        float burstTilt = pose.tiltDir * 22.0f * Math.min(1.0f, pose.tiltTicksLeft / 8.0f);
        float bodyYaw = Mth.rotLerp(partialTick, cat.yBodyRotO, cat.yBodyRot);
        float yawRot = 180.0F - bodyYaw;

        stack.translate(0.0, 0.2, 0.0);
        stack.mulPose(Axis.YP.rotationDegrees(yawRot));
        stack.mulPose(Axis.ZP.rotationDegrees(idleTilt + burstTilt));
        stack.mulPose(Axis.YP.rotationDegrees(-yawRot));
        stack.translate(0.0, -0.2, 0.0);

        if (pose.slamming) {
            float hop = Mth.abs(Mth.sin(time * 1.4f)) * 0.22f;
            stack.translate(0.0, hop, 0.0);
        }
    }

    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        if (pushedCatPose && event.getEntity() instanceof Cat) {
            event.getPoseStack().popPose();
            pushedCatPose = false;
        }
    }

    private static void renderFloatingShameTitle(
            Player player,
            Component label,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            float partialTick
    ) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        Component framed = Component.literal("【").append(label).append(Component.literal("】"));
        float bob = Mth.sin((player.tickCount + partialTick) * 0.14f) * 0.05f;
        float yOffset = player.getBbHeight() + 0.82f + bob;

        poseStack.pushPose();
        poseStack.translate(0.0, yOffset, 0.0);
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        // Larger than vanilla name tag (vanilla is 0.025f) so it's hilariously unmistakable
        float scale = 0.042f;
        poseStack.scale(scale, -scale, scale);

        Matrix4f matrix = poseStack.last().pose();
        float x = -font.width(framed) / 2.0f;
        int bgColor = 0xB07A0E0E; // translucent deep crimson plaque
        int textColor = 0xFFFFE047; // bright gold-yellow

        // Slightly transparent pass for see-through readability + crisp foreground pass
        font.drawInBatch(framed, x, 0, textColor, false, matrix, bufferSource, Font.DisplayMode.SEE_THROUGH, bgColor, packedLight);
        font.drawInBatch(framed, x, 0, textColor, true, matrix, bufferSource, Font.DisplayMode.NORMAL, 0, 0x00F000F0);

        poseStack.popPose();
    }
}
