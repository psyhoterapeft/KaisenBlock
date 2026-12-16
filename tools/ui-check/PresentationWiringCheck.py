"""Domain presentation, settings and glyphs are runtime features, not just language strings."""
from pathlib import Path
import json
import re
import sys
import zipfile

root = Path(__file__).resolve().parents[2]
src = root / 'src/client/java/com/cursedtech/client'
read = lambda file: (src / file).read_text(encoding="utf-8-sig")
hud = read('CursedHud.java')
assert 'HudRules.banner(' in hud and 'RenderQuality.cinematicTitles()' in hud, 'No client-driven title transition'
assert 'RenderQuality.hudScale()' in hud and 'RenderQuality.minimalHud()' in hud
assert 'ShrineVisualRules.distanceToEdge' in hud and 'HudRules.edgeBlocks(' in hud
assert 'HudRules.overlap(' in hud and 'ClientDomains.remaining(best)' in hud
assert 'new PresentationScreen(' in read('screen/TechniqueMenuScreen.java')
menu = read('screen/PresentationScreen.java')
radial = read('screen/RadialMenuScreen.java')
assert 'RenderQuality.apply(' in menu and 'PresentationSettings.DEFAULTS' in menu
assert 'TechniqueGlyph.draw(' in radial and 'ClientUtil.abilityIcon(' in radial
assert 'HudRules.reason(' in radial and 'energyAtStart' in radial
assert 'TechniqueRequests.start(next, nextMaximumOutput)' in radial
assert 'TechniqueRequests.finish(action, activeHoldIndex, activeHoldRequestId, activeMaximumOutput)' in radial
assert 'ctx.fill(' not in menu + read('screen/TechniqueGlyph.java')
abilities = root/'src/main/java/com/cursedtech/ability'
registry = (abilities/'Characters.java').read_text()
ids = set(re.findall(r'new Ability\("([a-z_]+)"', registry))
assert registry.count('TenShadows.slot()') == 1
slot = re.search(r'SLOT_ID\s*=\s*"([a-z_]+)"', (abilities/'TenShadows.java').read_text()).group(1)
assert slot not in ids
ids.add(slot)
glyphs = re.findall(r'case "([a-z_]+)" -> "([.#/]+)"', read('screen/TechniqueGlyph.java'))
assert set(dict(glyphs)) == ids and len(set(v for _, v in glyphs)) == len(ids), 'Pictogram coverage'
assert all(len(value.split('/')) == 11 and all(len(row) == 11 for row in value.split('/')) for _, value in glyphs)
locales = [json.loads((root / ('src/main/resources/assets/cursedtech/lang/' + loc + '.json')).read_text()) for loc in ('en_us', 'ru_ru')]
keys = {key for lang in locales for key in lang if key.startswith('gui.cursedtech.display.')}
assert 'gui.cursedtech.display.shake' in keys and 'gui.cursedtech.display.clash' in keys
for key in sorted(keys):
    assert all(lang.get(key) for lang in locales), key
    assert locales[0][key].count('%s') == locales[1][key].count('%s'), key
if len(sys.argv) > 1:
    with zipfile.ZipFile(sys.argv[1]) as jar:
        for cls in ('HudRules','render/PresentationSettings','screen/PresentationScreen','screen/TechniqueGlyph'):
            assert 'com/cursedtech/client/' + cls + '.class' in jar.namelist()
        for loc, lang in zip(('en_us','ru_ru'), locales):
            assert json.loads(jar.read('assets/cursedtech/lang/'+loc+'.json')) == lang
print('PRESENTATION_WIRING_OK:', len(ids), 'distinct glyphs;', len(keys), 'bilingual settings and HUD keys')
