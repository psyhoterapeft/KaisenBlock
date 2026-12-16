package com.cursedtech.ability;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Characters {
    private static final Map<String, CharacterDef> BY_ID = new LinkedHashMap<>();
    private static final MaximumOutputSpec GOJO_MAXIMUM_BLUE_OUTPUT = new MaximumOutputSpec(
        MaximumOutputBlueProfile.ENERGY_COST, MaximumOutputBlueProfile.COOLDOWN_TICKS,
        MaximumOutputBlueProfile.RECOVERY_TICKS,
        new ChargeSpec(MaximumOutputBlueProfile.MIN_CHARGE_TICKS, MaximumOutputBlueProfile.MAX_CHARGE_TICKS),
        GojoTechniques.MAXIMUM_BLUE_CHARGER);

    private static final MaximumOutputSpec GOJO_MAXIMUM_RED_OUTPUT = new MaximumOutputSpec(
        54, 230, 24, ProjectileChargeProfile.MAXIMUM_RED.spec(), GojoTechniques.MAXIMUM_RED_CHARGER);

    private static final MaximumOutputSpec GOJO_MAXIMUM_PURPLE_OUTPUT = new MaximumOutputSpec(
        142, 880, PurpleChargeProfile.MAXIMUM_RECOVERY_TICKS,
        new ChargeSpec(PurpleChargeProfile.MAXIMUM_MIN_TICKS, PurpleChargeProfile.MAXIMUM_MAX_TICKS),
        GojoTechniques.MAXIMUM_PURPLE_CHARGER);

    private static final MaximumOutputSpec SUKUNA_MAXIMUM_FUGA_OUTPUT = new MaximumOutputSpec(
        118, 620, 42, ProjectileChargeProfile.MAXIMUM_FUGA.spec(), SukunaTechniques.MAXIMUM_FUGA_CHARGER);

    private static final MaximumOutputSpec YUTA_MAXIMUM_RIKA_OUTPUT = new MaximumOutputSpec(
        MaximumCompanionProfiles.RIKA_COST, MaximumCompanionProfiles.RIKA_COOLDOWN, MaximumCompanionProfiles.RIKA_RECOVERY,
        new ChargeSpec(MaximumCompanionProfiles.RIKA_MIN, MaximumCompanionProfiles.RIKA_MAX), YutaTechniques.MAXIMUM_RIKA_CHARGER);
    private static final MaximumOutputSpec MEGUMI_MAXIMUM_TOTALITY_OUTPUT = new MaximumOutputSpec(
        MaximumCompanionProfiles.TOTALITY_COST, MaximumCompanionProfiles.TOTALITY_COOLDOWN, MaximumCompanionProfiles.TOTALITY_RECOVERY,
        new ChargeSpec(MaximumCompanionProfiles.TOTALITY_MIN, MaximumCompanionProfiles.TOTALITY_MAX), MegumiTechniques.MAXIMUM_TOTALITY_CHARGER);
    private static final MaximumOutputSpec YUJI_MAXIMUM_FIST_OUTPUT = new MaximumOutputSpec(
        MaximumCompanionProfiles.FIST_COST, MaximumCompanionProfiles.FIST_COOLDOWN, MaximumCompanionProfiles.FIST_RECOVERY,
        new ChargeSpec(MaximumCompanionProfiles.FIST_MIN, MaximumCompanionProfiles.FIST_MAX), YujiTechniques.MAXIMUM_FIST_CHARGER);

    public static final CharacterDef GOJO = add(new CharacterDef("gojo", 0x3FA9FF, 220, 1.8f, List.of(
        new Ability("blue", 28, 150, 4, GojoTechniques::blue, GOJO_MAXIMUM_BLUE_OUTPUT),
        new Ability("red", 34, 135, 12, null, ProjectileChargeProfile.RED.spec(), GojoTechniques.RED_CHARGER, GOJO_MAXIMUM_RED_OUTPUT),
        new Ability("purple", 96, 640, 32, null, new ChargeSpec(PurpleChargeProfile.MIN_TICKS, PurpleChargeProfile.MAX_TICKS), GojoTechniques.PURPLE_CHARGER, GOJO_MAXIMUM_PURPLE_OUTPUT),
        new Ability("blink", 12, 38, 4, GojoTechniques::blink),
        new Ability("void_domain", 90, 1800, 12, GojoTechniques::domain)
    ), null));

    public static final CharacterDef SUKUNA = add(new CharacterDef("sukuna", 0xE0303A, 220, 1.3f, List.of(
        new Ability("dismantle", 17, 28, FixedWindup.DISMANTLE.recoveryTicks(), SukunaTechniques::dismantle),
        new Ability("cleave", 28, 95, FixedWindup.CLEAVE.recoveryTicks(), SukunaTechniques::cleave),
        new Ability("fuga", 78, 420, 22, null, ProjectileChargeProfile.FUGA.spec(), SukunaTechniques.FUGA_CHARGER, SUKUNA_MAXIMUM_FUGA_OUTPUT),
        new Ability("world_slash", 108, 900, 9, SukunaTechniques::worldSlash),
        new Ability("shrine", 160, 1800, 12, SukunaTechniques::domain)
    ), SukunaTechniques::passive));

    public static final CharacterDef MEGUMI = add(new CharacterDef("megumi", 0x6B5BD6, 175, 1.4f, List.of(
        new Ability("divine_dogs", 36, 560, 4, MegumiTechniques::divineDogs, MEGUMI_MAXIMUM_TOTALITY_OUTPUT),
        new Ability("nue", 46, 480, 4, MegumiTechniques::nue),
        new Ability("shadow_dive", 18, 110, 4, MegumiTechniques::shadowDive),
        new Ability("garden", 130, 1800, 12, MegumiTechniques::domain),
        TenShadows.slot()
    ), null));

    public static final CharacterDef YUJI = add(new CharacterDef("yuji", 0xFF4D6D, 145, 1.65f, List.of(
        new Ability("black_flash", 24, 65, 4, YujiTechniques::blackFlash),
        new Ability("divergent_fist", 17, 38, 9, YujiTechniques::divergentFist, YUJI_MAXIMUM_FIST_OUTPUT),
        new Ability("dash", 12, 27, 9, YujiTechniques::dash),
        new Ability("combo", 31, 100, FixedWindup.COMBO.recoveryTicks(), YujiTechniques::combo)
    ), YujiTechniques::passive));

    public static final CharacterDef YUTA = add(new CharacterDef("yuta", YutaTechniques.COLOR, YutaBalance.ENERGY, 1.75f, List.of(
        new Ability("yuta_slash", 16, 36, FixedWindup.YUTA_SLASH.recoveryTicks(), YutaTechniques::slash),
        new Ability("rika_summon", 40, YutaBalance.RIKA_COOLDOWN, 4, YutaTechniques::summon),
        new Ability("rika_beam", 50, 240, FixedWindup.RIKA_BEAM.recoveryTicks(), YutaTechniques::beam, YUTA_MAXIMUM_RIKA_OUTPUT),
        new Ability("reverse_heal", 28, 180, FixedWindup.REVERSE_HEAL.recoveryTicks(), YutaTechniques::heal),
        new Ability("sword_domain", 125, 1800, 12, YutaTechniques::domain)
    ), YutaTechniques::passive));

    public static final List<CharacterDef> ALL = List.copyOf(BY_ID.values());

    private Characters() {}

    private static CharacterDef add(CharacterDef def) {
        BY_ID.put(def.id(), def);
        return def;
    }

    public static CharacterDef get(String id) {
        return BY_ID.get(id);
    }
}
