package com.cursedtech.audio;

import java.util.Locale;

/** Stable profile/phase vocabulary shared by the wire codec, registry and client mixer. */
public record AudioCue(Profile profile, Phase phase) {
    public enum Profile {
        BLUE, RED, PURPLE, FUGA, WCS, BLACK_FLASH, RIKA, SHIKIGAMI, DOMAIN, CLASH, FIST,
        // Append only: the codec writes enum ordinals.
        INFINITY, DISMANTLE, CLEAVE, JOGO, JOGO_RUMBLE, TEN_SHADOWS, VOID_FAST;

        public static Profile forTechnique(String id) {
            return switch (id) {
                case "blue" -> BLUE;
                case "red" -> RED;
                case "purple" -> PURPLE;
                case "fuga" -> FUGA;
                case "world_slash" -> WCS;
                case "black_flash" -> BLACK_FLASH;
                case "rika_beam", "rika_summon" -> RIKA;
                case "divine_dogs", "nue" -> SHIKIGAMI;
                case "domain" -> DOMAIN; // Only the confirmed opening, not every cast request.
                case "clash" -> CLASH;
                case "divergent_fist" -> FIST;
                case "infinity" -> INFINITY;
                case "dismantle" -> DISMANTLE;
                case "cleave" -> CLEAVE;
                case "jogo" -> JOGO;
                case "jogo_rumble" -> JOGO_RUMBLE;
                case "ten_shadows", "toad", "rabbit_escape", "max_elephant", "great_serpent", "round_deer", "piercing_ox",
                    "mahoraga" -> TEN_SHADOWS;
                case "void_fast" -> VOID_FAST;
                default -> null;
            };
        }

        public boolean supports(Phase phase) {
            if (this == TEN_SHADOWS || this == VOID_FAST) {
                return phase == Phase.WINDUP || phase == Phase.RELEASE || phase == Phase.CANCEL ||
                    this == TEN_SHADOWS && phase == Phase.IMPACT;
            }
            if (this == DISMANTLE) return phase == Phase.RELEASE || phase == Phase.IMPACT;
            if (this == DOMAIN || this == CLASH || this == INFINITY || this == CLEAVE
                    || this == JOGO || this == JOGO_RUMBLE) return phase == Phase.IMPACT;
            return switch (phase) {
                case TRAVEL -> this == RED || this == PURPLE || this == FUGA;
                case WINDUP, CHARGE, CANCEL -> this != BLACK_FLASH;
                case IMPACT -> this != SHIKIGAMI;
                case RELEASE, RECOVERY -> true;
            };
        }
    }

    /** Priorities prevent a swarm of loops or recovery tails from stealing a decisive hit. */
    public enum Phase {
        WINDUP(3, .50f), CHARGE(2, .28f), RELEASE(4, .72f), TRAVEL(2, .38f),
        IMPACT(5, .82f), CANCEL(3, .43f), RECOVERY(1, .30f);

        public final int priority;
        public final float volume;

        Phase(int priority, float volume) {
            this.priority = priority;
            this.volume = volume;
        }

        public boolean loop() { return this == CHARGE || this == TRAVEL; }
        public boolean fromServer() { return this == WINDUP || this == RELEASE || this == CANCEL || this == IMPACT; }
    }

    /** Optional accents are negotiated separately; never send unknown ordinals on audio_v1. */
    public boolean extended() {
        return switch (profile) {
            case INFINITY, DISMANTLE, CLEAVE, JOGO, JOGO_RUMBLE, TEN_SHADOWS, VOID_FAST -> true;
            case FIST -> phase == Phase.IMPACT;
            default -> false;
        };
    }

    /** Gains leave room for details: deflection and warning are not the loudest hits. */
    public float playbackGain() {
        float trim = switch (profile) {
            case INFINITY -> .56f;
            case JOGO_RUMBLE -> .60f;
            case FUGA, PURPLE -> phase == Phase.IMPACT ? .85f : 1f;
            case TEN_SHADOWS -> .80f;
            case VOID_FAST -> .75f;
            default -> 1f;
        };
        return phase.volume * trim;
    }

    boolean burstTransient() {
        return profile != Profile.JOGO_RUMBLE && (phase == Phase.RELEASE || phase == Phase.IMPACT);
    }

    public String key() {
        return ("cue_" + profile + "_" + phase).toLowerCase(Locale.ROOT);
    }
}
