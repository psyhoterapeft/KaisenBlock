"""Source-level client wiring audit; does not replace an in-game input check."""
from pathlib import Path
import json

def reject_duplicate_keys(pairs):
    result = {}
    for key, value in pairs:
        assert key not in result, f"duplicate translation key: {key}"
        result[key] = value
    return result

project = Path(__file__).resolve().parents[2]
client = project / "src/client/java/com/cursedtech/client"
main = project / "src/main/java/com/cursedtech"
cursed_client = (client / "CursedTechClient.java").read_text(encoding="utf-8-sig")
hotkeys = (client / "HotkeyCasting.java").read_text(encoding="utf-8-sig")
radial = (client / "screen/RadialMenuScreen.java").read_text(encoding="utf-8-sig")
help_screen = (client / "screen/KeyHelpScreen.java").read_text(encoding="utf-8-sig")
hud = (client / "CursedHud.java").read_text(encoding="utf-8-sig")
requests = (client / "TechniqueRequests.java").read_text(encoding="utf-8-sig")
payload = (main / "net/TechniqueHoldPayload.java").read_text(encoding="utf-8-sig")

checks = [
    ("rebindable M key", "GLFW.GLFW_KEY_M" in cursed_client and "MAXIMUM_OUTPUT" in cursed_client),
    ("modifier press queue is consumed", "while (MAXIMUM_OUTPUT.wasPressed())" in cursed_client),
    ("hotkey mode resolves modifier", "MaximumOutputInputRules.resolve(" in hotkeys),
    ("hotkey mode transmits selected variant", "TechniqueRequests.start(slot, maximumOutput)" in hotkeys),
    ("hotkey release preserves selected variant", "activeMaximumOutput" in hotkeys and "requestId, activeMaximumOutput" in hotkeys),
    ("radial mode resolves modifier and keeps active hold", "MaximumOutputInputRules.resolveSelection(" in radial),
    ("radial mode transmits selected variant", "TechniqueRequests.start(next, nextMaximumOutput)" in radial),
    ("F8 controls list includes the modifier", "CursedTechClient.MAXIMUM_OUTPUT" in help_screen),
    ("F8 marks techniques with a maximum-output profile", "ability.maximumOutputSpec()" in help_screen
         and 'tr("maximum")' in help_screen and '"hold_maximum"' in help_screen),
    ("HUD uses actual rebound key", "EnglishKeyLabels.of(CursedTechClient.MAXIMUM_OUTPUT)" in hud),
    ("hold payload carries a server intent flag", "boolean maximumOutput" in payload and "PacketCodecs.BOOL" in payload),
    ("client sends modifier flag", "TechniqueHoldPayload.START, slot, id, maximumOutput" in requests),
]
for name, ok in checks:
    assert ok, name
    print("PASS", name)

for locale in ("en_us", "ru_ru"):
    data = json.loads((project / f"src/main/resources/assets/cursedtech/lang/{locale}.json").read_text(encoding="utf-8-sig"),
                      object_pairs_hook=reject_duplicate_keys)
    required = (
        "key.cursedtech.maximum_output",
        "gui.cursedtech.maximum_output",
        "gui.cursedtech.maximum_output_hold",
        "gui.cursedtech.maximum_output_key",
        "gui.cursedtech.maximum_output_unavailable",
        "hud.cursedtech.maximum_output",
        "msg.cursedtech.maximum_output_unavailable",
        "msg.cursedtech.maximum_output_blue",
        "msg.cursedtech.maximum_output_fuga",
        "msg.cursedtech.maximum_output_red",
        "msg.cursedtech.maximum_output_purple",
        "msg.cursedtech.maximum_output_rika",
        "msg.cursedtech.maximum_output_totality",
        "msg.cursedtech.maximum_output_fist",
        "msg.cursedtech.totality_space",
    )
    assert all(key in data and data[key] for key in required), (locale, required)
    print("PASS", locale, "translations", len(required))

print("CLIENT_WIRING_OK", len(checks) + 2, "checks")
