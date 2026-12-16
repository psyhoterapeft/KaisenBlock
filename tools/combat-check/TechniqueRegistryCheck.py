"""Source-level registry audit (not an in-game integration test). Run from project root."""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[2] / "src/main/java/com/cursedtech/ability"
registry = (root / "Characters.java").read_text(encoding="utf-8-sig")
rows = re.findall(r'new Ability\("([^"]+)",([^\n]+)', registry)
# Payloads send technique indices, so a count alone cannot detect an old hotkey changing meaning.
known = {
    "gojo": ["blue", "red", "purple", "blink", "void_domain"],
    "sukuna": ["dismantle", "cleave", "fuga", "world_slash", "shrine"],
    "megumi": ["divine_dogs", "nue", "shadow_dive", "garden", "ten_shadows"],
    "yuji": ["black_flash", "divergent_fist", "dash", "combo"],
    "yuta": ["yuta_slash", "rika_summon", "rika_beam", "reverse_heal", "sword_domain"],
}
assert len(rows) == 23 and len({name for name, _ in rows}) == 23, rows
roster = {}
for character, block in re.findall(r'new CharacterDef\("(\w+)",[^\n]*List\.of\((.*?)^\s*\),', registry, re.S | re.M):
    assert character not in roster
    roster[character] = [m or "ten_shadows" for m in re.findall(r'new Ability\("([a-z_]+)"|TenShadows\.slot\(\)', block)]
assert roster == known, roster
assert [name for slots in roster.values() for name in slots if name != "ten_shadows"] == [name for name, _ in rows]

shadow = (root / "TenShadows.java").read_text(encoding="utf-8-sig")
assert 'SLOT_ID = "ten_shadows"' in shadow and re.search(r'SLOT\s*=\s*4;', shadow)
assert 'FORMS.put(form, new Ability(form.id, form.cost, form.cooldown, form.recovery,' in shadow
assert '(player, state) -> prepare(player, form)' in shadow and 'TechniqueEngine.prepare(p, FixedWindup.TEN_SHADOWS' in shadow
assert 'return FORMS.get(selected(p));' in shadow and 'ShadowRules.unlocked(form, mastery(p))' in shadow
engine = (root / "TechniqueEngine.java").read_text(encoding="utf-8-sig")
cast = engine.split("public static void cast(ServerPlayerEntity p, int index)", 1)[1].split("private static boolean castFixed(", 1)[0]
assert 'def == Characters.MEGUMI && index == TenShadows.SLOT && a.id().equals(TenShadows.SLOT_ID)' in cast
assert cast.index("TenShadows.restoreCooldown(p, st)") < cast.index("a = TenShadows.resolve(p)")
assert cast.index("a = TenShadows.resolve(p)") < cast.index("if (st.cooldowns[index] > 0)") < cast.index("castFixed(p, def, st, selected, index, null)")
assert engine.index("st.energyRhythm.paid(cost)") < engine.index("TenShadows.persistCooldown(p, a.cooldown())")
counts = {"hold": 0, "fixed": 0, "immediate": 0}
for name, arguments in rows:
    normal_caster = re.search(r'(\w+Techniques)::(\w+)', arguments)
    if normal_caster:
        cls, method = normal_caster.groups()
        code = (root / (cls + ".java")).read_text(encoding="utf-8-sig")
        body = re.search(r'public static boolean ' + method + r'\([^)]*\)\s*\{(.*?)\n    \}', code, re.S)
        assert body, name
        fixed = "TechniqueEngine.prepare(" in body.group(1)
        immediate = "TechniqueEngine.releaseNow(" in body.group(1)
        assert fixed != immediate, (name, body.group(1))
        kind = "fixed" if fixed else "immediate"
    else:
        hold = re.search(r'(\w+Techniques)\.(\w+_CHARGER)', arguments)
        assert hold, name
        cls, field = hold.groups()
        assert "ChargeSpec" in arguments or ".spec()" in arguments, name
        code = (root / (cls + ".java")).read_text(encoding="utf-8-sig")
        assert "ChargedCaster " + field + " = " in code, name
        kind = "hold"
    counts[kind] += 1
    print(name, kind)

for file in root.glob("*Techniques.java"):
    assert not re.search(r'\bScheduler\.(?:later|repeat)\(', file.read_text(encoding="utf-8-sig")), file
assert counts == {"hold": 3, "fixed": 7, "immediate": 13}, counts

by_name = dict(rows)
assert "GOJO_MAXIMUM_BLUE_OUTPUT" in by_name["blue"]
assert re.search(r'GOJO_MAXIMUM_BLUE_OUTPUT\s*=\s*new MaximumOutputSpec\(\s*MaximumOutputBlueProfile\.ENERGY_COST,\s*MaximumOutputBlueProfile\.COOLDOWN_TICKS,\s*MaximumOutputBlueProfile\.RECOVERY_TICKS,\s*new ChargeSpec\(MaximumOutputBlueProfile\.MIN_CHARGE_TICKS,\s*MaximumOutputBlueProfile\.MAX_CHARGE_TICKS\),\s*GojoTechniques\.MAXIMUM_BLUE_CHARGER\)', registry, re.S)
profile = (root / "MaximumOutputBlueProfile.java").read_text(encoding="utf-8-sig")
assert re.search(r'ENERGY_COST\s*=\s*72', profile)
assert re.search(r'COOLDOWN_TICKS\s*=\s*360', profile)
assert re.search(r'RECOVERY_TICKS\s*=\s*14', profile)
assert re.match(r'\s*28,\s*150,\s*4,\s*GojoTechniques::blue', by_name["blue"]), by_name["blue"]
assert re.fullmatch(r"\s*78,\s*420,\s*22,\s*null,\s*ProjectileChargeProfile\.FUGA\.spec\(\),\s*SukunaTechniques\.FUGA_CHARGER,\s*SUKUNA_MAXIMUM_FUGA_OUTPUT\),", by_name["fuga"])
assert re.search(r"SUKUNA_MAXIMUM_FUGA_OUTPUT\s*=\s*new MaximumOutputSpec\(\s*118,\s*620,\s*42,\s*ProjectileChargeProfile\.MAXIMUM_FUGA\.spec\(\),\s*SukunaTechniques\.MAXIMUM_FUGA_CHARGER\)", registry)
assert re.fullmatch(
    r"\s*34,\s*135,\s*12,\s*null,\s*ProjectileChargeProfile\.RED\.spec\(\),"
    r"\s*GojoTechniques\.RED_CHARGER,\s*GOJO_MAXIMUM_RED_OUTPUT\),", by_name["red"])
assert re.search(
    r"GOJO_MAXIMUM_RED_OUTPUT\s*=\s*new MaximumOutputSpec\(\s*54,\s*230,\s*24,"
    r"\s*ProjectileChargeProfile\.MAXIMUM_RED\.spec\(\),\s*GojoTechniques\.MAXIMUM_RED_CHARGER\)", registry)
assert re.fullmatch(
    r"\s*96,\s*640,\s*32,\s*null,\s*new ChargeSpec\(PurpleChargeProfile\.MIN_TICKS,\s*"
    r"PurpleChargeProfile\.MAX_TICKS\),\s*GojoTechniques\.PURPLE_CHARGER,\s*GOJO_MAXIMUM_PURPLE_OUTPUT\),",
    by_name["purple"])
assert re.search(
    r"GOJO_MAXIMUM_PURPLE_OUTPUT\s*=\s*new MaximumOutputSpec\(\s*142,\s*880,\s*"
    r"PurpleChargeProfile\.MAXIMUM_RECOVERY_TICKS,\s*new ChargeSpec\(PurpleChargeProfile\.MAXIMUM_MIN_TICKS,"
    r"\s*PurpleChargeProfile\.MAXIMUM_MAX_TICKS\),\s*GojoTechniques\.MAXIMUM_PURPLE_CHARGER\)", registry)
assert all("MAXIMUM_" not in args for name, args in rows if name not in {"blue", "fuga", "red", "purple", "rika_beam", "divine_dogs", "divergent_fist"})
gojo = (root / "GojoTechniques.java").read_text(encoding="utf-8-sig")
assert "RED_CHARGER = redCharger(ProjectileChargeProfile.RED);" in gojo
assert "MAXIMUM_RED_CHARGER = redCharger(ProjectileChargeProfile.MAXIMUM_RED);" in gojo
assert "PURPLE_CHARGER = purpleCharger(false);" in gojo
assert "MAXIMUM_PURPLE_CHARGER = purpleCharger(true);" in gojo
assert "public static final ChargedCaster MAXIMUM_BLUE_CHARGER" in gojo
assert "MaximumOutputBlueProfile.fromTicks(chargeTicks)" in gojo
assert "TechniqueEngine.repeatAfterRelease(p, profile.durationTicks()" in gojo
engine = (root / "TechniqueEngine.java").read_text(encoding="utf-8-sig")
assert "payload.maximumOutput()" in engine
assert "MaximumOutputSpec maximumSpec = maximumOutput ? a.maximumOutputSpec() : null" in engine
assert "reservedEnergy = creative ? 0 : cost" in engine
assert "hold.caster.cast(p, hold.world, st" in engine
assert "ChargedCastTiming.afterCharge(baseCooldown, hold.recoveryTicks, chargeTicks)" in engine
payload = (root.parent / "net/TechniqueHoldPayload.java").read_text(encoding="utf-8-sig")
assert "boolean maximumOutput" in payload and "PacketCodecs.BOOL" in payload
print("REGISTRY_OK", len(rows) + 1, counts | {"dynamic": 1}, "MAXIMUM_OUTPUT_OK blue=72/360/14 charge=12..24 server=authoritative")
