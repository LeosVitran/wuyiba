package com.wuyiba.duel;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class DuelSession {
    public static final int INTRO_TICKS = 30;
    public static final int DURATION_TICKS = 300; // 15 seconds

    public final UUID sessionId = UUID.randomUUID();
    public final boolean isPvp;
    public final ServerPlayer playerA;
    @Nullable
    public final ServerPlayer playerB;
    @Nullable
    public final Cat cat;
    public final CatDifficulty difficulty;
    public final boolean isKingCat;

    public final Vec3 anchorA;
    public final Vec3 anchorB;

    public int introTicksLeft = INTRO_TICKS;
    public int remainingTicks = DURATION_TICKS;
    public int momentum;
    public int comboA = 0;
    public int comboB = 0;

    public int promptId = 0;
    @Nullable
    public QteType activeQte = null;
    public int promptTicksLeft = 0;
    public int nextPromptCooldown = 10;
    public boolean respondedA = false;
    public boolean respondedB = false;
    public float holdZoneStart = 0.55f;
    public float holdZoneEnd = 0.78f;

    public int drainAccumulator = 0;
    public boolean finished = false;

    private DuelSession(
            boolean isPvp,
            ServerPlayer playerA,
            @Nullable ServerPlayer playerB,
            @Nullable Cat cat,
            CatDifficulty difficulty,
            boolean isKingCat,
            Vec3 anchorA,
            Vec3 anchorB
    ) {
        this.isPvp = isPvp;
        this.playerA = playerA;
        this.playerB = playerB;
        this.cat = cat;
        this.difficulty = difficulty;
        this.isKingCat = isKingCat;
        this.anchorA = anchorA;
        this.anchorB = anchorB;
        this.momentum = isPvp ? 50 : difficulty.initialMomentum();
    }

    public static DuelSession createCatDuel(
            ServerPlayer player,
            Cat cat,
            CatDifficulty difficulty,
            boolean isKingCat,
            Vec3 anchorPlayer,
            Vec3 anchorCat
    ) {
        return new DuelSession(false, player, null, cat, difficulty, isKingCat, anchorPlayer, anchorCat);
    }

    public static DuelSession createPvpDuel(
            ServerPlayer playerA,
            ServerPlayer playerB,
            Vec3 anchorA,
            Vec3 anchorB
    ) {
        return new DuelSession(true, playerA, playerB, null, CatDifficulty.STANDARD, false, anchorA, anchorB);
    }

    public LivingEntity getOpponentOf(ServerPlayer player) {
        if (player == playerA) {
            return isPvp ? playerB : cat;
        }
        return playerA;
    }

    public boolean involvesPlayer(UUID uuid) {
        if (playerA.getUUID().equals(uuid)) {
            return true;
        }
        return playerB != null && playerB.getUUID().equals(uuid);
    }

    public boolean involvesEntity(int entityId) {
        if (playerA.getId() == entityId) {
            return true;
        }
        if (playerB != null && playerB.getId() == entityId) {
            return true;
        }
        return cat != null && cat.getId() == entityId;
    }

    public int getMomentumFor(ServerPlayer player) {
        return player == playerA ? momentum : (100 - momentum);
    }

    public int getComboFor(ServerPlayer player) {
        return player == playerA ? comboA : comboB;
    }

    public void adjustMomentumFor(ServerPlayer player, int delta) {
        if (player == playerA) {
            momentum = Math.clamp(momentum + delta, 0, 100);
        } else {
            momentum = Math.clamp(momentum - delta, 0, 100);
        }
    }
}
