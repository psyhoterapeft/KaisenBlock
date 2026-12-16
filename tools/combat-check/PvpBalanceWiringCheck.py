import argparse
from pathlib import Path
import zipfile,json,re
base=Path('src/main/java/com/cursedtech')
client=Path('src/client/java/com/cursedtech/client')
def read(p):return p.read_text(encoding='utf-8-sig')
bal=read(base/'combat/PvpBalance.java')
registry=read(base/'ability/Characters.java')
ids=re.findall(r'new Ability\("([^"]+)"',registry)
assert len(set(ids))==len(ids)==23 and all('"'+i+'"' in bal for i in ids)
assert registry.count('TenShadows.slot()')==1
shadows=read(base/'ability/ShadowKind.java')
forms=re.findall(r'^\s*[A-Z_]+\("([a-z_]+)",\s*(\d+),\s*(\d+),\s*(\d+),',shadows,re.M)
assert [i for i,*_ in forms]==['toad','rabbit_escape','max_elephant','great_serpent','round_deer','piercing_ox','mahoraga']
assert all(0<int(cost)<=175 and 0<int(recovery)<=int(cooldown) for _,cost,cooldown,recovery in forms)
assert 'default -> old;' in bal # Non-overridden summon cooldowns are their declared values.
assert 'PvpBalance.cooldown(id,cooldown)' in read(base/'ability/Ability.java')
assert 'PvpBalance.maximumCooldown(cooldown)' in read(base/'ability/MaximumOutputSpec.java')
engine=read(base/'ability/TechniqueEngine.java')
assert 'st.cooldowns[index] = a.cooldown();' in engine
assert 'int baseCooldown = hold.cooldownTicks;' in engine
assert 'Math.max(12,timing.recoveryTicks())' in engine
assert 'cast.recoveryTicks < timing.recoveryTicks()' in engine
states=read(base/'state/PlayerStates.java')
assert states.count('PvpHealth.apply(')>=4
assert 'if(!alive){get(newPlayer).pvpDamage.clear();newPlayer.setHealth(newPlayer.getMaxHealth());}' in states
assert 'if (prev != null) {' in states and 'if (prev == null) {' in states
health=read(base/'combat/PvpHealth.java')
assert 'addPersistentModifier' in health and 'fraction*p.getMaxHealth()' in health
combat=read(base/'combat/CombatSystem.java')
assert 'if(!(target instanceof ServerPlayerEntity player))return amount;' in combat
assert 'pvpDamage.remaining' in combat and 'pvpDamage.record' in combat
assert 'pvpAmount(living,amount,2)' in combat and 'MOD_EXPLOSION.set(previousExplosion)' in combat
domain=read(base/'domain/DomainManager.java')
assert 'opsIgnoreBarrier' not in domain and 'hasPermissionLevel' not in domain and 'p.isCreative()' not in domain
domain_engine=read(base/'domain/DomainEngine.java')
assert 'DomainPlayerRules.permitsTeleport' in domain and 'DomainPlayerRules.permitsDestination' in domain
assert 'e instanceof ServerPlayerEntity && d.effects && d.type.hasBarrier && d.type == Type.VOID' in domain
assert 'DomainEngine.sureHitApplies(d, e)' in domain and 'sureHit(d, e) == SureHit.APPLIES' in domain_engine
assert 'other.contains(e)) return SureHit.CONTESTED' in domain_engine
assert 'counteredBySimpleDomain(e) ? SureHit.COUNTERED : SureHit.APPLIES' in domain_engine
assert 'CombatActions.simpleDomainProtects(player)' in domain_engine
assert 'p.squaredDistanceTo(anchor)' in domain and 'e.squaredDistanceTo(anchor)' in domain
assert 'MOVEMENT_SENT' in domain and 'new DomainStatePayload(list, exempt(p),locked)' in domain
tele=read(base/'mixin/ServerPlayerEntityMixin.java')
assert tele.count('@Inject(')==3 and 'DomainManager.allowTeleport' in tele
movement=read(base/'mixin/ServerPlayNetworkHandlerMixin.java')
assert 'onPlayerMove' in movement and 'onVehicleMove' in movement and movement.count('enforcePlayerPosition')==2
clientDomain=read(client/'ClientDomains.java')
assert 'if(movementLocked)return Vec3d.ZERO;' in clientDomain and 'player.isCreative()' not in clientDomain and 'player.isSpectator()' not in clientDomain
hud=read(client/'mixin/InGameHudMixin.java')
assert 'renderHealthBar' in hud and 'renderStatusBars' in hud and 'ordinal=2' in hud and 'ci.cancel()' in hud and 'HealthBar.draw' in hud
assert 'opponent' in read(client/'CursedHud.java') and 'HealthBar.draw' in read(client/'CursedHud.java')
parser=argparse.ArgumentParser()
parser.add_argument('--jar',type=Path,default=Path('build/libs/cursedtech-1.0.0.jar'))
args=parser.parse_args()
with zipfile.ZipFile(args.jar) as jar:
 expected={
 'combat/PvpBalance':(b'cooldown',b'damage',b'maximumCooldown'),
 'combat/PvpBalance$DamageWindow':(b'record',b'remaining'),
 'combat/PvpHealth':(b'pvp_health',),
 'combat/CombatSystem':(b'pvpAmount',b'MOD_EXPLOSION'),
 'ability/Ability':(b'PvpBalance',),
 'ability/MaximumOutputSpec':(b'PvpBalance',),
 'ability/TechniqueEngine':(b'cooldown',),
 'state/PlayerStates':(b'PvpHealth',b'pvpDamage'),
 'domain/DomainPlayerRules':(b'immobilizes',b'permitsTeleport'),
 'domain/DomainManager':(b'enforcePlayerPosition',b'allowTeleport',b'MOVEMENT_SENT'),
 'net/DomainStatePayload':(b'movementLocked',),
 'mixin/ServerPlayerEntityMixin':(b'allowTeleport',),
 'mixin/ServerPlayNetworkHandlerMixin':(b'enforcePlayerPosition',),
 'client/ClientDomains':(b'movementLocked',),
 'client/HealthBar':(b'draw',),
 'client/mixin/InGameHudMixin':(b'HealthBar',),
 'client/CursedHud':(b'HealthBar',)
 }
 for cls,syms in expected.items():
  data=jar.read('com/cursedtech/'+cls+'.class')
  assert all(s in data for s in syms),cls
 manifests=[json.loads(jar.read(n)) for n in jar.namelist() if n.endswith('mixins.json')]
 assert any('ServerPlayerEntityMixin' in m.get('mixins',[]) for m in manifests)
 assert any('InGameHudMixin' in m.get('client',[]) for m in manifests)
print('PVP_BALANCE_WIRING_OK: 23 fixed slots and 1 slot with 7 forms, 17 classes, both mixin manifests')
