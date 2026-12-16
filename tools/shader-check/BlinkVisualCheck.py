"""Verify Blink's server event, render dispatch and endpoint culling wiring."""
from pathlib import Path
import re

project = Path(__file__).resolve().parents[2]
main = project / "src/main/java/com/cursedtech"
client = project / "src/client/java/com/cursedtech/client/fx"


def read(path):
    return path.read_text(encoding="utf-8-sig")


events = dict(re.findall(r"public static final int (\w+)\s*=\s*(\d+);", read(main / "Fx.java")))
assert "BLINK_TRACE" in events, "Blink needs a dedicated transient event"
assert list(events.values()).count(events["BLINK_TRACE"]) == 1, "Blink event ID overlaps another FX"

gojo = read(main / "ability/GojoTechniques.java")
blink = gojo.split("public static boolean blink(", 1)[1].split("\n    }", 1)[0]
assert blink.count("Fx.send(") == 1, "Blink should emit one visual event"
assert blink.index("TechniqueEngine.releaseNow(p)") < blink.index("p.requestTeleport(") < blink.index("Fx.send(")
assert re.search(
    r"Fx\.send\(w,\s*Fx\.BLINK_TRACE,\s*start\.add\(0,\s*1,\s*0\),\s*target\.subtract\(start\),"
    r"\s*BLUE,\s*[\d.]+f,\s*10,\s*0\);", blink,
), "Blink must carry the exact destination offset as a short, budgeted effect"
assert "Fx.BLINK_TRACE -> dir.length() + size * 2" in read(main / "vfx/VfxEngine.java")
assert "case Fx.BLINK_TRACE -> BlinkEffect.draw(" in read(client / "FxManager.java")
assert "start.add(displacement)" in read(client / "BlinkEffect.java")
print("BLINK_VISUAL_WIRING_OK")
