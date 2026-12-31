package com.wuyiba.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

public final class WuYiBaConfig {
    public static final Client CLIENT;
    public static final ModConfigSpec CLIENT_SPEC;
    public static final Server SERVER;
    public static final ModConfigSpec SERVER_SPEC;

    static {
        Pair<Client, ModConfigSpec> clientPair = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT = clientPair.getLeft();
        CLIENT_SPEC = clientPair.getRight();

        Pair<Server, ModConfigSpec> serverPair = new ModConfigSpec.Builder().configure(Server::new);
        SERVER = serverPair.getLeft();
        SERVER_SPEC = serverPair.getRight();
    }

    private WuYiBaConfig() {}

    public static final class Client {
        public final ModConfigSpec.IntValue doubleTapWindowMs;
        public final ModConfigSpec.IntValue firstPressMaxMs;
        public final ModConfigSpec.BooleanValue enableCinemaCamera;

        Client(ModConfigSpec.Builder builder) {
            builder.push("controls");
            doubleTapWindowMs = builder
                    .comment("Time window (ms) for double-tapping Shift while aiming at a wild cat.")
                    .defineInRange("doubleTapWindowMs", 600, 300, 1200);
            firstPressMaxMs = builder
                    .comment("Maximum duration (ms) of the first Shift press to count as a tap instead of holding sneak.")
                    .defineInRange("firstPressMaxMs", 400, 150, 800);
            builder.pop();

            builder.push("camera");
            enableCinemaCamera = builder
                    .comment("Enable side-angle cinematic camera and letterbox bars during Laowu duels.")
                    .define("enableCinemaCamera", true);
            builder.pop();
        }
    }

    public static final class Server {
        public final ModConfigSpec.BooleanValue duelSafeMode;
        public final ModConfigSpec.IntValue catCooldownSeconds;
        public final ModConfigSpec.DoubleValue kingCatChance;
        public final ModConfigSpec.DoubleValue pvpInviteRange;
        public final ModConfigSpec.DoubleValue pvpAcceptMaxDistance;

        Server(ModConfigSpec.Builder builder) {
            builder.push("duel");
            duelSafeMode = builder
                    .comment("If true, nearby hostile mobs stop targeting players while they are in a Laowu duel.")
                    .define("duelSafeMode", false);
            catCooldownSeconds = builder
                    .comment("Cooldown in seconds before a cat that defeated a player can be challenged again.")
                    .defineInRange("catCooldownSeconds", 30, 5, 300);
            kingCatChance = builder
                    .comment("Probability (0.0 to 1.0) that a wild cat turns out to be the legendary Laowu Cat King.")
                    .defineInRange("kingCatChance", 0.03, 0.0, 1.0);
            builder.pop();

            builder.push("pvp");
            pvpInviteRange = builder
                    .comment("Radius in blocks for broadcasting a chat '吴一把' PvP invitation.")
                    .defineInRange("pvpInviteRange", 16.0, 4.0, 64.0);
            pvpAcceptMaxDistance = builder
                    .comment("Maximum distance in blocks allowed when accepting a player's '吴一把' challenge.")
                    .defineInRange("pvpAcceptMaxDistance", 8.0, 3.0, 24.0);
            builder.pop();
        }
    }
}
