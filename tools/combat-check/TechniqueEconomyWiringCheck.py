"""Audit real payment/cleanup ordering and, optionally, the compiled Fabric artifact."""
import argparse
from pathlib import Path
from zipfile import ZipFile

parser = argparse.ArgumentParser()
parser.add_argument("--jar", type=Path)
args = parser.parse_args()
base = Path(__file__).resolve().parents[2] / "src/main/java/com/cursedtech"
engine = (base / "ability/TechniqueEngine.java").read_text(encoding="utf-8")
commands = (base / "ModCommands.java").read_text(encoding="utf-8")

normal = engine[engine.index("public static void cast("):engine.index("private static void executeCharged(")]
assert normal.index("EnergyRhythm.canPay(") < normal.index("st.energy -= cost;") < normal.index("a.caster().cast(")
assert normal.index("EnergyRhythm.refund(") < normal.index("st.energyRhythm.paid(cost)") < normal.index("accept(cast, st, def)")
assert "if (!cast.accepted) cast.pendingCombo = step;" in engine and "cast.pendingCombo = null;" in engine
assert "if (elapsed == 1) st.energyRhythm.paid(hold.reservedEnergy);" in engine
assert "EnergyRhythm.refund(st.energy, hold.reservedEnergy, def.maxEnergy())" in engine
assert engine.index("!preparation.canRelease.getAsBoolean()") < engine.index("preparation.cast.release.releasePrepared()")

reset = commands[commands.index("private static int reset("):]
assert commands.count(".requires(src -> src.hasPermissionLevel(2))") == 2
assert 'reset(EntityArgumentType.getPlayer(ctx, "player"))' in commands
assert reset.index("TechniqueEngine.invalidate(p)") < reset.index("p.removeAttached(") < reset.index("st.reset(0)")
assert reset.index("CombatActions.stopSimpleDomain(") < reset.index("st.reset(0)")
refill = commands[commands.index('CommandManager.literal("refill")'):commands.index("private static int reset(")]
assert refill.index("PlayerStates.character(p)") < refill.index("if (def == null)") < refill.index("st.energy = def.maxEnergy()")
assert refill.index("java.util.Arrays.fill(st.cooldowns, 0)") < refill.index("PlayerStates.sync(p)")

if args.jar:
    with ZipFile(args.jar) as jar:
        for cls, symbols in {
            "ModCommands": ("maxEnergy", "stopSimpleDomain", "invalidate"),
            "combat/EnergyRhythm": ("canPay", "refund", "paid", "spend"),
            "ability/TechniqueEngine": ("pendingCombo", "playRelease", "playWindup", "canRelease", "refund"),
        }.items():
            code = jar.read("com/cursedtech/" + cls + ".class")
            assert all(symbol.encode() in code for symbol in symbols), cls
print("TECHNIQUE_ECONOMY_WIRING_OK: server casts, reservations, partner gate, operator reset/refill"
      + (" + JAR" if args.jar else ""))
