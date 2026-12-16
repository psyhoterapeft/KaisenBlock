"""Source audit for the Infinity and domain clash effect entry points."""
from pathlib import Path
import re

project = Path(__file__).resolve().parents[2]
main = project / "src/main/java/com/cursedtech"
client = project / "src/client/java/com/cursedtech/client/fx"


def read(path):
    return path.read_text(encoding="utf-8-sig")


events = dict(re.findall(r"public static final int (\w+)\s*=\s*(\d+);", read(main / "Fx.java")))
for event in ("INFINITY_IMPACT", "DOMAIN_CLASH"):
    assert event in events, f"missing defense visual event: {event}"
    assert list(events.values()).count(events[event]) == 1, f"duplicate FX type: {event}"

states = read(main / "state/PlayerStates.java")
impact = states.index("Fx.INFINITY_IMPACT")
listener = states.rindex("ServerLivingEntityEvents.ALLOW_DAMAGE.register", 0, impact)
defense = states[listener:states.index("return true;", impact)]
assert re.search(r"p\.isAlive\(\)\s*&&\s*!p\.isSpectator\(\).*?IS_PROJECTILE.*?"
                 r"EnergyRhythm\.canPay\(st\.energy,\s*5\)\s*\|\|\s*p\.isCreative\(\).*?"
                 r"if\s*\(!p\.isCreative\(\)\)\s*st\.energy\s*=\s*st\.energyRhythm\.spend\(st\.energy,\s*5\);.*?"
                 r"source\.getSource\(\).*?Fx\.send\(.*?Fx\.INFINITY_IMPACT,.*?,\s*0\);.*?return false;",
                 defense, re.S), "Infinity effect must follow the guarded single debit and projectile direction"
assert defense.count("st.energyRhythm.spend(") == 1
domain = read(main / "domain/DomainEngine.java")
assert re.search(r"if \(!clash\(a, b\)\) continue;.*?DomainClashVisual\.seam\(.*?"
                 r"Fx\.send\(.*?Fx\.DOMAIN_CLASH,.*?,\s*0\);", domain, re.S)
manager = read(client / "FxManager.java")
assert "case Fx.INFINITY_IMPACT -> InfinityEffect.draw(" in manager
assert "case Fx.DOMAIN_CLASH -> DomainClashEffect.draw(" in manager
print("DEFENSE_VISUAL_WIRING_OK")
