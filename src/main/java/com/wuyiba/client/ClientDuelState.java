package com.wuyiba.client;

import com.wuyiba.data.ShameData;
import com.wuyiba.duel.QteType;
import com.wuyiba.network.*;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure client-side state container with zero net.minecraft.client.* imports
 * so ModNetwork can reference it safely on dedicated servers.
 */
public final class ClientDuelState {
    public static final class EntityPoseState {
        public boolean dueling;
        public int targetEntityId;
        public int tiltDir;
        public int tiltTicksLeft;
        public boolean slamming;
        public boolean isKingCat;
    }

    private static final Map<Integer, ShameData> SHAME_MAP = new ConcurrentHashMap<>();
    private static final Map<Integer, EntityPoseState> POSE_MAP = new ConcurrentHashMap<>();

    public static boolean inDuel = false;
    public static boolean isPvp = false;
    public static int opponentEntityId = -1;
    public static String opponentName = "";
    public static boolean isKingCat = false;

    public static int momentum = 50;
    public static int totalDurationTicks = 300;
    public static int remainingTicks = 300;
    public static int introTicksLeft = 0;
    public static int combo = 0;

    public static int promptId = 0;
    @Nullable
    public static QteType activeQte = null;
    public static int promptTotalTicks = 1;
    public static int promptElapsedTicks = 0;
    public static boolean promptSubmitted = false;
    public static float holdZoneStart = 0.55f;
    public static float holdZoneEnd = 0.78f;
    public static boolean holdingSpace = false;
    public static float holdChargeProgress = 0.0f;

    public static int feedbackCode = DuelSyncPayload.FEEDBACK_NONE;
    public static int feedbackTicks = 0;
    public static int screenShakeTicks = 0;

    public static int endBannerOutcome = -1;
    public static int endBannerTicks = 0;

    public static boolean pendingCameraStart = false;
    public static boolean pendingCameraRestore = false;

    private ClientDuelState() {}

    public static boolean isInDuel() {
        return inDuel;
    }

    public static ShameData getShameFor(int entityId) {
        return SHAME_MAP.getOrDefault(entityId, ShameData.NONE);
    }

    @Nullable
    public static EntityPoseState getPoseFor(int entityId) {
        return POSE_MAP.get(entityId);
    }

    public static Map<Integer, EntityPoseState> getPoseMap() {
        return POSE_MAP;
    }

    public static void onDuelStart(DuelStartPayload p) {
        inDuel = true;
        isPvp = p.isPvp();
        opponentEntityId = p.opponentEntityId();
        opponentName = p.opponentName();
        isKingCat = p.isKingCat();
        momentum = p.initialMomentum();
        totalDurationTicks = p.totalDurationTicks();
        remainingTicks = p.totalDurationTicks();
        introTicksLeft = p.introTicks();
        combo = 0;

        activeQte = null;
        promptSubmitted = false;
        holdingSpace = false;
        holdChargeProgress = 0.0f;
        feedbackCode = DuelSyncPayload.FEEDBACK_NONE;
        feedbackTicks = 0;
        screenShakeTicks = 0;
        endBannerTicks = 0;
        pendingCameraStart = true;
        pendingCameraRestore = false;
    }

    public static void onQtePrompt(QtePromptPayload p) {
        if (!inDuel) {
            return;
        }
        promptId = p.promptId();
        activeQte = QteType.byOrdinal(p.qteTypeOrdinal());
        promptTotalTicks = Math.max(1, p.durationTicks());
        promptElapsedTicks = 0;
        promptSubmitted = false;
        holdZoneStart = p.holdZoneStart();
        holdZoneEnd = p.holdZoneEnd();
        holdingSpace = false;
        holdChargeProgress = 0.0f;
    }

    public static void onDuelSync(DuelSyncPayload p) {
        if (!inDuel) {
            return;
        }
        momentum = p.momentum();
        remainingTicks = p.remainingTicks();
        combo = p.combo();
        if (p.feedbackCode() != DuelSyncPayload.FEEDBACK_NONE) {
            feedbackCode = p.feedbackCode();
            feedbackTicks = 18;
            if (p.feedbackCode() == DuelSyncPayload.FEEDBACK_SLAMMED || p.feedbackCode() == DuelSyncPayload.FEEDBACK_PERFECT) {
                screenShakeTicks = 10;
            }
        }
    }

    public static void onDuelEnd(DuelEndPayload p) {
        inDuel = false;
        activeQte = null;
        holdingSpace = false;
        holdChargeProgress = 0.0f;
        endBannerOutcome = p.outcomeCode();
        endBannerTicks = (p.outcomeCode() == DuelEndPayload.OUTCOME_INTERRUPTED) ? 0 : 50;
        if (p.outcomeCode() == DuelEndPayload.OUTCOME_LOSE) {
            screenShakeTicks = 14;
        }
        pendingCameraStart = false;
        pendingCameraRestore = true;
    }

    public static void onSyncShame(SyncShamePayload p) {
        if (p.shameData().hasShame()) {
            SHAME_MAP.put(p.playerEntityId(), p.shameData());
        } else {
            SHAME_MAP.remove(p.playerEntityId());
        }
    }

    public static void onSyncDuelPose(SyncDuelPosePayload p) {
        if (!p.dueling()) {
            POSE_MAP.remove(p.entityId());
            return;
        }
        EntityPoseState state = POSE_MAP.computeIfAbsent(p.entityId(), k -> new EntityPoseState());
        state.dueling = true;
        state.targetEntityId = p.targetEntityId();
        state.tiltDir = p.tiltDir();
        state.tiltTicksLeft = p.tiltDurationTicks();
        state.slamming = p.slamming();
        state.isKingCat = p.isKingCat();
    }

    public static void tickClient() {
        if (introTicksLeft > 0) {
            introTicksLeft--;
        }
        if (feedbackTicks > 0) {
            feedbackTicks--;
        }
        if (screenShakeTicks > 0) {
            screenShakeTicks--;
        }
        if (endBannerTicks > 0) {
            endBannerTicks--;
        }

        if (inDuel && activeQte != null) {
            promptElapsedTicks++;
            if (activeQte == QteType.HOLD_LAOWU && holdingSpace && !promptSubmitted) {
                holdChargeProgress = Math.min(1.0f, holdChargeProgress + (1.0f / Math.max(12, promptTotalTicks - 4)));
            }
            if (promptElapsedTicks > promptTotalTicks + 6) {
                activeQte = null;
                holdingSpace = false;
            }
        }

        for (EntityPoseState state : POSE_MAP.values()) {
            if (state.tiltTicksLeft > 0) {
                state.tiltTicksLeft--;
                if (state.tiltTicksLeft == 0) {
                    state.tiltDir = 0;
                    state.slamming = false;
                }
            }
        }
    }

    public static void resetAll() {
        inDuel = false;
        activeQte = null;
        holdingSpace = false;
        introTicksLeft = 0;
        feedbackTicks = 0;
        screenShakeTicks = 0;
        endBannerTicks = 0;
        pendingCameraStart = false;
        pendingCameraRestore = false;
        SHAME_MAP.clear();
        POSE_MAP.clear();
    }
}
