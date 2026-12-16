import argparse
from pathlib import Path
import zipfile
base=Path('src/main/java/com/cursedtech')
state=(base/'state/PlayerState.java').read_text(encoding='utf-8')
states=(base/'state/PlayerStates.java').read_text(encoding='utf-8')
engine=(base/'ability/TechniqueEngine.java').read_text(encoding='utf-8')
combat=(base/'combat/CombatSystem.java').read_text(encoding='utf-8')
assert 'def != null && !st.energyInitialized' in states and 'def != null && st.energy <= 0' not in states
assert 'energyInitialized=true;energyRhythm.reset(energy);' in state
invalidate=state.split('public void invalidateCast()',1)[1].split('public void reset(',1)[0]
assert invalidate.index('techniqueCombo=null;')<invalidate.index('castEpoch++')
assert 'st.energyRhythm.observe(st.energy)' in states and 'st.energyRhythm.snapshot(st.energy)' in states
assert 'st.energyRhythm.multiplier(st.guardTicks>0,st.castRecovery>0,st.lock>0)' in states
assert 'p.isAlive() && !p.isSpectator()' in states
assert 'cast.comboRecorded' in engine and 'st.castEpoch!=cast.epoch' in engine and 'target.getUuid()' in engine
assert engine.index('cast.comboRecorded=true')<engine.index('TechniqueComboRules.hit')
assert 'Math.min(def.maxEnergy(),st.energy+step.bonus().energy())' in engine
assert 'applied&&before>target.getHealth()&&kind!=Kind.DOMAIN' in combat
assert 'TechniqueEngine.onConfirmedHit(player,target)' in combat
parser=argparse.ArgumentParser()
parser.add_argument('--jar',type=Path,default=Path('build/libs/cursedtech-1.0.0.jar'))
args=parser.parse_args()
with zipfile.ZipFile(args.jar) as jar:
 expected={'combat/EnergyRhythm':(b'regenerate',b'multiplier'), 'combat/TechniqueComboRules':(b'hit',b'pair'), 'state/PlayerState':(b'energyInitialized',b'techniqueCombo'), 'state/PlayerStates':(b'energyRhythm',b'energyInitialized'), 'ability/TechniqueEngine':(b'onConfirmedHit',b'techniqueCombo'), 'combat/CombatSystem':(b'onConfirmedHit',)}
 for cls,syms in expected.items():
  data=jar.read('com/cursedtech/'+cls+'.class')
  assert all(s in data for s in syms),cls
print('ENERGY_COMBO_WIRING_OK')
