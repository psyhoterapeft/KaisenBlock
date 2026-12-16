from pathlib import Path
import zipfile
base=Path('src/main/java/com/cursedtech/ability')
r=(base/'Characters.java').read_text(encoding='utf-8')
e=(base/'TechniqueEngine.java').read_text(encoding='utf-8')
y=(base/'YutaTechniques.java').read_text(encoding='utf-8')
m=(base/'MegumiTechniques.java').read_text(encoding='utf-8')
u=(base/'YujiTechniques.java').read_text(encoding='utf-8')
assert 'new Ability("divine_dogs", 36, 560, 4, MegumiTechniques::divineDogs, MEGUMI_MAXIMUM_TOTALITY_OUTPUT)' in r
assert 'new Ability("divergent_fist", 17, 38, 9, YujiTechniques::divergentFist, YUJI_MAXIMUM_FIST_OUTPUT)' in r
assert 'new Ability("rika_beam", 50, 240, FixedWindup.RIKA_BEAM.recoveryTicks(), YutaTechniques::beam, YUTA_MAXIMUM_RIKA_OUTPUT)' in r
assert r.count('new MaximumOutputSpec(')==7
assert e.index('caster.canStart(p,p.getServerWorld(),st)')<e.index('float reservedEnergy = creative ? 0 : cost')
assert 'hold.caster.canMaintain(p,hold.world,PlayerStates.get(p))' in e
assert 'refundHoldResources(hold)' in e and 'hold.resourcesCommitted = true' in e
assert 'beamPartner(p)!=null' in y and 'profile.knockback(),true' in y
assert 'TechniqueEngine.queueLineRelease(player,start,end,radius,damage,color,false' in y
totality=m[m.index('MAXIMUM_TOTALITY_CHARGER'):m.index('/** Nue:')]
assert 'dog.setKind(DivineDogEntity.TOTALITY)' in totality
assert totality.index('w.isSpaceEmpty')<totality.index('w.spawnEntity(dog)')<totality.index('old.dismiss()')
assert 'DomainManager.canMoveTo' in totality and '!e.isFromDomain()' in totality and 'return false;' in totality
fist=u[u.index('MAXIMUM_FIST_CHARGER'):u.index('public static boolean dash')]
assert 'Tech.meleeTarget(p,5)' in fist
assert fist.index('if(!Tech.punch(target,p,profile.first()))return true;')<fist.index('TechniqueEngine.afterRelease')
assert 'target.squaredDistanceTo(p)>12*12' in fist and 'Tech.isAlly(p,target)' in fist
assert fist.index('if(!Tech.hurt(target,p,profile.echo()))return;')<fist.index('DestructionEngine.sphere')
assert 'e==target||!Tech.hurt(e,p,profile.splash())' in fist
with zipfile.ZipFile('build/libs/cursedtech-1.0.0.jar') as jar:
 expected={
 'Characters':(b'YUTA_MAXIMUM_RIKA_OUTPUT',b'MEGUMI_MAXIMUM_TOTALITY_OUTPUT',b'YUJI_MAXIMUM_FIST_OUTPUT'),
 'MaximumCompanionProfiles':(b'beam',b'totality',b'fist'),
 'TechniqueEngine':(b'canStart',b'canMaintain',b'flushLines'),
 'ChargedCaster':(b'canStart',b'canMaintain'),
 'YutaTechniques':(b'MAXIMUM_RIKA_CHARGER',b'beamPartner'),
 'MegumiTechniques':(b'MAXIMUM_TOTALITY_CHARGER',),
 'YujiTechniques':(b'MAXIMUM_FIST_CHARGER',)
 }
 for cls,symbols in expected.items():
  data=jar.read('com/cursedtech/ability/'+cls+'.class')
  assert all(s in data for s in symbols),cls
print('MAXIMUM_COMPANION_WIRING_OK; 7 profiles and 7 production classes verified')
