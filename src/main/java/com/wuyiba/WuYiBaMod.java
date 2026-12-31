package com.wuyiba;

import com.wuyiba.command.LaowuCommand;
import com.wuyiba.config.WuYiBaConfig;
import com.wuyiba.data.ModAttachments;
import com.wuyiba.duel.DuelManager;
import com.wuyiba.network.ModNetwork;
import com.wuyiba.sound.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Cat;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(WuYiBaMod.MOD_ID)
public class WuYiBaMod {
    public static final String MOD_ID = "wuyiba";

    public WuYiBaMod(IEventBus modEventBus, ModContainer modContainer) {
        ModSounds.SOUND_EVENTS.register(modEventBus);
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);

        modEventBus.addListener(ModNetwork::onRegisterPayloads);

        modContainer.registerConfig(ModConfig.Type.CLIENT, WuYiBaConfig.CLIENT_SPEC);
        modContainer.registerConfig(ModConfig.Type.SERVER, WuYiBaConfig.SERVER_SPEC);

        // Register server/gameplay events
        NeoForge.EVENT_BUS.addListener(this::onServerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onServerPlayerTickPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onServerPlayerTickPost);
        NeoForge.EVENT_BUS.addListener(this::onServerStopping);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(this::onServerChat);
        NeoForge.EVENT_BUS.addListener(this::onLivingDamage);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(this::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(this::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(this::onStartTracking);
    }

    private void onServerTick(ServerTickEvent.Post event) {
        DuelManager.tickServer(event.getServer());
    }

    private void onServerPlayerTickPre(PlayerTickEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            DuelManager.enforcePronePose(sp);
        }
    }

    private void onServerPlayerTickPost(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            DuelManager.enforcePronePose(sp);
        }
    }

    private void onServerStopping(ServerStoppingEvent event) {
        DuelManager.clearAll();
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        LaowuCommand.register(event.getDispatcher());
    }

    private void onServerChat(ServerChatEvent event) {
        String raw = event.getRawText().trim();
        if ("吴一把".equals(raw)) {
            DuelManager.createPvpInvite(event.getPlayer());
        }
    }

    private void onLivingDamage(LivingIncomingDamageEvent event) {
        DuelManager.onEntityHurt(event.getEntity());
    }

    private void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            DuelManager.syncShameToTracking(sp);
            for (ServerPlayer other : sp.serverLevel().players()) {
                if (other != sp) {
                    DuelManager.syncShameToViewer(other, sp);
                }
            }
        }
    }

    private void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            DuelManager.onPlayerLogout(sp);
        }
    }

    private void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            DuelManager.syncShameToTracking(sp);
        }
    }

    private void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            DuelManager.syncShameToTracking(sp);
        }
    }

    private void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer tracked && event.getEntity() instanceof ServerPlayer viewer) {
            DuelManager.syncShameToViewer(tracked, viewer);
            DuelManager.syncPoseToViewer(tracked, viewer);
        } else if (event.getTarget() instanceof Cat cat && event.getEntity() instanceof ServerPlayer viewer) {
            DuelManager.syncPoseToViewer(cat, viewer);
        }
    }
}
