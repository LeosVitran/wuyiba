package com.wuyiba.duel;

import com.wuyiba.config.WuYiBaConfig;
import com.wuyiba.data.ModAttachments;
import com.wuyiba.data.ShameData;
import com.wuyiba.network.*;
import com.wuyiba.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class DuelManager {
    private static final Map<UUID, DuelSession> PLAYER_SESSIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, DuelSession> CAT_SESSIONS = new ConcurrentHashMap<>();
    private static final Set<DuelSession> ACTIVE_SESSIONS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, PvpInvite> PVP_INVITES = new ConcurrentHashMap<>();

    private static final long PVP_INVITE_LIFETIME_TICKS = 400L; // 20s
    private static final double CAT_TRIGGER_MAX_DIST = 6.2;

    private record PvpInvite(UUID challengerId, String challengerName, long expireTick) {}

    private DuelManager() {}

    public static boolean isPlayerInDuel(UUID playerId) {
        return PLAYER_SESSIONS.containsKey(playerId);
    }

    public static void enforcePronePose(ServerPlayer player) {
        if (isPlayerInDuel(player.getUUID())) {
            player.setForcedPose(Pose.SWIMMING);
            if (!player.hasPose(Pose.SWIMMING)) {
                player.setPose(Pose.SWIMMING);
            }
        }
    }

    public static boolean isCatInDuel(Cat cat) {
        return CAT_SESSIONS.containsKey(cat.getUUID());
    }

    @Nullable
    public static LivingEntity getCatOpponent(Cat cat) {
        DuelSession session = CAT_SESSIONS.get(cat.getUUID());
        return session != null ? session.playerA : null;
    }

    public static void clearAll() {
        for (DuelSession session : new ArrayList<>(ACTIVE_SESSIONS)) {
            cleanupSession(session, DuelEndPayload.OUTCOME_INTERRUPTED, false);
        }
        PLAYER_SESSIONS.clear();
        CAT_SESSIONS.clear();
        ACTIVE_SESSIONS.clear();
        PVP_INVITES.clear();
    }

    // ==================== PvE: Player vs Wild Cat ====================

    public static void tryStartCatDuel(ServerPlayer player, int catEntityId) {
        if (!canPlayerEnterDuel(player)) {
            player.displayClientMessage(Component.translatable("wuyiba.msg.cannot_start").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        ServerLevel level = player.serverLevel();
        Entity target = level.getEntity(catEntityId);
        if (!(target instanceof Cat cat) || !cat.isAlive() || cat.isTame() || cat.isBaby()) {
            return;
        }
        if (CAT_SESSIONS.containsKey(cat.getUUID())) {
            return;
        }
        if (player.distanceTo(cat) > CAT_TRIGGER_MAX_DIST || !player.hasLineOfSight(cat)) {
            return;
        }

        long now = level.getGameTime();
        long cooldownUntil = cat.getData(ModAttachments.CAT_COOLDOWN_UNTIL);
        if (cooldownUntil > now) {
            long secLeft = Math.max(1L, (cooldownUntil - now + 19L) / 20L);
            player.displayClientMessage(Component.translatable("wuyiba.msg.cat_cooldown", secLeft)
                    .withStyle(ChatFormatting.GOLD), true);
            return;
        }

        // Roll legendary Laowu Cat King once per wild cat
        int kingState = cat.getData(ModAttachments.KING_CAT_STATE);
        boolean isKingCat;
        if (kingState == 0) {
            isKingCat = level.getRandom().nextDouble() < WuYiBaConfig.SERVER.kingCatChance.get();
            cat.setData(ModAttachments.KING_CAT_STATE, isKingCat ? 2 : 1);
        } else {
            isKingCat = kingState == 2;
        }

        CatDifficulty difficulty = CatDifficulty.resolve(cat, isKingCat);

        // Align player cleanly ~2.0 blocks in front of the cat if clear
        Vec3 catPos = cat.position();
        Vec3 playerPos = computeNiceAnchor(level, catPos, player.position(), 2.0);
        teleportAndFace(player, playerPos, catPos);
        faceTarget(cat, playerPos);

        // Inject high-priority duel AI goal onto cat once
        ensureCatDuelGoal(cat);

        DuelSession session = DuelSession.createCatDuel(player, cat, difficulty, isKingCat, playerPos, catPos);
        registerSession(session);

        player.setForcedPose(Pose.SWIMMING);
        player.setPose(Pose.SWIMMING);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;

        level.playSound(null, cat.blockPosition(), ModSounds.LAOWU_START.get(), SoundSource.NEUTRAL, 1.2F, isKingCat ? 0.72F : 1.0F);
        if (isKingCat) {
            player.sendSystemMessage(Component.translatable("wuyiba.msg.king_cat").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            level.sendParticles(ParticleTypes.FLAME, cat.getX(), cat.getY() + 0.5, cat.getZ(), 18, 0.35, 0.3, 0.35, 0.03);
        }

        ModNetwork.sendToPlayer(player, new DuelStartPayload(
                false,
                cat.getId(),
                isKingCat ? "耄耋猫王" : cat.getDisplayName().getString(),
                isKingCat,
                session.momentum,
                DuelSession.DURATION_TICKS,
                DuelSession.INTRO_TICKS
        ));
        broadcastPose(player, true, cat.getId(), 0, 0, false, false);
        broadcastPose(cat, true, player.getId(), 0, 0, false, isKingCat);
    }

    // ==================== PvP: Chat Easter Egg ("吴一把") ====================

    public static void createPvpInvite(ServerPlayer challenger) {
        if (!canPlayerEnterDuel(challenger)) {
            challenger.displayClientMessage(Component.translatable("wuyiba.msg.cannot_start").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        ServerLevel level = challenger.serverLevel();
        long expireTick = level.getGameTime() + PVP_INVITE_LIFETIME_TICKS;
        PVP_INVITES.put(challenger.getUUID(), new PvpInvite(challenger.getUUID(), challenger.getName().getString(), expireTick));

        double range = WuYiBaConfig.SERVER.pvpInviteRange.get();
        Component acceptBtn = Component.translatable("wuyiba.msg.pvp_accept_btn")
                .withStyle(Style.EMPTY
                        .withColor(ChatFormatting.GOLD)
                        .withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/laowu accept " + challenger.getUUID()))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("点击和 " + challenger.getName().getString() + " 趴地互吴！"))));

        Component inviteLine = Component.translatable("wuyiba.msg.pvp_invite", challenger.getName().getString())
                .withStyle(ChatFormatting.AQUA)
                .append(acceptBtn);

        for (ServerPlayer other : level.players()) {
            if (other == challenger) {
                continue;
            }
            if (other.distanceTo(challenger) <= range) {
                other.sendSystemMessage(inviteLine);
            }
        }
        challenger.sendSystemMessage(Component.translatable("wuyiba.msg.pvp_invite_sent").withStyle(ChatFormatting.GREEN));
        level.playSound(null, challenger.blockPosition(), ModSounds.LAOWU_START.get(), SoundSource.PLAYERS, 1.0F, 1.05F);
    }

    public static void tryAcceptPvpInvite(ServerPlayer acceptor, UUID challengerId) {
        if (acceptor.getUUID().equals(challengerId)) {
            acceptor.sendSystemMessage(Component.translatable("wuyiba.msg.pvp_self").withStyle(ChatFormatting.YELLOW));
            return;
        }
        PvpInvite invite = PVP_INVITES.get(challengerId);
        ServerLevel level = acceptor.serverLevel();
        if (invite == null || invite.expireTick() < level.getGameTime()) {
            PVP_INVITES.remove(challengerId);
            acceptor.sendSystemMessage(Component.translatable("wuyiba.msg.pvp_invite_expired").withStyle(ChatFormatting.RED));
            return;
        }
        ServerPlayer challenger = level.getServer().getPlayerList().getPlayer(challengerId);
        if (challenger == null || challenger.level() != level || !canPlayerEnterDuel(challenger) || !canPlayerEnterDuel(acceptor)) {
            PVP_INVITES.remove(challengerId);
            acceptor.sendSystemMessage(Component.translatable("wuyiba.msg.pvp_invite_expired").withStyle(ChatFormatting.RED));
            return;
        }
        double maxDist = WuYiBaConfig.SERVER.pvpAcceptMaxDistance.get();
        if (acceptor.distanceTo(challenger) > maxDist) {
            acceptor.sendSystemMessage(Component.translatable("wuyiba.msg.pvp_too_far").withStyle(ChatFormatting.YELLOW));
            return;
        }

        PVP_INVITES.remove(challengerId);

        Vec3 posA = challenger.position();
        Vec3 posB = computeNiceAnchor(level, posA, acceptor.position(), 2.2);
        teleportAndFace(challenger, posA, posB);
        teleportAndFace(acceptor, posB, posA);

        DuelSession session = DuelSession.createPvpDuel(challenger, acceptor, posA, posB);
        registerSession(session);

        challenger.setForcedPose(Pose.SWIMMING);
        challenger.setPose(Pose.SWIMMING);
        acceptor.setForcedPose(Pose.SWIMMING);
        acceptor.setPose(Pose.SWIMMING);
        challenger.setDeltaMovement(Vec3.ZERO);
        acceptor.setDeltaMovement(Vec3.ZERO);
        challenger.hurtMarked = true;
        acceptor.hurtMarked = true;

        level.playSound(null, challenger.blockPosition(), ModSounds.LAOWU_START.get(), SoundSource.PLAYERS, 1.2F, 0.95F);

        ModNetwork.sendToPlayer(challenger, new DuelStartPayload(
                true, acceptor.getId(), acceptor.getName().getString(), false, 50,
                DuelSession.DURATION_TICKS, DuelSession.INTRO_TICKS));
        ModNetwork.sendToPlayer(acceptor, new DuelStartPayload(
                true, challenger.getId(), challenger.getName().getString(), false, 50,
                DuelSession.DURATION_TICKS, DuelSession.INTRO_TICKS));

        broadcastPose(challenger, true, acceptor.getId(), 0, 0, false, false);
        broadcastPose(acceptor, true, challenger.getId(), 0, 0, false, false);
    }

    // ==================== Server Tick & QTE Engine ====================

    public static void tickServer(MinecraftServer server) {
        long gameTime = server.overworld().getGameTime();
        PVP_INVITES.entrySet().removeIf(e -> e.getValue().expireTick() < gameTime);

        for (DuelSession session : new ArrayList<>(ACTIVE_SESSIONS)) {
            if (session.finished) {
                continue;
            }
            tickSession(session);
        }

        // Easter egg: every 40 ticks, wild cats hiss disdainfully at players wearing 【哈不过基米】
        if (gameTime % 40L == 0L) {
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                if (isPlayerInDuel(sp.getUUID())) {
                    continue;
                }
                ShameData shame = sp.getData(ModAttachments.SHAME_DATA);
                if (shame.kind() == ShameData.Kind.CAT) {
                    AABB box = sp.getBoundingBox().inflate(5.0);
                    List<Cat> cats = sp.serverLevel().getEntitiesOfClass(Cat.class, box, c -> !c.isTame() && c.isAlive() && !isCatInDuel(c));
                    if (!cats.isEmpty() && sp.getRandom().nextFloat() < 0.35F) {
                        Cat mockCat = cats.get(0);
                        mockCat.getLookControl().setLookAt(sp, 60.0F, 60.0F);
                        sp.serverLevel().playSound(null, mockCat.blockPosition(), ModSounds.HISS.get(), SoundSource.NEUTRAL, 0.7F, 1.15F);
                    }
                }
            }
        }
    }

    private static void tickSession(DuelSession session) {
        ServerPlayer playerA = session.playerA;
        if (!playerA.isAlive() || playerA.isRemoved()) {
            interruptSession(session);
            return;
        }
        LivingEntity opp = session.getOpponentOf(playerA);
        if (opp == null || !opp.isAlive() || opp.isRemoved() || opp.level() != playerA.level()) {
            interruptSession(session);
            return;
        }
        if (playerA.distanceTo(opp) > 6.5) {
            interruptSession(session);
            return;
        }

        ServerLevel level = playerA.serverLevel();

        // Keep prone stance & facing locked
        holdProneStance(playerA, session.anchorA, opp.position());
        if (session.isPvp && session.playerB != null) {
            holdProneStance(session.playerB, session.anchorB, playerA.position());
        } else if (session.cat != null) {
            faceTarget(session.cat, playerA.position());
            if (session.remainingTicks % 10 == 0) {
                level.sendParticles(
                        session.isKingCat ? ParticleTypes.FLAME : ParticleTypes.ANGRY_VILLAGER,
                        session.cat.getX(), session.cat.getY() + 0.65, session.cat.getZ(),
                        1, 0.2, 0.1, 0.2, 0.01);
            }
        }

        // Optional safe mode: nearby hostile mobs ignore dueling players
        if (WuYiBaConfig.SERVER.duelSafeMode.get() && (session.remainingTicks % 10 == 0)) {
            pacifyMobsNear(level, playerA);
            if (session.playerB != null) {
                pacifyMobsNear(level, session.playerB);
            }
        }

        // Intro countdown phase
        if (session.introTicksLeft > 0) {
            session.introTicksLeft--;
            return;
        }

        // Active QTE phase
        session.remainingTicks--;

        // Natural momentum drain in PvE
        if (!session.isPvp) {
            session.drainAccumulator++;
            if (session.drainAccumulator >= 20) {
                session.drainAccumulator = 0;
                session.momentum = Math.clamp(session.momentum - session.difficulty.drainPerSecond(), 0, 100);
                syncState(session, DuelSyncPayload.FEEDBACK_NONE);
                if (checkWinLose(session)) {
                    return;
                }
            }
        }

        // Manage active QTE prompt timeout or schedule next prompt
        if (session.activeQte != null) {
            session.promptTicksLeft--;
            if (session.promptTicksLeft <= 0) {
                handlePromptTimeout(session);
                if (session.finished) {
                    return;
                }
            }
        } else {
            session.nextPromptCooldown--;
            if (session.nextPromptCooldown <= 0) {
                spawnNextPrompt(session);
            }
        }

        // Periodic tick sync
        if (session.remainingTicks % 5 == 0) {
            syncState(session, DuelSyncPayload.FEEDBACK_NONE);
        }

        // Time up resolution
        if (session.remainingTicks <= 0) {
            if (session.isPvp && session.playerB != null) {
                if (session.momentum >= 50) {
                    finishPvp(session, session.playerA, session.playerB);
                } else {
                    finishPvp(session, session.playerB, session.playerA);
                }
            } else {
                if (session.momentum >= 55) {
                    finishCatWin(session);
                } else {
                    finishCatLose(session);
                }
            }
        }
    }

    private static void spawnNextPrompt(DuelSession session) {
        RandomSource rand = session.playerA.getRandom();
        QteType next;
        float r = rand.nextFloat();
        if (r < session.difficulty.slamChance()) {
            next = QteType.PARRY_SLAM;
        } else if (r < session.difficulty.slamChance() + session.difficulty.holdChance()) {
            next = QteType.HOLD_LAOWU;
        } else {
            next = rand.nextBoolean() ? QteType.TILT_LEFT : QteType.TILT_RIGHT;
        }

        session.promptId++;
        session.activeQte = next;
        session.respondedA = false;
        session.respondedB = false;

        int clientTicks;
        if (next == QteType.HOLD_LAOWU) {
            clientTicks = 34; // 1.7s to charge and release
            session.holdZoneStart = 0.50f + rand.nextFloat() * 0.16f;
            session.holdZoneEnd = Math.min(0.90f, session.holdZoneStart + 0.22f);
        } else if (next == QteType.PARRY_SLAM) {
            clientTicks = Math.max(10, session.difficulty.promptTicks() - 2);
        } else {
            clientTicks = session.difficulty.promptTicks();
        }
        // Server waits +4 ticks grace window for network latency
        session.promptTicksLeft = clientTicks + 4;

        QtePromptPayload payload = new QtePromptPayload(
                session.promptId, next.ordinal(), clientTicks, session.holdZoneStart, session.holdZoneEnd);
        ModNetwork.sendToPlayer(session.playerA, payload);
        if (session.isPvp && session.playerB != null) {
            ModNetwork.sendToPlayer(session.playerB, payload);
        }

        // Visual & sound cue on cat / players
        ServerLevel level = session.playerA.serverLevel();
        if (next == QteType.PARRY_SLAM) {
            if (!session.isPvp && session.cat != null) {
                broadcastPose(session.cat, true, session.playerA.getId(), 0, 12, true, session.isKingCat);
                level.playSound(null, session.cat.blockPosition(), ModSounds.SLAM.get(), SoundSource.NEUTRAL, 1.15F, 1.0F);
                level.sendParticles(ParticleTypes.CLOUD, session.cat.getX(), session.cat.getY() + 0.15, session.cat.getZ(), 10, 0.35, 0.05, 0.35, 0.04);
            } else {
                level.playSound(null, session.playerA.blockPosition(), ModSounds.SLAM.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        } else if (next == QteType.HOLD_LAOWU) {
            Entity src = session.cat != null ? session.cat : session.playerA;
            level.playSound(null, src.blockPosition(), ModSounds.LAOWU_LONG.get(), SoundSource.NEUTRAL, 1.0F, 0.9F);
        } else {
            int catTilt = (next == QteType.TILT_LEFT) ? 1 : -1;
            if (!session.isPvp && session.cat != null) {
                broadcastPose(session.cat, true, session.playerA.getId(), catTilt, 12, false, session.isKingCat);
                level.playSound(null, session.cat.blockPosition(), ModSounds.HISS.get(), SoundSource.NEUTRAL, 0.9F, 0.95F + rand.nextFloat() * 0.2F);
            }
        }
    }

    public static void handleQteInput(ServerPlayer player, int promptId, int resultCode) {
        DuelSession session = PLAYER_SESSIONS.get(player.getUUID());
        if (session == null || session.finished || session.activeQte == null || session.promptId != promptId) {
            return;
        }
        boolean isA = (player == session.playerA);
        if (isA && session.respondedA) {
            return;
        }
        if (!isA && session.respondedB) {
            return;
        }
        if (isA) {
            session.respondedA = true;
        } else {
            session.respondedB = true;
        }

        QteType qte = session.activeQte;
        ServerLevel level = player.serverLevel();
        int feedback;
        int delta;
        boolean success = resultCode != QteInputPayload.RESULT_FAIL;

        if (success) {
            int combo = isA ? ++session.comboA : ++session.comboB;
            float mult = combo >= 3 ? 1.25f : 1.0f;
            int baseGain = switch (qte) {
                case TILT_LEFT, TILT_RIGHT -> 9;
                case HOLD_LAOWU -> (resultCode == QteInputPayload.RESULT_PERFECT) ? 18 : 8;
                case PARRY_SLAM -> 20;
            };
            delta = Math.round(baseGain * mult);
            feedback = (resultCode == QteInputPayload.RESULT_PERFECT || qte == QteType.PARRY_SLAM)
                    ? DuelSyncPayload.FEEDBACK_PERFECT
                    : DuelSyncPayload.FEEDBACK_HIT;

            int tiltDir = switch (qte) {
                case TILT_LEFT -> -1;
                case TILT_RIGHT -> 1;
                default -> 0;
            };
            LivingEntity opp = session.getOpponentOf(player);
            broadcastPose(player, true, opp != null ? opp.getId() : -1, tiltDir, 10, qte == QteType.PARRY_SLAM, false);

            level.playSound(null, player.blockPosition(),
                    qte == QteType.HOLD_LAOWU ? ModSounds.LAOWU_LONG.get() : ModSounds.HISS.get(),
                    SoundSource.PLAYERS, 1.0F, 0.9F + Math.min(combo, 6) * 0.06F);
            level.sendParticles(ParticleTypes.SONIC_BOOM, player.getX(), player.getY() + 0.45, player.getZ(), 1, 0, 0, 0, 0);
        } else {
            if (isA) {
                session.comboA = 0;
            } else {
                session.comboB = 0;
            }
            delta = switch (qte) {
                case TILT_LEFT, TILT_RIGHT -> -9;
                case HOLD_LAOWU -> -8;
                case PARRY_SLAM -> -22;
            };
            feedback = (qte == QteType.PARRY_SLAM) ? DuelSyncPayload.FEEDBACK_SLAMMED : DuelSyncPayload.FEEDBACK_MISS;
            level.playSound(null, player.blockPosition(), ModSounds.HISS.get(), SoundSource.PLAYERS, 0.85F, 0.78F);
        }

        session.adjustMomentumFor(player, delta);
        syncState(session, feedback);

        if (checkWinLose(session)) {
            return;
        }

        // Advance immediately once all participants have responded
        boolean allDone = !session.isPvp || (session.respondedA && session.respondedB);
        if (allDone) {
            clearActivePrompt(session);
        }
    }

    private static void handlePromptTimeout(DuelSession session) {
        QteType qte = session.activeQte;
        if (qte == null) {
            return;
        }
        int missPenalty = (qte == QteType.PARRY_SLAM) ? -22 : -9;
        int feedback = (qte == QteType.PARRY_SLAM) ? DuelSyncPayload.FEEDBACK_SLAMMED : DuelSyncPayload.FEEDBACK_MISS;

        if (!session.respondedA) {
            session.comboA = 0;
            session.adjustMomentumFor(session.playerA, missPenalty);
        }
        if (session.isPvp && session.playerB != null && !session.respondedB) {
            session.comboB = 0;
            session.adjustMomentumFor(session.playerB, missPenalty);
        }

        syncState(session, feedback);
        if (!checkWinLose(session)) {
            clearActivePrompt(session);
        }
    }

    private static void clearActivePrompt(DuelSession session) {
        session.activeQte = null;
        session.promptTicksLeft = 0;
        session.nextPromptCooldown = session.isPvp ? 12 : (session.isKingCat ? 8 : 11);
        if (!session.isPvp && session.cat != null) {
            broadcastPose(session.cat, true, session.playerA.getId(), 0, 0, false, session.isKingCat);
        }
    }

    private static boolean checkWinLose(DuelSession session) {
        if (session.isPvp && session.playerB != null) {
            if (session.momentum >= 100) {
                finishPvp(session, session.playerA, session.playerB);
                return true;
            }
            if (session.momentum <= 0) {
                finishPvp(session, session.playerB, session.playerA);
                return true;
            }
            return false;
        } else {
            if (session.momentum >= 100) {
                finishCatWin(session);
                return true;
            }
            if (session.momentum <= 0) {
                finishCatLose(session);
                return true;
            }
            return false;
        }
    }

    // ==================== Resolution & Permanent Shame ====================

    private static void finishCatWin(DuelSession session) {
        ServerPlayer player = session.playerA;
        Cat cat = session.cat;
        ServerLevel level = player.serverLevel();

        cleanupSession(session, DuelEndPayload.OUTCOME_WIN, false);

        if (cat != null && cat.isAlive()) {
            cat.tame(player);
            cat.setOrderedToSit(true);
            cat.setInSittingPose(true);
            cat.setData(ModAttachments.LAOWU_CONQUERED, true);
            level.broadcastEntityEvent(cat, (byte) 7); // vanilla taming hearts
            level.sendParticles(ParticleTypes.HEART, cat.getX(), cat.getY() + 0.6, cat.getZ(), 10, 0.35, 0.3, 0.35, 0.05);
            level.playSound(null, cat.blockPosition(), ModSounds.WIN.get(), SoundSource.NEUTRAL, 1.2F, 1.0F);
        }

        ShameData currentShame = player.getData(ModAttachments.SHAME_DATA);
        if (currentShame.isClearedByCatWin()) {
            setShame(player, ShameData.NONE);
            player.sendSystemMessage(Component.translatable("wuyiba.msg.win_cat_redeem").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        } else if (session.isKingCat) {
            player.sendSystemMessage(Component.translatable("wuyiba.msg.king_cat_win").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        } else {
            player.sendSystemMessage(Component.translatable("wuyiba.msg.win_cat").withStyle(ChatFormatting.GREEN));
        }
    }

    private static void finishCatLose(DuelSession session) {
        ServerPlayer player = session.playerA;
        Cat cat = session.cat;
        ServerLevel level = player.serverLevel();

        cleanupSession(session, DuelEndPayload.OUTCOME_LOSE, false);

        // Knockback from cat's finishing Laowu Slam (0 damage)
        if (cat != null && cat.isAlive()) {
            applySlamKnockback(player, cat.position());
            long cooldownTicks = WuYiBaConfig.SERVER.catCooldownSeconds.get() * 20L;
            cat.setData(ModAttachments.CAT_COOLDOWN_UNTIL, level.getGameTime() + cooldownTicks);
            level.playSound(null, cat.blockPosition(), ModSounds.LOSE.get(), SoundSource.NEUTRAL, 1.3F, 1.0F);
            level.sendParticles(ParticleTypes.EXPLOSION, cat.getX(), cat.getY() + 0.35, cat.getZ(), 1, 0, 0, 0, 0);
        }

        setShame(player, ShameData.byCat());
        player.sendSystemMessage(Component.translatable("wuyiba.msg.lose_cat").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
    }

    private static void finishPvp(DuelSession session, ServerPlayer winner, ServerPlayer loser) {
        ServerLevel level = winner.serverLevel();

        // Send personalized win/lose end packets before cleaning up
        session.finished = true;
        unregisterSession(session);
        releasePlayerPose(winner);
        releasePlayerPose(loser);

        ModNetwork.sendToPlayer(winner, new DuelEndPayload(DuelEndPayload.OUTCOME_WIN));
        ModNetwork.sendToPlayer(loser, new DuelEndPayload(DuelEndPayload.OUTCOME_LOSE));

        applySlamKnockback(loser, winner.position());
        level.playSound(null, loser.blockPosition(), ModSounds.LOSE.get(), SoundSource.PLAYERS, 1.3F, 1.0F);
        level.sendParticles(ParticleTypes.EXPLOSION, loser.getX(), loser.getY() + 0.5, loser.getZ(), 1, 0, 0, 0, 0);

        String winnerName = winner.getName().getString();
        String loserName = loser.getName().getString();

        // Apply custom player-ID shame to loser: 【哈不过 <胜者名字>】
        setShame(loser, ShameData.byPlayer(winnerName));
        loser.sendSystemMessage(Component.translatable("wuyiba.msg.lose_pvp", winnerName, winnerName)
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));

        // Clear player-inflicted shame if winner was carrying one (cat shame still requires beating a cat!)
        ShameData winnerShame = winner.getData(ModAttachments.SHAME_DATA);
        if (winnerShame.isClearedByPvpWin()) {
            setShame(winner, ShameData.NONE);
            winner.sendSystemMessage(Component.translatable("wuyiba.msg.win_pvp_redeem", loserName)
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        } else {
            winner.sendSystemMessage(Component.translatable("wuyiba.msg.win_pvp", loserName)
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }

        // Server-wide news flash!
        Component news = Component.translatable("wuyiba.msg.pvp_broadcast", winnerName, loserName)
                .withStyle(ChatFormatting.YELLOW);
        level.getServer().getPlayerList().broadcastSystemMessage(news, false);
    }

    public static void handleSurrender(ServerPlayer player) {
        DuelSession session = PLAYER_SESSIONS.get(player.getUUID());
        if (session == null || session.finished) {
            return;
        }
        if (session.isPvp && session.playerB != null) {
            ServerPlayer winner = (player == session.playerA) ? session.playerB : session.playerA;
            finishPvp(session, winner, player);
        } else {
            finishCatLose(session);
        }
    }

    public static void onEntityHurt(LivingEntity entity) {
        DuelSession session = null;
        if (entity instanceof ServerPlayer sp) {
            session = PLAYER_SESSIONS.get(sp.getUUID());
        } else if (entity instanceof Cat cat) {
            session = CAT_SESSIONS.get(cat.getUUID());
        }
        if (session != null && !session.finished) {
            interruptSession(session);
        }
    }

    public static void onPlayerLogout(ServerPlayer player) {
        PVP_INVITES.remove(player.getUUID());
        DuelSession session = PLAYER_SESSIONS.get(player.getUUID());
        if (session != null && !session.finished) {
            interruptSession(session);
        }
        player.setForcedPose(null);
    }

    private static void interruptSession(DuelSession session) {
        cleanupSession(session, DuelEndPayload.OUTCOME_INTERRUPTED, true);
    }

    private static void cleanupSession(DuelSession session, int outcomeForAll, boolean notifyInterrupt) {
        session.finished = true;
        unregisterSession(session);

        releasePlayerPose(session.playerA);
        ModNetwork.sendToPlayer(session.playerA, new DuelEndPayload(outcomeForAll));
        if (notifyInterrupt) {
            session.playerA.displayClientMessage(Component.translatable("wuyiba.msg.interrupted")
                    .withStyle(ChatFormatting.GRAY), true);
        }

        if (session.playerB != null) {
            releasePlayerPose(session.playerB);
            ModNetwork.sendToPlayer(session.playerB, new DuelEndPayload(outcomeForAll));
            if (notifyInterrupt) {
                session.playerB.displayClientMessage(Component.translatable("wuyiba.msg.interrupted")
                        .withStyle(ChatFormatting.GRAY), true);
            }
        }
        if (session.cat != null && session.cat.isAlive()) {
            broadcastPose(session.cat, false, -1, 0, 0, false, false);
        }
    }

    private static void releasePlayerPose(ServerPlayer player) {
        player.setForcedPose(null);
        broadcastPose(player, false, -1, 0, 0, false, false);
    }

    // ==================== Shame Sync Helpers ====================

    public static void setShame(ServerPlayer player, ShameData data) {
        player.setData(ModAttachments.SHAME_DATA, data);
        syncShameToTracking(player);
    }

    public static void syncShameToTracking(ServerPlayer player) {
        ShameData data = player.getData(ModAttachments.SHAME_DATA);
        ModNetwork.sendToTrackingAndSelf(player, new SyncShamePayload(player.getId(), data));
    }

    public static void syncShameToViewer(ServerPlayer target, ServerPlayer viewer) {
        ShameData data = target.getData(ModAttachments.SHAME_DATA);
        ModNetwork.sendToPlayer(viewer, new SyncShamePayload(target.getId(), data));
    }

    public static void syncPoseToViewer(Entity tracked, ServerPlayer viewer) {
        if (tracked instanceof ServerPlayer sp) {
            DuelSession session = PLAYER_SESSIONS.get(sp.getUUID());
            if (session != null && !session.finished) {
                LivingEntity opp = session.getOpponentOf(sp);
                ModNetwork.sendToPlayer(viewer, new SyncDuelPosePayload(
                        sp.getId(), true, opp != null ? opp.getId() : -1, 0, 0, false, false));
            }
        } else if (tracked instanceof Cat cat) {
            DuelSession session = CAT_SESSIONS.get(cat.getUUID());
            if (session != null && !session.finished) {
                ModNetwork.sendToPlayer(viewer, new SyncDuelPosePayload(
                        cat.getId(), true, session.playerA.getId(), 0, 0, false, session.isKingCat));
            }
        }
    }

    // ==================== Utility Helpers ====================

    private static void registerSession(DuelSession session) {
        ACTIVE_SESSIONS.add(session);
        PLAYER_SESSIONS.put(session.playerA.getUUID(), session);
        if (session.playerB != null) {
            PLAYER_SESSIONS.put(session.playerB.getUUID(), session);
        }
        if (session.cat != null) {
            CAT_SESSIONS.put(session.cat.getUUID(), session);
        }
    }

    private static void unregisterSession(DuelSession session) {
        ACTIVE_SESSIONS.remove(session);
        PLAYER_SESSIONS.remove(session.playerA.getUUID());
        if (session.playerB != null) {
            PLAYER_SESSIONS.remove(session.playerB.getUUID());
        }
        if (session.cat != null) {
            CAT_SESSIONS.remove(session.cat.getUUID());
        }
    }

    private static boolean canPlayerEnterDuel(ServerPlayer player) {
        return player.isAlive()
                && !player.isSpectator()
                && !player.isPassenger()
                && !player.isSleeping()
                && !player.isInWater()
                && !player.isFallFlying()
                && !player.getAbilities().flying
                && !isPlayerInDuel(player.getUUID());
    }

    private static void ensureCatDuelGoal(Cat cat) {
        boolean exists = cat.goalSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal() instanceof CatDuelGoal);
        if (!exists) {
            cat.goalSelector.addGoal(-1, new CatDuelGoal(cat));
        }
    }

    private static Vec3 computeNiceAnchor(ServerLevel level, Vec3 targetPos, Vec3 currentPos, double desiredDist) {
        Vec3 diff = currentPos.subtract(targetPos);
        Vec3 horiz = new Vec3(diff.x, 0.0, diff.z);
        double len = horiz.length();
        if (len < 0.001) {
            return currentPos;
        }
        Vec3 candidate = targetPos.add(horiz.scale(desiredDist / len));
        candidate = new Vec3(candidate.x, currentPos.y, candidate.z);
        BlockPos bp = BlockPos.containing(candidate);
        if (level.getBlockState(bp).getCollisionShape(level, bp).isEmpty()
                && !level.getBlockState(bp.below()).getCollisionShape(level, bp.below()).isEmpty()) {
            return candidate;
        }
        return currentPos;
    }

    private static void teleportAndFace(ServerPlayer player, Vec3 pos, Vec3 lookAt) {
        Vec3 delta = lookAt.subtract(pos);
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        player.teleportTo(player.serverLevel(), pos.x, pos.y, pos.z, yaw, 0.0F);
        player.setYHeadRot(yaw);
        player.setYBodyRot(yaw);
    }

    private static void faceTarget(Entity entity, Vec3 lookAt) {
        Vec3 delta = lookAt.subtract(entity.position());
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        entity.setYRot(yaw);
        entity.setYHeadRot(yaw);
        if (entity instanceof LivingEntity living) {
            living.setYBodyRot(yaw);
        }
    }

    private static void holdProneStance(ServerPlayer player, Vec3 anchor, Vec3 lookAt) {
        player.setForcedPose(Pose.SWIMMING);
        if (!player.hasPose(Pose.SWIMMING)) {
            player.setPose(Pose.SWIMMING);
        }
        Vec3 cur = player.position();
        double dx = anchor.x - cur.x;
        double dz = anchor.z - cur.z;
        if (dx * dx + dz * dz > 0.08) {
            Vec3 delta = lookAt.subtract(anchor);
            float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            player.connection.teleport(anchor.x, cur.y, anchor.z, yaw, 0.0F);
        }
        Vec3 vel = player.getDeltaMovement();
        if (vel.x != 0.0 || vel.z != 0.0 || vel.y > 0.0) {
            player.setDeltaMovement(0.0, Math.min(vel.y, 0.0), 0.0);
            player.hurtMarked = true;
        }
    }

    private static void applySlamKnockback(ServerPlayer victim, Vec3 sourcePos) {
        Vec3 away = victim.position().subtract(sourcePos);
        Vec3 horiz = new Vec3(away.x, 0.0, away.z);
        if (horiz.lengthSqr() < 0.001) {
            horiz = new Vec3(1.0, 0.0, 0.0);
        }
        Vec3 knock = horiz.normalize().scale(1.15).add(0.0, 0.45, 0.0);
        victim.setDeltaMovement(knock);
        victim.hurtMarked = true;
    }

    private static void pacifyMobsNear(ServerLevel level, ServerPlayer player) {
        AABB box = player.getBoundingBox().inflate(16.0);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, box, m -> m.getTarget() == player)) {
            mob.setTarget(null);
        }
    }

    private static void syncState(DuelSession session, int feedback) {
        ModNetwork.sendToPlayer(session.playerA, new DuelSyncPayload(
                session.getMomentumFor(session.playerA),
                session.remainingTicks,
                session.getComboFor(session.playerA),
                feedback
        ));
        if (session.isPvp && session.playerB != null) {
            ModNetwork.sendToPlayer(session.playerB, new DuelSyncPayload(
                    session.getMomentumFor(session.playerB),
                    session.remainingTicks,
                    session.getComboFor(session.playerB),
                    feedback
            ));
        }
    }

    private static void broadcastPose(Entity entity, boolean dueling, int targetId, int tiltDir, int tiltTicks, boolean slamming, boolean isKingCat) {
        ModNetwork.sendToTrackingAndSelf(entity, new SyncDuelPosePayload(
                entity.getId(), dueling, targetId, tiltDir, tiltTicks, slamming, isKingCat
        ));
    }
}
