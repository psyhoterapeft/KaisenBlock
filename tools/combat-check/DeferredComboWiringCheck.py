import argparse
from pathlib import Path
import zipfile
base=Path('src/main/java/com/cursedtech')
def read(name):return (base/name).read_text(encoding='utf-8')
engine=read('ability/TechniqueEngine.java')
combat=read('combat/CombatSystem.java')
assert 'captureCombo(Entity owner,String expectedAbility,int lifetime)' in engine
assert 'cast.player!=p||!cast.release.released()' in engine
assert 'cast.valid()' in engine and 'getPlayer(p.getUuid())!=p' in engine
assert 'DeferredComboRules.valid(start,cast.world.getTime(),lifetime,cast.epoch,PlayerStates.get(p).castEpoch)' in engine
on_contact=engine.split('public static void onConfirmedHit(',1)[1].split('private static void showContact(',1)[0]
deferred=engine.split('captureCombo(Entity owner,',1)[1].split('private static void recordConfirmedHit(',1)[0]
assert on_contact.index('var cast = CURRENT.get();')<on_contact.index('recordConfirmedHit(cast,p,target)')
assert deferred.index('Cast cast=CURRENT.get();')<deferred.index('recordConfirmedHit(cast,p,target)')
assert engine.count('cast.comboRecorded=true')==1 and 'cast.comboRecorded||' in engine
assert 'p.isTeammate(target)' in engine
assert 'applied&&before>target.getHealth()&&kind!=Kind.DOMAIN' in combat
assert 'if(attacker instanceof DeferredComboSource deferred)deferred.confirmedComboHit(target)' in combat
assert 'else if(cause instanceof ServerPlayerEntity player)TechniqueEngine.onConfirmedHit(player,target)' in combat
projectile=read('entity/TechniqueProjectileEntity.java')
assert 'captureCombo(owner,null,com.cursedtech.combat.DeferredComboRules.PROJECTILE_TICKS)' in projectile
dog=read('entity/DivineDogEntity.java')
assert 'if(before>t.getHealth())confirmedComboHit(t)' in dog
assert 'if(contact!=null&&!isFromDomain())contact.accept(target)' in dog
nue=read('entity/NueEntity.java')
# Lightning may confirm a deferred combo only after accepted hit and real HP loss.
nue_compact = ''.join(nue.split())
assert 'if(!Tech.hurt(t,m,7f))return;if(before>t.getHealth())confirmedComboHit(t);' in nue_compact
megumi=read('ability/MegumiTechniques.java')
assert 'var comboContact=fromDomain?null:TechniqueEngine.captureCombo' in megumi
assert 'dog.setComboContact(comboContact)' in megumi
assert megumi.count('captureCombo(p,"divine_dogs"')==2
assert 'nue.setComboContact(TechniqueEngine.captureCombo(p,"nue"' in megumi
for s in (projectile,dog,nue):
 assert 'comboContact=null;' in s
 assert 'implements' in s and 'DeferredComboSource' in s
parser=argparse.ArgumentParser()
parser.add_argument('--jar',type=Path,default=Path('build/libs/cursedtech-1.0.0.jar'))
args=parser.parse_args()
with zipfile.ZipFile(args.jar) as jar:
 expected={'combat/DeferredComboSource':(b'confirmedComboHit',),
 'combat/DeferredComboRules':(b'valid',),
 'combat/TechniqueComboRules':(b'blue:red',b'divine_dogs:nue'),
 'ability/TechniqueEngine':(b'captureCombo',b'recordConfirmedHit',b'DeferredComboRules'),
 'combat/CombatSystem':(b'confirmedComboHit',b'DeferredComboSource'),
 'entity/TechniqueProjectileEntity':(b'captureCombo',b'confirmedComboHit'),
 'entity/DivineDogEntity':(b'confirmedComboHit',b'setComboContact'),
 'entity/NueEntity':(b'confirmedComboHit',b'setComboContact'),
 'ability/MegumiTechniques':(b'captureCombo',b'setComboContact')}
 for cls,syms in expected.items():
  data=jar.read('com/cursedtech/'+cls+'.class')
  assert all(s in data for s in syms),cls
print('DEFERRED_COMBO_WIRING_OK: 9 production classes')
