"""Audit the shared GUI workaround for world depth/Iris, including indirect consumers."""
import argparse
from pathlib import Path
import re
import zipfile

parser = argparse.ArgumentParser()
parser.add_argument("--jar", type=Path, default=Path("build/libs/cursedtech-1.0.0.jar"))
parser.add_argument("--source-only", action="store_true")
args = parser.parse_args()
base = Path('src/client/java/com/cursedtech/client')
layer = (base/'render/CursedGuiLayer.java').read_text(encoding='utf-8')
assert all(v in layer for v in ['COLOR_PROGRAM','ALWAYS_DEPTH_TEST','COLOR_MASK','DISABLE_CULLING','TRANSLUCENT_TRANSPARENCY','MAIN_TARGET'])
util = (base/'ClientUtil.java').read_text(encoding='utf-8')
assert 'ctx.fill(CursedGuiLayer.COLOR' in util and 'ctx.fillGradient(CursedGuiLayer.COLOR' in util
assert 'getBuffer(CursedGuiLayer.COLOR)' in util and 'RenderLayer.getGui()' not in util
tex = util[util.index('public static void tex'):util.index('public static void arc')]
assert tex.index('ctx.draw()') < tex.index('setShaderColor(1f, 1f, 1f, alpha)')
assert 'finally' in tex and 'setShaderColor(1f, 1f, 1f, 1f)' in tex
arc = util[util.index('public static void arc'):util.index('public static void border')]
assert arc.count('vc.vertex(') == 4

files = ['CursedHud','screen/CharacterSelectScreen','screen/KeyHelpScreen','screen/RadialMenuScreen',
    'screen/TechniqueMenuScreen','render/RenderDiagnostics', 'screen/CursedUi', 'screen/TechniqueListWidget']
expected = {}
for name in files:
    s = (base/(name+'.java')).read_text(encoding='utf-8')
    assert not re.search(r'\b(?:ctx|context)\.(?:fill|fillGradient|drawBorder)\(', s), name
    direct = 'ClientUtil.fill(' in s or 'ClientUtil.gradient(' in s
    if not direct:
        qualified = 'CursedUi.panel(' in s and 'CursedUi.background(' in s
        static_helpers = 'import static com.cursedtech.client.screen.CursedUi.*;' in s \
            and 'panel(context,' in s and 'background(context,' in s
        assert qualified or static_helpers, name
    expected[name] = b'ClientUtil' if direct else b'CursedUi'

if not args.source_only:
    with zipfile.ZipFile(args.jar) as jar:
        assert b'cursedtech_gui_color' in jar.read('com/cursedtech/client/render/CursedGuiLayer.class')
        assert b'CursedGuiLayer' in jar.read('com/cursedtech/client/ClientUtil.class')
        for name, owner in expected.items():
            prefix = 'com/cursedtech/client/' + name
            entries = [prefix + '.class'] + [p for p in jar.namelist() if p.startswith(prefix + '$') and p.endswith('.class')]
            assert any(owner in jar.read(p) for p in entries), name
print(f'GUI_COMPAT_WIRING_OK: {len(files)} direct/shared consumers, depth-independent layer, texture flush, single winding')
