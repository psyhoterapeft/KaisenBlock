"""Release gate: locale coverage, Minecraft placeholders, branding, packaged asset parity."""
import argparse
from collections import Counter
import json
from pathlib import Path
import re
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
LANG = "assets/cursedtech/lang"
LOCALES = ("en_us", "ru_ru", "de_de", "ja_jp", "fr_fr")
BRAND = ("itemGroup.cursedtech", "key.categories.cursedtech", "gui.cursedtech.key_help", "gui.cursedtech.keyhelp.kicker")
ASSETS = ("geo/entity/rika.geo.json", "animations/entity/rika.animation.json", "textures/entity/rika.png", "textures/entity/rika_glowmask.png")
FORMAT = re.compile(r"%(?:(\d+)\$)?([a-zA-Z%])")


def unique(pairs):
    out = {}
    for key, value in pairs:
        assert key not in out, f"duplicate JSON key: {key}"
        out[key] = value
    return out


def formatting(value):
    tokens = Counter()
    implicit = 1
    for match in FORMAT.finditer(value):
        index, kind = match.groups()
        assert kind in ("s", "%"), f"unsupported Minecraft placeholder: {value}"
        if kind == "s" and index is None:
            index, implicit = str(implicit), implicit + 1
        if kind == "%" and index is None:
            continue
        tokens[index, kind] += 1
    return tokens


parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--jar", type=Path)
args = parser.parse_args()
resources = ROOT / "src/main/resources"
raw = {locale: (resources / LANG / f"{locale}.json").read_bytes() for locale in LOCALES}
langs = {locale: json.loads(value.decode("utf-8"), object_pairs_hook=unique) for locale, value in raw.items()}
base = langs["en_us"]
for locale, locale_keys in langs.items():
    assert locale_keys.keys() == base.keys(), f"{locale}: missing={base.keys()-locale_keys.keys()}, extra={locale_keys.keys()-base.keys()}"
    assert all("kaisenblock" in locale_keys[key].casefold() for key in BRAND), locale
    assert all(isinstance(value, str) and value.strip() for value in locale_keys.values()), locale
    for key, translated in locale_keys.items():
        assert formatting(translated) == formatting(base[key]), (locale, key, translated, base[key])

if args.jar:
    with ZipFile(args.jar) as jar:
        assert jar.testzip() is None
        mod = json.loads(jar.read("fabric.mod.json"))
        assert mod["id"] == "cursedtech" and mod["name"] == "KaisenBlock"
        assert jar.read("LICENSE_KaisenBlock") == (ROOT / "LICENSE").read_bytes()
        for locale, value in raw.items():
            assert jar.read(f"{LANG}/{locale}.json") == value, locale
        for asset in ASSETS:
            path = f"assets/cursedtech/{asset}"
            assert jar.read(path) == (resources / path).read_bytes(), asset

print(f"LOCALE_PASS: {len(LOCALES)} languages, {len(base)} keys each; placeholders and brand" + ("; release JAR, license and 4 Rika assets" if args.jar else ""))
