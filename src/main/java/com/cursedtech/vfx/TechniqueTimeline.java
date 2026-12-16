package com.cursedtech.vfx;

/** Immutable, packet-sized phase routing for the roster. A native phase is owned by an
 * existing projectile, domain, summon or movement effect, never simulated as a fake projectile. */
public final class TechniqueTimeline {
    private static final int MAGIC = 0x54560000;

    public enum Phase {
        PREPARATION('W'), CHARGE('C'), RELEASE('R'), TRAVEL('T'), CONTACT('I'), DISSIPATION('D'), TRACE('S');
        final char key;
        Phase(char key) { this.key = key; }
    }
    public enum Route { ABSENT, OVERLAY, NATIVE }
    public enum Shape { PULL, PRESSURE, FUSION, STEP, HORIZON, CUT, CLAW, HEAT, RIFT, ASH, SHADOW, WING, INK, CRACK,
        PUNCH, SPRINT, ARCS, BLADE, BOND, LANCE, HEAL, SWORDS }

    // Append only: ordinal is packed into the existing FX color field for this event.
    public enum Plan {
        BLUE("blue", Shape.PULL, 0x54BDFF, 5, "WCRIDS", ""),
        RED("red", Shape.PRESSURE, 0xFF4951, 6, "WCRIDS", "T"),
        PURPLE("purple", Shape.FUSION, 0xB94CFF, 5, "WCRIDS", "T"),
        BLINK("blink", Shape.STEP, 0x92DAFF, 4, "RDS", ""),
        VOID("void_domain", Shape.HORIZON, 0xAB9FFF, 6, "R", "IDS"),
        DISMANTLE("dismantle", Shape.CUT, 0xED6C75, 4, "WRIDS", "T"),
        CLEAVE("cleave", Shape.CLAW, 0xD92358, 6, "WRIDS", ""),
        FUGA("fuga", Shape.HEAT, 0xFF7726, 6, "WCRIDS", "T"),
        WORLD_SLASH("world_slash", Shape.RIFT, 0xFFF0FD, 5, "RIDS", "W"),
        SHRINE("shrine", Shape.ASH, 0xDA3854, 6, "R", "IDS"),
        DOGS("divine_dogs", Shape.SHADOW, 0x6663CA, 5, "WCRDS", "I"),
        NUE("nue", Shape.WING, 0xFFD638, 6, "RDS", "I"),
        SHADOW_DIVE("shadow_dive", Shape.INK, 0x8770E0, 5, "RDS", ""),
        GARDEN("garden", Shape.INK, 0x54339D, 7, "R", "IDS"),
        BLACK_FLASH("black_flash", Shape.CRACK, 0xFF333D, 5, "RIDS", ""),
        DIVERGENT_FIST("divergent_fist", Shape.PUNCH, 0xFF90A5, 4, "WCRIDS", ""),
        DASH("dash", Shape.SPRINT, 0xFF746A, 4, "RDS", "T"),
        COMBO("combo", Shape.ARCS, 0xFF695E, 6, "WRIDS", ""),
        YUTA_SLASH("yuta_slash", Shape.BLADE, 0x82EFDC, 4, "WRIDS", ""),
        RIKA_SUMMON("rika_summon", Shape.BOND, 0xFFCFDD, 5, "RDS", "I"),
        RIKA_BEAM("rika_beam", Shape.LANCE, 0xE2B8FF, 6, "WCRIDS", "T"),
        REVERSE_HEAL("reverse_heal", Shape.HEAL, 0xA9ECCA, 6, "WRDS", "I"),
        SWORD_DOMAIN("sword_domain", Shape.SWORDS, 0xF5CEE8, 7, "R", "IDS"),
        BRIEF_VOID("void_fast", Shape.HORIZON, 0xC8F5FF, 7, "WR", "IDS"),
        TEN_SHADOWS("ten_shadows", Shape.INK, 0x785AC8, 6, "W", "RIDS"),
        TOAD("ten_shadows:toad", Shape.BOND, 0x9CCF6E, 4, "RDS", "I"),
        RABBIT("ten_shadows:rabbit_escape", Shape.SPRINT, 0xE7DFF9, 6, "RDS", "I"),
        ELEPHANT("ten_shadows:max_elephant", Shape.PRESSURE, 0x68BBE9, 7, "RDS", "I"),
        SERPENT("ten_shadows:great_serpent", Shape.ARCS, 0xD5C9ED, 7, "RDS", "I"),
        DEER("ten_shadows:round_deer", Shape.HEAL, 0xA6E5B8, 5, "RDS", "I"),
        OX("ten_shadows:piercing_ox", Shape.LANCE, 0xC598DE, 4, "RDS", "I"),
        MAHORAGA("ten_shadows:mahoraga", Shape.SWORDS, 0xF5C962, 8, "RDS", "I");

        public final String id;
        public final Shape shape;
        public final int color, flair;
        private final String overlay, nativeRoute;
        Plan(String id, Shape shape, int color, int flair, String overlay, String nativeRoute) {
            this.id = id;
            this.shape = shape;
            this.color = color;
            this.flair = flair;
            this.overlay = overlay;
            this.nativeRoute = nativeRoute;
        }
        public Route route(Phase phase) {
            return overlay.indexOf(phase.key) >= 0 ? Route.OVERLAY
                : nativeRoute.indexOf(phase.key) >= 0 ? Route.NATIVE : Route.ABSENT;
        }
    }

    private static final Plan[] PLANS = Plan.values();
    private static final Phase[] PHASES = Phase.values();

    public static Plan plan(String id) {
        for (var p : PLANS) if (p.id.equals(id)) return p;
        return null;
    }

    public static int tag(Plan plan, Phase phase) {
        return MAGIC | (plan.ordinal() << 8) | phase.ordinal();
    }

    public record Stage(Plan plan, Phase phase) {
        public static Stage decode(int packed) {
            if ((packed & 0xFFFF0000) != MAGIC) return null;
            int id = packed >>> 8 & 255, phase = packed & 255;
            return id < PLANS.length && phase < PHASES.length ? new Stage(PLANS[id], PHASES[phase]) : null;
        }
    }

    public static boolean chargePulse(int elapsed, int maximum) {
        return maximum >= 4 && (elapsed == maximum / 3 || elapsed == maximum * 2 / 3);
    }

    public record Sample(Phase phase, double progress, double alpha) {}

    /** After a single server impact, local echoes lose energy monotonically; no pulse or damage is simulated. */
    public static Sample sample(Plan plan, Phase phase, double progress) {
        double t = Math.clamp(progress, 0, 1);
        if ((phase == Phase.CONTACT || phase == Phase.RELEASE || phase == Phase.DISSIPATION)
            && plan.route(Phase.TRACE) == Route.OVERLAY) {
            if (t >= .73) return new Sample(Phase.TRACE, (t - .73) / .27, .115 * (1 - t) / .27);
            if (t >= .33 || phase == Phase.DISSIPATION)
                return new Sample(Phase.DISSIPATION, phase == Phase.DISSIPATION ? t / .73 : (t - .33) / .40,
                    .44 * (1 - t));
            return new Sample(phase, t / .33, .85 - .72 * t);
        }
        return new Sample(phase, t, Math.sin(Math.PI * (.14 + t * .86)) * .7);
    }

    private TechniqueTimeline() {}
}
