package com.fl1s.rewritten.timetravel.util;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.TimeTravelConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

public final class TTSounds {
    private TTSounds() {
    }

    public static final SoundEvent TRAVEL_FORWARD = create("travel_forward_default");
    public static final SoundEvent TRAVEL_BACKWARD = create("travel_backward_default");
    public static final SoundEvent ASPECT_TRAVEL_FORWARD = create("travel_forward_aspect");
    public static final SoundEvent ASPECT_TRAVEL_BACKWARD = create("travel_backward_aspect");
    public static final SoundEvent FLOWER_TRAVEL_FORWARD = create("travel_forward_flower");
    public static final SoundEvent FLOWER_TRAVEL_BACKWARD = create("travel_backward_flower");

    public static SoundEvent travel(boolean forward) {
        if (TimeTravelConfig.CLIENT.specialMode.get() == TimeTravelConfig.TimeTravelMode.KNIGHT_OF_TIME) {
            return forward ? ASPECT_TRAVEL_FORWARD : ASPECT_TRAVEL_BACKWARD;
        } else if (TimeTravelConfig.CLIENT.specialMode.get() == TimeTravelConfig.TimeTravelMode.FLOWER_MAN) {
            return forward ? FLOWER_TRAVEL_FORWARD : FLOWER_TRAVEL_BACKWARD;
        }
        return forward ? TRAVEL_FORWARD : TRAVEL_BACKWARD;
    }

    private static SoundEvent create(String name) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(TimeTravel.MOD_ID, name));
    }
}