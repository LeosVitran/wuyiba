package com.wuyiba.client;

import com.wuyiba.duel.QteType;
import com.wuyiba.network.DuelSurrenderPayload;
import com.wuyiba.network.ModNetwork;
import com.wuyiba.network.QteInputPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import org.lwjgl.glfw.GLFW;

public final class DuelInputHandler {
    private DuelInputHandler() {}

    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!ClientDuelState.isInDuel()) {
            return;
        }
        event.getInput().forwardImpulse = 0.0F;
        event.getInput().leftImpulse = 0.0F;
        event.getInput().up = false;
        event.getInput().down = false;
        event.getInput().left = false;
        event.getInput().right = false;
        event.getInput().jumping = false;
        event.getInput().shiftKeyDown = false;
    }

    public static void onInteractionTriggered(InputEvent.InteractionKeyMappingTriggered event) {
        if (ClientDuelState.isInDuel()) {
            // Prevent accidentally punching the cat or placing blocks during QTE
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    public static void onKeyInput(InputEvent.Key event) {
        if (!ClientDuelState.isInDuel()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            return;
        }

        int key = event.getKey();
        int action = event.getAction();

        if (key == GLFW.GLFW_KEY_ESCAPE && action == GLFW.GLFW_PRESS) {
            ModNetwork.sendToServer(DuelSurrenderPayload.INSTANCE);
            return;
        }

        QteType qte = ClientDuelState.activeQte;
        if (qte == null || ClientDuelState.promptSubmitted || ClientDuelState.introTicksLeft > 0) {
            return;
        }

        if (qte == QteType.TILT_LEFT && action == GLFW.GLFW_PRESS) {
            if (key == GLFW.GLFW_KEY_A) {
                submit(QteInputPayload.RESULT_OK);
            } else if (key == GLFW.GLFW_KEY_D) {
                submit(QteInputPayload.RESULT_FAIL);
            }
        } else if (qte == QteType.TILT_RIGHT && action == GLFW.GLFW_PRESS) {
            if (key == GLFW.GLFW_KEY_D) {
                submit(QteInputPayload.RESULT_OK);
            } else if (key == GLFW.GLFW_KEY_A) {
                submit(QteInputPayload.RESULT_FAIL);
            }
        } else if (qte == QteType.HOLD_LAOWU && key == GLFW.GLFW_KEY_SPACE) {
            if (action == GLFW.GLFW_PRESS && !ClientDuelState.holdingSpace) {
                ClientDuelState.holdingSpace = true;
                ClientDuelState.holdChargeProgress = 0.0f;
            } else if (action == GLFW.GLFW_RELEASE && ClientDuelState.holdingSpace) {
                ClientDuelState.holdingSpace = false;
                float p = ClientDuelState.holdChargeProgress;
                int result;
                if (p >= ClientDuelState.holdZoneStart && p <= ClientDuelState.holdZoneEnd) {
                    result = QteInputPayload.RESULT_PERFECT;
                } else if (p >= ClientDuelState.holdZoneStart - 0.12f && p <= ClientDuelState.holdZoneEnd + 0.12f) {
                    result = QteInputPayload.RESULT_OK;
                } else {
                    result = QteInputPayload.RESULT_FAIL;
                }
                submit(result);
            }
        }
    }

    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (!ClientDuelState.isInDuel()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            return;
        }
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT && event.getAction() == GLFW.GLFW_PRESS) {
            if (ClientDuelState.activeQte == QteType.PARRY_SLAM
                    && !ClientDuelState.promptSubmitted
                    && ClientDuelState.introTicksLeft <= 0) {
                submit(QteInputPayload.RESULT_PERFECT);
                event.setCanceled(true);
            }
        }
    }

    private static void submit(int resultCode) {
        ClientDuelState.promptSubmitted = true;
        ClientDuelState.holdingSpace = false;
        ModNetwork.sendToServer(new QteInputPayload(ClientDuelState.promptId, resultCode));
    }
}
