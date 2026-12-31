package com.wuyiba.client;

import com.wuyiba.WuYiBaMod;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@Mod(value = WuYiBaMod.MOD_ID, dist = Dist.CLIENT)
public class WuYiBaClient {
    public WuYiBaClient(IEventBus modEventBus) {
        modEventBus.addListener(this::onRegisterGuiLayers);

        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onClientTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onClientTickPost);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onClientPlayerTickPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onClientPlayerTickPost);
        NeoForge.EVENT_BUS.addListener(this::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(DuelInputHandler::onMovementInput);
        NeoForge.EVENT_BUS.addListener(DuelInputHandler::onInteractionTriggered);
        NeoForge.EVENT_BUS.addListener(DuelInputHandler::onKeyInput);
        NeoForge.EVENT_BUS.addListener(DuelInputHandler::onMouseButton);
        NeoForge.EVENT_BUS.addListener(DuelCameraController::onComputeCameraAngles);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, DuelPoseRenderer::onRenderPlayerGuard);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, DuelPoseRenderer::onRenderPlayerPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, DuelPoseRenderer::onRenderPlayerPost);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, DuelPoseRenderer::onRenderLivingPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, DuelPoseRenderer::onRenderLivingPost);
    }

    private void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, "duel_hud"),
                DuelHudOverlay::render
        );
    }

    private void onClientTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        ClientDuelState.tickClient();
        DuelPoseRenderer.tick(mc);
        DoubleTapShiftHandler.tick(mc);
        DuelCameraController.tick(mc);
    }

    private void onClientTickPost(ClientTickEvent.Post event) {
        DuelPoseRenderer.tickPost(Minecraft.getInstance());
    }

    private void onClientPlayerTickPre(PlayerTickEvent.Pre event) {
        if (event.getEntity().level().isClientSide) {
            DuelPoseRenderer.onClientPlayerTick(event.getEntity());
        }
    }

    private void onClientPlayerTickPost(PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide) {
            DuelPoseRenderer.onClientPlayerTick(event.getEntity());
        }
    }

    private void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        DuelPoseRenderer.reset(Minecraft.getInstance());
        ClientDuelState.resetAll();
        DoubleTapShiftHandler.reset();
        DuelCameraController.reset();
    }
}
