"""Check that the shared creature impact is only sent for confirmed hits."""
from pathlib import Path
import re

project = Path(__file__).resolve().parents[2]
main = project / "src/main/java/com/cursedtech"
client = project / "src/client/java/com/cursedtech/client/fx"
fx = (main / "Fx.java").read_text(encoding="utf-8-sig")
events = re.findall(r"public static final int (\w+)\s*=\s*(\d+);", fx)
event_id = dict(events).get("CREATURE_HIT")
assert event_id, "missing creature hit event"
assert sum(value == event_id for _, value in events) == 1
assert re.search(r"send\(world,\s*CREATURE_HIT,.*?,\s*0\);", fx, re.S)

for entity in ("CursedSpiritEntity", "JogoEntity", "DivineDogEntity"):
    source = (main / "entity" / (entity + ".java")).read_text(encoding="utf-8-sig")
    attack = source.split("public boolean tryAttack(Entity target)", 1)[1].split("\n    }", 1)[0]
    assert re.search(r"boolean hit = super\.tryAttack\(target\);.*?if \(hit && .*?Fx\.creatureHit\(", attack, re.S), entity
    assert "return hit;" in attack, entity

rika = (main / "entity/RikaEntity.java").read_text(encoding="utf-8-sig")
swipe = rika.split("private void swipe(", 1)[1].split("\n    }", 1)[0]
assert re.search(r"if\s*\(Tech\.hurt\(target,\s*owner,\s*damage\)\)\s*\{\s*Fx\.creatureHit\(", swipe)
manager = (client / "FxManager.java").read_text(encoding="utf-8-sig")
assert "case Fx.CREATURE_HIT -> CreatureHitEffect.draw(" in manager
print("CREATURE_VISUAL_WIRING_OK")
