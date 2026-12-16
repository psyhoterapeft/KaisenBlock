package com.cursedtech.net;

import java.util.Map;

/** Pure animation policy. It never schedules a hit, applies damage, or accepts a client cast. */
public final class AnimationRules {
    public static final int MAX_TICKS = 200;
    public static final String STOP = "stop_technique";
    public static final int TRACKING_GRACE = 6;
    public static final int CANCEL_FADE = 3;

    public enum Phase {
        PLAY, WINDUP, RELEASE, STOP;

        public static Phase decode(int value) {
            return switch (value) {
                case 0 -> PLAY;
                case 1 -> WINDUP;
                case 2 -> RELEASE;
                case 3 -> STOP;
                default -> null;
            };
        }
    }

    private static final Map<String, Integer> LENGTHS = Map.ofEntries(
        Map.entry("black_flash", 24), Map.entry("blink", 12), Map.entry("blue", 28),
        Map.entry("cleave", 22), Map.entry("combat_dodge", 14), Map.entry("combat_parry", 14),
        Map.entry("combo", 32), Map.entry("dash", 16), Map.entry("dismantle", 20),
        Map.entry("divergent_fist", 24), Map.entry("divine_dogs", 28), Map.entry("fuga", 34),
        Map.entry("garden", 44), Map.entry("katana_slash", 17), Map.entry("melee_1", 12),
        Map.entry("melee_2", 12), Map.entry("melee_3", 12), Map.entry("melee_launch", 12),
        Map.entry("melee_air", 12), Map.entry("melee_slam", 12), Map.entry("melee_counter", 12),
        Map.entry("melee_gojo_finish", 12), Map.entry("melee_sukuna_finish", 12),
        Map.entry("melee_megumi_finish", 12), Map.entry("melee_yuji_finish", 12),
        Map.entry("melee_yuta_finish", 12), Map.entry("melee_guard", 12), Map.entry("melee_recoil", 12),
        Map.entry("melee_recoil_heavy", 12), Map.entry("nue", 26), Map.entry("purple", 48),
        Map.entry("red", 28), Map.entry("reverse_heal", 29), Map.entry("rika_beam", 33),
        Map.entry("rika_summon", 28), Map.entry("shadow_dive", 20), Map.entry("shrine", 44),
        Map.entry("simple_domain", 14), Map.entry("sword_domain", 38), Map.entry("void_domain", 46),
        Map.entry("world_slash", 30), Map.entry("yuta_charged", 25), Map.entry("yuta_slash", 20),
        Map.entry("void_fast", 17), Map.entry("ten_shadows", 18), Map.entry("divergent_fist_max", 24)
    );
    // Authored contact frames, NOT the gameplay charge length of a selected profile.
    private static final Map<String, Integer> RELEASE = Map.ofEntries(
        Map.entry("blue", 4), Map.entry("red", 11), Map.entry("purple", 31), Map.entry("fuga", 21),
        Map.entry("rika_beam", 13), Map.entry("divine_dogs", 5), Map.entry("divergent_fist", 1),
        Map.entry("dismantle", 3), Map.entry("cleave", 1), Map.entry("world_slash", 7),
        Map.entry("yuta_slash", 5), Map.entry("reverse_heal", 10), Map.entry("combo", 1),
        Map.entry("void_fast", 6), Map.entry("ten_shadows", 8), Map.entry("divergent_fist_max", 1)
    );

    private AnimationRules() {}

    /** Seven forms use one authored sign; the cue keeps its real technique ID for cancellation. */
    public static String renderClip(String name) {
        return switch (name) {
            case "toad", "rabbit_escape", "max_elephant", "great_serpent", "round_deer", "piercing_ox",
                "mahoraga" -> "ten_shadows";
            default -> name;
        };
    }

    public static String legacyClip(String name) {
        return switch (renderClip(name)) {
            case "ten_shadows" -> "divine_dogs";
            case "void_fast" -> "void_domain";
            case "divergent_fist_max" -> "divergent_fist";
            default -> name;
        };
    }

    public static boolean usesChoreography(String name, Phase phase) {
        if (!legacyClip(name).equals(name)) return true;
        if (phase != Phase.WINDUP && phase != Phase.RELEASE) return false;
        return switch (name) {
            case "dismantle", "cleave", "world_slash", "yuta_slash", "reverse_heal", "combo", "rika_beam" -> true;
            default -> false;
        };
    }

    public static String chargedReleaseClip(String id, boolean maximum) {
        return maximum && id.equals("divergent_fist") ? "divergent_fist_max" : id;
    }

    public static int length(String name) { return LENGTHS.getOrDefault(renderClip(name), 0); }
    public static int releaseFrame(String name) { return RELEASE.getOrDefault(renderClip(name), 0); }
    public static int fixedRamp(int releaseTick) { return Math.max(1, releaseTick - 1); }
    public static float partialTick(float value) {
        return Float.isFinite(value) ? Math.clamp(value, 0f, 1f) : 0f;
    }
    public static int limit(int ticks) { return Math.max(1, Math.min(MAX_TICKS, ticks)); }

    /** These three use a shared clip with their charged variant, but release immediately in normal play. */
    public static boolean opensOnReleaseKeyframe(String name) {
        return name.equals("blue") || name.equals("divine_dogs") || name.equals("divergent_fist") || name.equals("divergent_fist_max");
    }

    /** The lock is separate from picture lifetime, so a fading tail never hides a new accepted cast. */
    public static int priority(String name, boolean technique) {
        if (technique) return 5;
        return switch (name) {
            case "melee_recoil_heavy" -> 4;
            case "melee_recoil" -> 3;
            case "melee_guard" -> 1;
            default -> 2;
        };
    }

    public static boolean canPreempt(int currentPriority, int lockedTicks, int age, int incoming) {
        return incoming >= currentPriority || age >= lockedTicks;
    }

    /** Sequence zero denotes either unchanged legacy payload and is valid only before a v2 cue. */
    public static boolean acceptSequence(long previous, long incoming) {
        return incoming >= 0 && (previous == 0 || incoming > previous);
    }

    public static boolean validCue(String name, Phase phase, int age, int duration, int ramp) {
        if (phase == null || age < 0 || age > MAX_TICKS || duration < 1 || duration > MAX_TICKS) return false;
        if (phase == Phase.STOP) return STOP.equals(name) && ramp == 0;
        int length = length(name);
        if (length <= 0) return false;
        return switch (phase) {
            case PLAY -> duration == length && ramp == 0;
            case WINDUP -> releaseFrame(name) > 0 && ramp > 0 && ramp < duration;
            case RELEASE -> releaseFrame(name) > 0 && duration == length - releaseFrame(name) && ramp == 0;
            case STOP -> false;
        };
    }

    public static float clipFrame(String name, Phase phase, int ramp, float age) {
        if (phase == Phase.STOP) return 0;
        float elapsed = Float.isFinite(age) ? Math.max(0, age) : 0;
        int release = releaseFrame(name);
        if (phase == Phase.WINDUP)
            return Math.max(0, release - 1) * Math.min(1, elapsed / Math.max(1, ramp));
        return Math.min(Math.max(0, length(name) - 1), elapsed + (phase == Phase.RELEASE ? release : 0));
    }

    public static int fadeTicks(String name, Phase phase, int elapsed, boolean sameWindup) {
        if (phase == Phase.STOP) return CANCEL_FADE;
        if (phase == Phase.RELEASE && elapsed == 0 && (sameWindup || opensOnReleaseKeyframe(name)))
            return 0; // the authoritative contact already happened
        if (phase == Phase.PLAY && elapsed == 0 && opensOnContact(name)) return 0;
        return elapsed > 2 || phase == Phase.RELEASE ||
            (phase == Phase.WINDUP && releaseFrame(name) <= 3) || name.startsWith("melee_") ||
            name.equals("cleave") || name.equals("combo") ? 1 : 3;
    }

    /** Already-confirmed impacts should not appear to wind up after damage has landed. */
    private static boolean opensOnContact(String name) {
        if (name.startsWith("melee_")) return !name.equals("melee_guard");
        return switch (name) {
            case "black_flash", "blink", "dash", "nue", "shadow_dive", "rika_summon" -> true;
            default -> false;
        };
    }

    public enum View { VANILLA, MAIN_HAND, BOTH_HANDS }

    /** In authored coordinates. PlayerAnimator's outer mirror maps this to the actual main arm. */
    public static boolean firstPersonBone(View view, String bone) {
        if (view == View.VANILLA) return false;
        if (bone.equals("rightArm") || bone.equals("rightItem")) return true;
        return view == View.BOTH_HANDS && (bone.equals("leftArm") || bone.equals("leftItem"));
    }

    /** Null denotes an absent clip. Keep fading fingers visible until the outgoing sign is gone. */
    public static View blendedView(View current, View outgoing, boolean vanillaBusy) {
        if (vanillaBusy || current == View.VANILLA) return View.VANILLA;
        if (current == null) return outgoing == null ? View.VANILLA : outgoing;
        return outgoing == View.BOTH_HANDS ? View.BOTH_HANDS : current;
    }

    public static View view(String name) {
        return switch (name) {
            case "blink", "dash", "shadow_dive", "combat_dodge", "melee_recoil", "melee_recoil_heavy" -> View.VANILLA;
            case "black_flash", "blue", "cleave", "dismantle", "divergent_fist", "divergent_fist_max", "katana_slash", "void_fast",
                "melee_1", "melee_2", "melee_3", "melee_counter", "melee_launch",
                "melee_air", "melee_slam" -> View.MAIN_HAND;
            default -> View.BOTH_HANDS;
        };
    }

    public static float blendWeight(float progress) {
        float t = Math.max(0, Math.min(1, progress));
        return t * t * (3 - 2 * t);
    }
}
