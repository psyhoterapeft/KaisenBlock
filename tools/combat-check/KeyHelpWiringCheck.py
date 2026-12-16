"""Verify the F8 entry point, rebind semantics, and help-only localization."""
import argparse
import json
from pathlib import Path
import re
import zipfile

root = Path(__file__).resolve().parents[2]
client = root / "src/client/java/com/cursedtech/client"
asset = root / "src/main/resources/assets/cursedtech"
parser = argparse.ArgumentParser()
parser.add_argument("--jar", nargs="?", const=root / "build/libs/cursedtech-1.0.0.jar", type=Path)
args = parser.parse_args()
read = lambda path: path.read_text(encoding="utf-8")
screen = read(client / "screen/KeyHelpScreen.java")

# The original screen squashed all lines into the available height; the new body scrolls.
assert "context.enableScissor(" in screen and "public boolean mouseScrolled(" in screen, \
    "F8 still lacks a clipped, scrollable list"
assert "getMatrices().scale(" not in screen, "help text must retain native font height"
assert 'currentScreen==null)client.setScreen(new com.cursedtech.client.screen.KeyHelpScreen())' \
    in read(client / "CursedTechClient.java")
assert "new KeybindsScreen(this, client.options)" in screen
assert "public boolean shouldPause()" in screen and "return false;" in screen
assert "CastControlMode.toggle()" in screen and "CastControlMode.label()" in screen
assert "ClientState.def()" in screen and "character.cursedtech." in screen
assert "KEY_HELP.matchesKey(keyCode, scanCode)" in screen
assert "EnglishKeyLabels.of(binding)" in screen and "binding.isUnbound()" in screen
for binding in ("RADIAL", "ABILITY_KEYS", "MAXIMUM_OUTPUT", "CAST_MODE", "MENU", "DODGE", "PARRY",
                "GUARD", "SIMPLE_DOMAIN", "RENDER_QUALITY", "RENDER_DIAGNOSTICS", "KEY_HELP"):
    assert re.search(r"\b" + binding + r"\b", screen), binding
for binding in ("attackKey", "sneakKey", "useKey"):
    assert re.search(r"\b" + binding + r"\b", screen), binding
assert 'tr("launch_hint"), false, options.sneakKey, options.attackKey' in screen
assert '"key.keyboard.left.control"' in screen and '"key.keyboard.right.control"' in screen
for token in ("GLFW_KEY_PAGE_UP", "GLFW_KEY_PAGE_DOWN", "GLFW_KEY_HOME", "GLFW_KEY_END",
              "appendClickableNarrations", "mouseDragged", "Math.clamp(", "KeyHelpLayout"):
    assert token in screen, token
assert not re.search(r'\b(?:setBoundKey|write|save|TechniqueRequests)\s*\(', screen), \
    "help screen should not remap or send casts"


def unique(pairs):
    out = {}
    for key, value in pairs:
        assert key not in out, f"duplicate localization key {key}"
        out[key] = value
    return out


langs = [asset / f"lang/{locale}.json" for locale in ("en_us", "ru_ru")]
names = [json.loads(read(path), object_pairs_hook=unique) for path in langs]
prefix = "gui.cursedtech.keyhelp."
keys = [{key for key, value in lang.items() if key.startswith(prefix) and value.strip()} for lang in names]
assert keys[0] == keys[1] and len(keys[0]) >= 18, keys
for suffix in ("title", "section.techniques", "section.combat", "section.options",
               "change", "character", "mode", "unbound", "narration"):
    assert prefix + suffix in keys[0], suffix

if args.jar:
    with zipfile.ZipFile(args.jar) as jar:
        assert jar.testzip() is None
        for path in langs:
            assert jar.read(f"assets/cursedtech/lang/{path.name}") == path.read_bytes()
        for class_name in ("KeyHelpScreen", "KeyHelpScreen$HelpList", "KeyHelpLayout"):
            assert jar.read(f"com/cursedtech/client/screen/{class_name}.class").startswith(b"\xca\xfe\xba\xbe")
print(f"KeyHelpWiringCheck PASS {len(keys[0])} RU/EN F8 strings / current binds / keyboard scroll / rebind")
