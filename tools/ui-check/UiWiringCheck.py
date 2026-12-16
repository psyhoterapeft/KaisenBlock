"""Source and optional packaged-artifact checks for the modern menus."""
import argparse
import json
from pathlib import Path
import re
from zipfile import ZipFile

parser = argparse.ArgumentParser()
parser.add_argument("--jar", type=Path)
args = parser.parse_args()
root = Path(__file__).resolve().parents[2]
src = root / "src/client/java/com/cursedtech/client"
screen = src / "screen"
def read(path):
    return path.read_text(encoding="utf-8-sig")

select = read(screen / "CharacterSelectScreen.java")
menu = read(screen / "TechniqueMenuScreen.java")
radial = read(screen / "RadialMenuScreen.java")
hud = read(src / "CursedHud.java")
assert "trimToWidth(" not in select, "Character select truncates full ability names"
assert "layoutScale()" not in select, "Whole-screen scale shrinks text in narrow viewports"
assert "new SelectCharacterPayload(" in select and select.count("new SelectCharacterPayload(") == 1
assert "canSend(SelectCharacterPayload.ID)" in select
assert "return !forced;" in select
assert "GLFW_KEY_ENTER" in select and "GLFW_KEY_LEFT" in select
assert "TechniqueListWidget" in select and "TechniqueListWidget" in menu
assert "new CharacterSelectScreen(false, this)" in menu and "CastControlMode.toggle();" in menu

cards = read(screen / "TechniqueListWidget.java")
assert "textRenderer.wrapLines" in cards and "trimToWidth(" not in cards and "List.copyOf(" in cards
assert "ctx.enableScissor(" in cards and "ctx.disableScissor();" in cards and "finally" in cards
assert "mouseScrolled(" in cards and "GLFW_KEY_PAGE_DOWN" in cards and "maximumOutputSpec()" in cards
assert "condensed && !open ? List.of()" in cards and "if (heroSize > 0)" in cards, \
       "Compact preview wastes the first screen on duplicated portrait and unopened stats"
assert "UiLayout.radial(" in radial and "TechniqueRequests.start(next, nextMaximumOutput)" in radial
assert "TechniqueRequests.cast(i)" in radial and "TechniqueHoldPayload.RELEASE" in radial
assert "EnglishKeyLabels.of(CursedTechClient.MAXIMUM_OUTPUT)" in hud
ui_files = [select, menu, cards, radial, hud, read(screen / "CursedUi.java")]
assert all("ctx.fill(" not in code and "ctx.fillGradient(" not in code for code in ui_files)

locale_files = [root / f"src/main/resources/assets/cursedtech/lang/{loc}.json" for loc in ("en_us", "ru_ru")]
keys = set(re.findall(r'"(gui\.cursedtech\.ui\.[a-z_]+)"', "\n".join(ui_files)))
assert len(keys) >= 8, "Missing menu copy"
def unique(pairs):
    out = {}
    for key, value in pairs:
        assert key not in out, key
        out[key] = value
    return out
registry = read(root / "src/main/java/com/cursedtech/ability/Characters.java")
ids = re.findall(r'new Ability\("([a-z_]+)"', registry)
assert registry.count("TenShadows.slot()") == 1
shadows = read(root / "src/main/java/com/cursedtech/ability/ShadowKind.java")
ids.extend(re.findall(r'^\s*[A-Z_]+\("([a-z_]+)",', shadows, re.M))
ids.append("ten_shadows")
assert len(set(ids)) == len(ids) == 31

for file in locale_files:
    d = json.loads(read(file), object_pairs_hook=unique)
    assert all(d.get(key) for key in keys), (file.name, keys - d.keys())
    assert all(d.get(f"ability.cursedtech.{ab}{suffix}") for ab in
               ids
               for suffix in ("", ".desc"))

if args.jar:
    with ZipFile(args.jar) as jar:
        assert jar.testzip() is None
        for file in locale_files:
            assert jar.read(f"assets/cursedtech/lang/{file.name}") == file.read_bytes()
        for cls, symbols in {
            "screen/CharacterSelectScreen": ("UiLayout", "SelectCharacterPayload", "TechniqueListWidget"),
            "screen/TechniqueMenuScreen": ("UiLayout", "CastControlMode", "TechniqueListWidget"),
            "screen/TechniqueListWidget": ("gui.cursedtech.ui.tech_stats", "UiLayout", "maximumOutputSpec"),
            "screen/RadialMenuScreen": ("UiLayout", "TechniqueRequests"),
            "screen/CursedUi": ("ClientUtil",),
        }.items():
            code = jar.read("com/cursedtech/client/" + cls + ".class")
            assert all(symbol.encode() in code for symbol in symbols), cls
print(f"UI_WIRING_OK: character select, J, radial, HUD, {len(keys)} bilingual UI keys" + (" + JAR" if args.jar else ""))
