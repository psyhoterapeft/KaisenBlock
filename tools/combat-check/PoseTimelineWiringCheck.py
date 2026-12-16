"""Static entry-point and protocol wiring, plus exact bytes from a packaged JAR if passed."""
import argparse
from pathlib import Path
import zipfile

root = Path(__file__).resolve().parents[2]
src = root / 'src/main/java/com/cursedtech'
cli = root / 'src/client/java/com/cursedtech/client'
engine = (src / 'ability/TechniqueEngine.java').read_text(encoding="utf-8")
poses = (src / 'net/AnimationEngine.java').read_text(encoding="utf-8")
receiver = (cli / 'anim/PlayerAnims.java').read_text(encoding="utf-8")
layer = (cli / 'anim/ActionAnimationLayer.java').read_text(encoding="utf-8")
assert 'AnimationEngine.playPrepared(p, a.id(), preparation.lifecycle.releaseTick(), st.castRecovery)' in engine
dispatch = engine.split('if (preparation.cast.release.releasePrepared()) {', 1)[1].split('} else if (event',1)[0]
assert dispatch.index('preparation.release.run();') < dispatch.index('AnimationEngine.playRelease(')
assert 'AnimationEngine.playChargedRelease(p, a.id(), st.castRecovery, hold.maximumOutput)' in engine
assert 'AnimationEngine.interruptTechnique(p, preparation.cast.abilityId' in engine
assert 'AnimationEngine.stopTechnique(p, preparation.cast.abilityId)' in engine
assert 'PayloadTypeRegistry.playS2C().register(PoseAnimPayload.Choreography.ID, PoseAnimPayload.Choreography.CODEC)' in poses
assert 'ServerPlayNetworking.canSend(viewer, PoseAnimPayload.Choreography.ID)' in poses
assert 'AnimationRules.legacyClip(pose.name)' in poses
assert 'registerGlobalReceiver(PoseAnimPayload.Choreography.ID' in receiver and 'receivePose(p.pose())' in receiver
assert 'linkActionLayer(new ActionAnimationLayer(player), new LeftHandedHelperModifier(player))' in receiver
assert 'layer.addModifierLast(modifier);' in receiver
assert 'AnimationRules.renderClip(name)' in layer and 'AnimationRules.partialTick(delta)' in layer
assert 'AnimationRules.blendedView(' in layer and 'FirstPersonMode.isFirstPersonPass()' in layer
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--jar', type=Path)
args = parser.parse_args()
if args.jar:
    with zipfile.ZipFile(args.jar) as jar:
        base = root / "src/main/resources"
        for name in ('void_fast', 'ten_shadows', 'divergent_fist_max'):
            path = f'assets/cursedtech/player_animations/{name}.json'
            assert jar.read(path) == (base / path).read_bytes(), path
        assert jar.read('com/cursedtech/net/PoseAnimPayload$Choreography.class').startswith(b'\xca\xfe\xba\xbe')
print('PoseTimelineWiringCheck PASS server lifecycle / negotiated client cues / two camera paths'
      + (' / JAR' if args.jar else ''))
