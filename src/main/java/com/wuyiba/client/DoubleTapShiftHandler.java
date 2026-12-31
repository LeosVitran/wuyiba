package com.wuyiba.client;

import com.wuyiba.config.WuYiBaConfig;
import com.wuyiba.network.ModNetwork;
import com.wuyiba.network.StartCatDuelPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Zero-conflict trigger: aim at a wild adult cat within 5.5 blocks and double-tap Shift
 * (default 600ms window, <= 400ms first-tap max, plus 600ms grace target lock).
 */
public final class DoubleTapShiftHandler {
    private static final double HOVER_RANGE = 5.5;
    private static final double GRACE_LOCK_RANGE = 6.2;

    private static boolean wasShiftDown = false;
    private static long firstPressStartMs = 0L;
    private static int candidateCatId = -1;

    private static int lockedCatId = -1;
    private static long confirmWindowStartMs = 0L;
    private static long confirmWindowEndMs = 0L;

    @Nullable
    private static Cat hoveredCat = null;

    private DoubleTapShiftHandler() {}

    public static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null || ClientDuelState.isInDuel()) {
            reset();
            return;
        }

        long now = System.currentTimeMillis();
        hoveredCat = findAimedWildCat(player);

        // Expire confirm window if timed out or cat left range
        if (lockedCatId != -1) {
            Entity locked = mc.level.getEntity(lockedCatId);
            if (now > confirmWindowEndMs || !(locked instanceof Cat c) || !isValidWildCat(c) || player.distanceTo(c) > GRACE_LOCK_RANGE) {
                lockedCatId = -1;
            }
        }

        boolean shiftDown = mc.options.keyShift.isDown();
        int firstPressMaxMs = WuYiBaConfig.CLIENT.firstPressMaxMs.get();
        int windowMs = WuYiBaConfig.CLIENT.doubleTapWindowMs.get();

        if (shiftDown && !wasShiftDown) {
            // Second tap inside the 0.6s grace window -> fire WuYiBa!
            if (lockedCatId != -1 && now <= confirmWindowEndMs) {
                int targetId = lockedCatId;
                reset();
                wasShiftDown = true;
                ModNetwork.sendToServer(new StartCatDuelPayload(targetId));
                return;
            }
            // First tap while aiming at a valid wild cat
            if (hoveredCat != null) {
                firstPressStartMs = now;
                candidateCatId = hoveredCat.getId();
            } else {
                candidateCatId = -1;
            }
        } else if (!shiftDown && wasShiftDown) {
            // Released first tap: check it wasn't a long sneak hold
            if (candidateCatId != -1 && (now - firstPressStartMs) <= firstPressMaxMs) {
                lockedCatId = candidateCatId;
                confirmWindowStartMs = now;
                confirmWindowEndMs = now + windowMs;
            }
            candidateCatId = -1;
        }

        wasShiftDown = shiftDown;
    }

    public static boolean isHoveringCat() {
        return hoveredCat != null;
    }

    public static boolean isAwaitingSecondTap() {
        return lockedCatId != -1 && System.currentTimeMillis() <= confirmWindowEndMs;
    }

    public static float getConfirmRemainingRatio() {
        if (!isAwaitingSecondTap()) {
            return 0.0f;
        }
        long total = Math.max(1L, confirmWindowEndMs - confirmWindowStartMs);
        long left = Math.max(0L, confirmWindowEndMs - System.currentTimeMillis());
        return (float) left / (float) total;
    }

    public static void reset() {
        wasShiftDown = false;
        candidateCatId = -1;
        lockedCatId = -1;
        hoveredCat = null;
    }

    @Nullable
    private static Cat findAimedWildCat(LocalPlayer player) {
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(HOVER_RANGE));
        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(HOVER_RANGE)).inflate(1.25);

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                player,
                eye,
                end,
                searchBox,
                e -> e instanceof Cat c && isValidWildCat(c) && player.hasLineOfSight(c),
                HOVER_RANGE * HOVER_RANGE
        );
        if (hit != null && hit.getEntity() instanceof Cat c) {
            return c;
        }

        // Slight forgiving cone fallback so slightly moving cats don't flicker off-reticle
        Cat best = null;
        double bestDot = 0.965; // ~15 degree cone
        for (Cat cat : player.level().getEntitiesOfClass(Cat.class, player.getBoundingBox().inflate(HOVER_RANGE), DoubleTapShiftHandler::isValidWildCat)) {
            if (!player.hasLineOfSight(cat)) {
                continue;
            }
            Vec3 toCat = cat.getBoundingBox().getCenter().subtract(eye).normalize();
            double dot = look.dot(toCat);
            if (dot > bestDot) {
                bestDot = dot;
                best = cat;
            }
        }
        return best;
    }

    private static boolean isValidWildCat(Cat cat) {
        return cat.isAlive() && !cat.isTame() && !cat.isBaby();
    }
}
