from pathlib import Path
import zipfile
base=Path('src/main/java/com/cursedtech')
engine=(base/'combat/TechniqueClashEngine.java').read_text(encoding='utf-8')
scheduler=(base/'Scheduler.java').read_text(encoding='utf-8')
cast=(base/'ability/TechniqueEngine.java').read_text(encoding='utf-8')
yuta=(base/'ability/YutaTechniques.java').read_text(encoding='utf-8')
sukuna=(base/'ability/SukunaTechniques.java').read_text(encoding='utf-8')
flush=engine[engine.index('public static void flushLines()'):engine.index('private TechniqueClashEngine()')]
assert flush.index('LINES.clear()')<flush.index('batch.removeIf')<flush.index('LineClashRules.match')<flush.index('finish.accept')
assert 'a.world!=b.world' in flush and 'a.piercesBlocks==b.piercesBlocks' in flush and 'hostileOwners' in flush and 'isTeammate' in flush
assert 'DomainManager.blockProjectile' in flush and 'RaycastContext' in flush
assert 'findProjectile' in flush and 'if(results[i]!=null)continue;' in flush
assert flush.count('playClash(')==1
assert 't.action.run()' in scheduler and 'TechniqueClashEngine.flushLines()' not in scheduler
assert cast.index('tickHolds();')<cast.index('TechniqueClashEngine.flushLines()')
assert (base/'CursedTech.java').read_text(encoding='utf-8').index('Scheduler.init()')<(base/'CursedTech.java').read_text(encoding='utf-8').index('TechniqueEngine.init()')
assert 'TechniqueClashEngine.clearLines()' in scheduler and 'TechniqueClashEngine.clearLines()' in cast
assert 'requireReleased(p);\n        Cast cast=CURRENT.get();' in cast and 'cast::valid' in cast and 'finish.accept(clash)' in cast
assert 'TechniqueEngine.queueLineRelease(player,start,end,radius,damage,color,false' in yuta
assert 'else finishTrace(player,world,start,dir,end,barrierEnd,radius,damage,color,knockback,false,null)' in yuta
assert 'TechniqueEngine.queueLineRelease(p,a,a.add(dir.multiply(reach)),radius,damage,CRIMSON,true' in sukuna
for source in (yuta,sukuna):
 assert 'TechniqueClashRules.linePower(' in source and 'TechniqueClashRules.lineTerrainEnd(' in source
 assert 'stoppedAtClash' in source and 'DomainManager.blockProjectile' in source
assert 'TechniqueEngine.afterRelease(p, 1 + i' in sukuna
with zipfile.ZipFile('build/libs/cursedtech-1.0.0.jar') as jar:
 expected={
  'com/cursedtech/combat/LineClashRules.class':(b'contact',b'match',b'resolvePair'),
  'com/cursedtech/combat/TechniqueClashEngine.class':(b'flushLines',b'findProjectile',b'LineClashRules',b'clearLines'),
  'com/cursedtech/combat/TechniqueClashEngine$LineRelease.class':(b'valid',b'finish'),
  'com/cursedtech/ability/TechniqueEngine.class':(b'queueLineRelease',b'enqueueLine',b'clearLines',b'flushLines'),
  'com/cursedtech/ability/YutaTechniques.class':(b'queueLineRelease',b'finishTrace'),
  'com/cursedtech/ability/SukunaTechniques.class':(b'queueLineRelease',b'finishWorldSlash'),
  'com/cursedtech/Scheduler.class':(b'clearLines',)
 }
 for path,syms in expected.items():
  data=jar.read(path)
  assert all(s in data for s in syms),(path,syms)
print('LINE_CLASH_WIRING_OK; 7 production classes verified')
