package com.fl1s.rewritten.timetravel.client.util;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = TimeTravel.MOD_ID, value = Dist.CLIENT)
public class TTKeyHandler {
    private static final String CATEGORY = "key.categories.timetravel_rewritten";

    public static final String JUMP_BACK = "key.timetravel_rewritten.back";
    public static final String JUMP_FORWARD = "key.timetravel_rewritten.forward";
    public static final String CANCEL = "key.timetravel_rewritten.cancel";
    public static final String CONFIRM = "key.timetravel_rewritten.confirm";
    public static final String PREVIOUS_JUMP = "key.timetravel_rewritten.previous";
    public static final String TOGGLE = "key.timetravel_rewritten.toggle";

    public static KeyMapping keyBack;
    public static KeyMapping keyForward;
    public static KeyMapping keyConfirm;
    public static KeyMapping keyCancel;
    public static KeyMapping keyReturn;
    public static KeyMapping keyToggle;

    public static void registerKeys(RegisterKeyMappingsEvent event) {
        keyBack = new KeyMapping(JUMP_BACK, GLFW.GLFW_KEY_LEFT_BRACKET, CATEGORY);
        event.register(keyBack);
        keyForward = new KeyMapping(JUMP_FORWARD, GLFW.GLFW_KEY_RIGHT_BRACKET, CATEGORY);
        event.register(keyForward);
        keyCancel = new KeyMapping(CANCEL, GLFW.GLFW_KEY_BACKSPACE, CATEGORY);
        event.register(keyCancel);
        keyConfirm = new KeyMapping(CONFIRM, GLFW.GLFW_KEY_ENTER, CATEGORY);
        event.register(keyConfirm);
        keyReturn = new KeyMapping(PREVIOUS_JUMP, GLFW.GLFW_KEY_APOSTROPHE, CATEGORY);
        event.register(keyReturn);
        keyToggle = new KeyMapping(TOGGLE, GLFW.GLFW_KEY_BACKSLASH, CATEGORY);
        event.register(keyToggle);
    }

    private static boolean isNotReleased(InputEvent.Key event) {
        return event.getAction() != 0;
    }

    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        InputConstants.Key input = InputConstants.getKey(event.getKey(), event.getScanCode());


    }

}
