from pathlib import Path
import json
import re

start = Path(__file__).resolve().parents[2] / "src"
main = start / "main/java/com/cursedtech"
client = start / "client/java/com/cursedtech/client"
def read(path):
    return path.read_text(encoding="utf-8-sig")

characters = read(main / "ability/Characters.java")
roster = set(re.findall(r'new Ability\("([a-z_]+)"', characters))
assert "TenShadows.slot()" in characters, "registry no longer contains Ten Shadows"
roster.update(("ten_shadows", "void_fast"))
plan = read(main / "vfx/TechniqueTimeline.java")
planned = set(re.findall(r'^        [A-Z_]+\("([a-z_:]+)"', plan, re.M))
const = re.findall(r'\b[A-Z_]+\("([a-z_]+)"', read(main / "ability/ShadowKind.java"))
actual = roster | {"ten_shadows:" + x for x in const}
assert actual == planned and len(const) == 7, (actual - planned, planned - actual)
shadows = read(main / "ability/TenShadows.java")
assert 'TechniqueVisuals.releaseShadow(p, form.id)' in shadows
engine = read(main / "ability/TechniqueEngine.java")
for marker in ('TechniqueVisuals.prepare', 'TechniqueVisuals.charge', 'TechniqueVisuals.release',
               'TechniqueVisuals.contact', 'endHoldVisual(hold)', 'preparation.visualId',
               'a.id().equals("void_domain") && p.isSneaking()'):
    assert marker in engine
assert engine.index('accept(cast, st, def);') < engine.index('preparation.visualId = TechniqueVisuals.prepare(')
assert 'if (preparation.cast.release.releasePrepared()) {\n                showRelease' in engine
effects = read(client / "fx/FxManager.java")
for call in ('receive(p)', 'tick()', 'clear()', 'remove(id)', 'draw(dark(imm)'):
    assert 'TimelineOverlays.' + call in effects
# A lone TECHNIQUE_PHASE is stored in TimelineOverlays, not EFFECTS. It must pass the
# idle guard, draw once after domains, and flush to the main target before any HDR crop.
render = effects.split('public static void render(WorldRenderContext ctx)', 1)[1].split('public static void renderWarnings', 1)[0]
assert 'if (overlaysOnly && TimelineOverlays.size() == 0) return;' in render, "isolated phase skipped by idle guard"
assert render.count('TimelineOverlays.draw(') == 1, "duplicate phase pass"
before_hdr = render.split('BloomRenderer.capture(', 1)[0]
steps = ('if (domains) drawDomains(', 'if (TimelineOverlays.size() > 0)', 'ms.push();',
         'ms.translate(-cam.x, -cam.y, -cam.z);', 'TimelineOverlays.draw(dark(imm)',
         'imm.draw(FxLayers.SHADE);', 'finally {', 'ms.pop();', 'if (overlaysOnly) return;')
for step in steps:
    assert step in before_hdr, f"overlay route missing or out of order before HDR: {step}"
    before_hdr = before_hdr.split(step, 1)[1]
assert 'e.duration + p.dy() == com.cursedtech.domain.BriefVoidRules.ACTIVE_TICKS' in effects
sukuna = read(main / "ability/SukunaTechniques.java")
assert 'FurnaceRules.Primer.DISMANTLE' in sukuna and 'FurnaceRules.Primer.CLEAVE' in sukuna
assert sukuna.index('w.getEntity(arrow.getUuid()) != arrow') < sukuna.index('st.furnace.consume(now, lease)')
assert 'st.furnace.clear()' not in sukuna
assert 'furnace.clear();' in read(main / "state/PlayerState.java")
projectile = read(main / "entity/TechniqueProjectileEntity.java")
assert 'FurnaceRules.shrineBonus' in projectile and 'float radius = 9.25f' in projectile
domain = read(main / "domain/DomainManager.java")
assert 'd.brief && d.world.getTime() == d.openedAt' in domain and 'tickBriefVoid' in domain
assert re.search(r'SHRINE\("shrine", [^,]+, 28,', domain)
for lang in ("en_us", "ru_ru"):
    values = json.loads(read(start / "main/resources/assets/cursedtech/lang" / f"{lang}.json"))
    for key in ('ability.cursedtech.void_fast', 'ability.cursedtech.void_domain.desc',
                'ability.cursedtech.fuga.desc','msg.cursedtech.fuga_ready','msg.cursedtech.fuga_primers'):
        assert values[key].strip()
print(f"TechniquePhaseWiringCheck PASS: {len(roster)} actual slots/variants and {len(const)} delegated summon forms")
