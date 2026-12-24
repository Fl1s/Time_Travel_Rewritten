package com.fl1s.rewritten.timetravel;

import com.fl1s.rewritten.timetravel.mocap.MocapAdapter;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import static net.neoforged.neoforge.common.ModConfigSpec.*;

@EventBusSubscriber(modid = TimeTravel.MOD_ID)
public class TimeTravelConfig {

    public static class Client {
        public final BooleanValue showTimelineInfo;
        public final BooleanValue displayTimeInTicks;
        public final DoubleValue hudScale;
        public final EnumValue<HudAnchor> hudAnchor;
        public final IntValue hudOffsetX;
        public final IntValue hudOffsetY;
        public final BooleanValue compactHud;
        public final BooleanValue isDarkHud;
        public final BooleanValue oldSfx;
        public final EnumValue<TimeTravelMode> specialMode;
        public final BooleanValue showTimelineMessages;

        private Client(Builder builder) {
            builder.push("display");
            showTimelineInfo = builder.comment("Show the timeline info overlay.")
                    .define("showTimelineInfo", true);
            displayTimeInTicks = builder.comment("Show time in ticks instead of minutes and seconds.")
                    .define("displayTimeInTicks", false);
            hudScale = builder.comment("Scale of the timeline hud overlay.")
                    .defineInRange("hudScale", 1.0D, 0.5D, 2.0D);
            hudAnchor = builder.comment("Base screen anchor for the timeline HUD.")
                    .defineEnum("hudAnchor", HudAnchor.TOP_RIGHT);
            hudOffsetX = builder.comment("Horizontal offset.")
                    .defineInRange("hudOffsetX", 0, -2000, 2000);
            hudOffsetY = builder.comment("Vertical offset.")
                    .defineInRange("hudOffsetY", 0, -2000, 2000);
            compactHud = builder.comment("Shows the current time only.")
                    .define("compactHud", false);
            isDarkHud = builder.comment("Uses dark theme for the timeline overlay.")
                    .define("isDarkHud", false);
            builder.pop();

            builder.push("sounds");
            oldSfx = builder.comment("Use the original vanilla-based time travel sounds (v0.8.9 - v0.11.0).")
                    .define("oldSfx", false);
            builder.pop();

            builder.push("pastSelf");
            specialMode = builder.comment("Special visual mode.")
                    .defineEnum("specialMode", TimeTravelMode.NOTHING);
            builder.pop();

            builder.push("chat");
            showTimelineMessages = builder.comment("Outputs logs of time travel stuff to the chat.")
                    .define("showTimelineMessages", false);
            builder.pop();
        }
    }

    public static class Server {
        // timeline
        public final BooleanValue syncDayTime;
        public final BooleanValue jumpRequiresOp;
        public final IntValue maxJumpTicks;
        public final IntValue jumpCooldownTicks;
        public final BooleanValue chainDeath;
        public final IntValue maxHistorySize;

        // tracking
        public final BooleanValue trackItems;
        public final IntValue entityTrackingDistance;
        public final BooleanValue trackChat;
        public final BooleanValue hurtPastSelves;
        public final IntValue pastSelfLookaheadTicks;
        public final BooleanValue pastSelfAttacks;

        // voice
        public final BooleanValue trackVoice;
        public final BooleanValue voiceInteractionEnabled;
        public final IntValue voiceInteractionThresholdDb;
        public final IntValue voiceInteractionCooldownTicks;
        public final DoubleValue voiceAudioDistance;

        private Server(Builder builder) {
            builder.push("timeline");
            syncDayTime = builder.comment("Synchronize the world day time with the timeline.")
                    .define("syncDayTime", true);
            jumpRequiresOp = builder.comment("Only operators may jump in time.")
                    .define("jumpRequiresOp", true);
            maxJumpTicks = builder.comment("Maximum length of a single time jump, in ticks.")
                    .defineInRange("maxJumpTicks", Integer.MAX_VALUE, 1, Integer.MAX_VALUE);
            jumpCooldownTicks = builder.comment("Cooldown between two time jumps, in ticks.")
                    .defineInRange("jumpCooldownTicks", 20, 0, 1_000_000);
            chainDeath = builder.comment("If a past self dies outside of its recorded death, the timeline collapses from that visit.")
                    .define("chainDeath", true);
            maxHistorySize = builder.comment("Maximum number of time jumps remembered.")
                    .defineInRange("maxHistorySize", 50, 1, Integer.MAX_VALUE);
            builder.pop();

            builder.push("tracking");
            trackItems = builder.comment("Record item entities in addition to vehicles.")
                    .define("trackItems", true);
            entityTrackingDistance = builder.comment("Range in blocks around the player in which entities are tracked (used when trackItems is on).")
                    .defineInRange("entityTrackingDistance", 32, 1, 256);
            trackChat = builder.comment("Record chat messages on the timeline.")
                    .define("trackChat", true);
            hurtPastSelves = builder.comment("If true, past selves take damage. Otherwise they are invulnerable and in creative mode during playback.")
                    .define("hurtPastSelves", true);
            pastSelfAttacks = builder.comment("Allow past selves to hit players and other selves.")
                    .define("pastSelfAttacks", true);
            builder.pop();

            builder.push("pastSelf");
            pastSelfLookaheadTicks = builder.comment("How many ticks ahead of time the playback of a past self is started.")
                    .defineInRange("pastSelfLookaheadTicks", 0, 0, 200);
            builder.pop();

            builder.push("voice");
            trackVoice = builder.comment("Record voice chat audio on the timeline (requires Simple Voice Chat).")
                    .define("trackVoice", true);
            voiceInteractionEnabled = builder.comment("Let voice trigger vibrations for sculk sensors (requires Voice Chat Interaction).")
                    .define("voiceInteractionEnabled", true);
            voiceInteractionThresholdDb = builder.comment("Voice loudness threshold in dB for voice interaction.")
                    .defineInRange("voiceInteractionThresholdDb", -50, -127, 127);
            voiceInteractionCooldownTicks = builder.comment("Cooldown between voice interaction events, in ticks.")
                    .defineInRange("voiceInteractionCooldownTicks", 20, 0, 1200);
            voiceAudioDistance = builder.comment("Hearing distance of past self's voice, in blocks.")
                    .defineInRange("voiceAudioDistance", 48.0D, 1.0D, 512.0D);
            builder.pop();
        }
    }

    public enum HudAnchor {
        TOP_RIGHT,
        TOP_LEFT,
        BOTTOM_RIGHT,
        BOTTOM_LEFT,
        TOP_CENTER,
        BOTTOM_CENTER
    }

    static final ModConfigSpec clientSpec;
    public static final Client CLIENT;

    static {
        Pair<Client, ModConfigSpec> p = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT = p.getLeft();
        clientSpec = p.getRight();
    }

    static final ModConfigSpec serverSpec;
    public static final Server SERVER;

    static {
        Pair<Server, ModConfigSpec> p = new ModConfigSpec.Builder().configure(Server::new);
        SERVER = p.getLeft();
        serverSpec = p.getRight();
    }

    @SubscribeEvent
    public static void onLoading(ModConfigEvent.Loading e) {
        afterApply();
    }

    @SubscribeEvent
    public static void onReloading(ModConfigEvent.Reloading e) {
        afterApply();
    }

    public static void afterApply() {
        if (!MocapAdapter.isReady()) return;
        MocapAdapter.setInvulnerablePlayback(!SERVER.hurtPastSelves.get(), !SERVER.hurtPastSelves.get());
        TimeTravel.updateEntitiesToTrack();
    }

    public static boolean isKnightOfTime() {
        return CLIENT.specialMode.get() == TimeTravelMode.KNIGHT_OF_TIME;
    }

    public static boolean isFlowerMan() {
        return CLIENT.specialMode.get() == TimeTravelMode.FLOWER_MAN;
    }

    public enum TimeTravelMode {NOTHING, KNIGHT_OF_TIME, FLOWER_MAN}
}
