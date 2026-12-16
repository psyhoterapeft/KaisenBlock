import argparse
from pathlib import Path
import zipfile,json
base=Path('src/main/java/com/cursedtech')
client=Path('src/client/java/com/cursedtech/client')
def r(p):return p.read_text(encoding='utf-8-sig')
manager=r(base/'domain/DomainManager.java')
engine=r(base/'domain/DomainEngine.java')
balance=r(base/'domain/DomainBalance.java')
clash=r(base/'domain/DomainClashRules.java')
barrier=r(base/'domain/DomainBarrierRules.java')
payload=r(base/'net/DomainStatePayload.java')
client_domains=r(client/'ClientDomains.java')
hud=r(client/'CursedHud.java')
scenes=r(client/'fx/DomainScenes.java')
combat=r(base/'combat/CombatActions.java')
combat_system=r(base/'combat/CombatSystem.java')
projectile=r(base/'entity/TechniqueProjectileEntity.java')
clash_engine=r(base/'combat/TechniqueClashEngine.java')
sukuna=r(base/'ability/SukunaTechniques.java')
yuta=r(base/'ability/YutaTechniques.java')
rika=r(base/'entity/RikaEntity.java')
player_rules=r(base/'domain/DomainPlayerRules.java')
assert 'SHRINE("shrine", 0xC0101E, 28, 240, Formatting.DARK_RED, Form.OPEN)' in manager
assert all(x in manager for x in ['VOID("void"', 'GARDEN("garden"', 'SWORDS("swords"'])
activate=manager.split('private static Domain activate(Domain d)',1)[1].split('ACTIVE.add(d);',1)[0]
assert 'if (type.hasBarrier) {' in activate and 'd.trapped.add(owner.getUuid())' in activate
assert 'if(player.isAlive()&&d.reaches(player.getPos()))d.trapped.add(player.getUuid())' in activate
assert 'if (!d.type.hasBarrier) return false;' in manager
assert 'if (d.world != w || !d.type.hasBarrier) continue;' in manager
assert 'd.type.hasBarrier, d.remaining(), d.duration' in manager
assert 'd.age >= d.duration' in manager
assert 'brief ? BriefVoidRules.ACTIVE_TICKS : type.duration' in manager
assert 'if (d.effects && type == Type.VOID)' in manager
assert 'Formatting.AQUA, Form.CLOSED)' in manager
assert 'if (!d.type.hasBarrier) return false;' in manager
assert 'DomainEngine.crossing(eye, end, d.center, d.radius())' in manager
assert 'hitBarrier(nearest, impact, dmg, p, spear, fromInside)' in manager
assert 'hitBarrier(nearest, at, power * 1.5f, shooter, false, fromInside)' in manager
assert 'DomainBarrierRules.canDamage' in manager
assert 'attacker == d.ownerRef' in manager and 'Tech.isAlly(d.ownerRef, attacker)' in manager
assert 'DomainBalance.CLASH_INTERVAL_TICKS' in manager
assert 'if (d.type.hasBarrier) {' in manager and 'OPEN Shrine applies sure-hit' in manager
assert 'DomainEngine.sureHit(d, e)' in manager and 'case COUNTERED ->' in manager
assert 'DomainEngine.sureHitApplies(d, e)' in manager
assert 'ServerEntityEvents.ENTITY_LOAD.register(DomainManager::captureNewArrival)' in manager
assert 'd.type != Type.SHRINE || pulse' in manager
assert 'Fx.DOMAIN_PULSE' in manager and 'fieldPulse(vertices, matrix, scene, bright)' in scenes
assert 'scene.kind != SHRINE && scene.collapse >= 0' in scenes
assert 'DomainStatePayload.Entry(d.fxId' in manager
assert 'public boolean contains(Entity e)' in manager
assert 'd.type.hasBarrier ? d.isTrapped(p) : d.contains(p)' in manager
assert 'public static boolean isInvolved(PlayerEntity p)' in manager and 'd.type.hasBarrier ? d.isTrapped(p) : d.contains(p)' in manager
assert 'if (!d.contains(e)' in engine
assert 'counteredBySimpleDomain(LivingEntity e)' in engine and 'sureHitApplies' in engine
assert 'other != d && clash(d, other) && other.contains(e)' in engine
assert 'd.type.hasBarrier && d.world == a.getWorld()' in engine
assert 'DomainClashRules.overlapFraction' in engine
assert 'DomainClashRules.barrierPressure' in engine
assert 'CLASH_INTERVAL_TICKS=10' in balance and 'CLASH_STEP_SCALE=.5f' in balance
assert 'CLASH_STEP_MAX_LOSS=MAX_CLASH_LOSS*CLASH_STEP_SCALE' in balance
assert 'CLASH_STEP_MAX_LOSS' in engine
assert 'OPEN_CLASH_MULTIPLIER=1.15f' in balance
assert 'public static boolean blocksSegment' in barrier and 'public static boolean canDamage' in barrier
assert 'DomainBarrierRules.canDamage' in manager
assert 'DomainBarrierRules.blocksSegment' in manager and 'DomainBarrierRules.blocksSegment' in engine
assert 'simpleDomainProtects(boolean active' in player_rules
assert 'DomainPlayerRules.simpleDomainProtects' in combat
# All damage/LOS paths must respect CLOSED barriers, while OPEN Shrine is skipped by the shared barrier API.
assert 'DomainManager.blockProjectile(world, center, target.getPos(), owner, 0f)' in combat_system
assert 'DomainManager.blockProjectile(sw, pos, next, getOwner(), power)' in projectile
assert 'DomainManager.blockProjectile(a.world,pa,pb,a.owner,0f)' in clash_engine
assert 'DomainManager.blockProjectile(w, previous, next, p, 0f)' in sukuna
assert 'DomainManager.blockProjectile(world, end, next, player, beam ? 0f : damage)' in yuta
assert 'com.cursedtech.domain.DomainEngine.separates(owner,target)' in rika
assert 'boolean barrier, int remaining, int duration' in payload
assert 'buf.writeVarInt(domains.size())' in payload and 'old.hp(),barrier,remaining,duration' in payload
assert 'if (!d.barrier()) continue;' in client_domains
assert 'if (!best.barrier())' in hud and 'ClientDomains.remaining(best)' in hud
keys = hud.split('String[] DOMAIN_KEYS',1)[1].split(';',1)[0]
assert all('"'+key+'"' in keys for key in ('void', 'shrine', 'garden', 'swords', 'coffin'))
for val in ('best', 'rival', 'trap'):
 assert 'clamp('+val+'.type(), 0, 4)' in hud or 'clamp('+val+'.type(), 0, DOMAIN_KEYS.length - 1)' in hud
assert 'Formatting.DARK_PURPLE, Form.INCOMPLETE)' in manager and 'if (!d.type.form.sureHit || !d.ownerValid()) return SureHit.EXCLUDED;' in engine
assert 'if (scene.kind == GARDEN) return;' in scenes
assert 'if (scene.kind == SHRINE) return;' in scenes and 'openBoundary(vertices, matrix, scene' in scenes
for lang in ['en_us','ru_ru']:
 data=json.loads(Path(f'src/main/resources/assets/cursedtech/lang/{lang}.json').read_text(encoding='utf-8'))
 assert data['hud.cursedtech.domain_open'] and data['domain.cursedtech.coffin']
parser=argparse.ArgumentParser()
parser.add_argument('--jar',type=Path,default=Path('build/libs/cursedtech-1.0.0.jar'))
args=parser.parse_args()
with zipfile.ZipFile(args.jar) as jar:
 expected={'domain/DomainClashRules':(b'overlapFraction',b'barrierPressure'),
 'domain/DomainBarrierRules':(b'blocksSegment',b'canDamage'),
 'domain/DomainBalance':(b'CLASH_INTERVAL_TICKS',b'OPEN_CLASH_MULTIPLIER',b'CLASH_STEP_MAX_LOSS'),
 'domain/DomainEngine':(b'overlapFraction',b'barrierPressure',b'sureHitCandidate',b'counteredBySimpleDomain'),
 'domain/DomainManager':(b'hasBarrier',b'contains',b'remaining',b'captureNewArrival',b'considerTarget'),
 'domain/DomainPlayerRules':(b'simpleDomainProtects',b'immobilizes'),
 'net/DomainStatePayload':(b'barrier',b'remaining',b'duration'),
 'combat/CombatActions':(b'simpleDomainProtects',)}
 for cls,need in expected.items():
  b=jar.read('com/cursedtech/'+cls+'.class')
  assert all(s in b for s in need),cls
print('DOMAIN_ENGINE2_WIRING_OK: 8 server classes + client source + six technique/LOS paths')
