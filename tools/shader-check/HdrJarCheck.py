"""Audit the assembled HDR build and the actual shrine asset without running Minecraft."""
from pathlib import Path
import hashlib
import json
import zipfile

root = Path(__file__).resolve().parents[2]
jar_path = root / "build/libs/cursedtech-1.0.0.jar"
resources = root / "src/client/resources"
asset = "assets/cursedtech/models/domain/malevolent_shrine.glb"
expected = {
    "com/cursedtech/client/render/BloomPass.class": (b"beginHdr", b"restoreColor", b"copyHdrBack", b"abort", b"hdrActive"),
    "com/cursedtech/client/render/BloomRenderer.class": (b"BloomPass", b"capture", b"abort", b"emission", b"prepareFrame", b"release"),
    "com/cursedtech/client/fx/FxManager.class": (b"BloomRenderer", b"composite", b"abort", b"collectLights", b"deferProjectile", b"drawVisual", b"addSmoke", b"SMOKE", b"collectParticles", b"GpuParticleRenderer", b"clearProjectiles", b"RenderBudget", b"prepareFrame"),
    "com/cursedtech/client/render/WorldLightPass.class": (b"InverseViewProjection", b"Lights[0]", b"Warps[0]", b"WarpCount", b"Volumes[0]", b"VolumeCount", b"glScissor", b"RenderRegion"),
    "com/cursedtech/client/render/WorldLightRenderer.class": (b"WorldLightPass", b"collectLights", b"distortion active", b"volumetric effects active", b"RenderRegion", b"RenderDiagnostics"),
    "com/cursedtech/client/render/TechniqueProjectileRenderer.class": (b"deferProjectile", b"drawVisual"),
    "com/cursedtech/client/render/GpuParticlePass.class": (b"glDrawArraysInstanced", b"Emission", b"MAX_PARTICLES"),
    "com/cursedtech/client/render/GpuParticleRenderer.class": (b"GpuParticlePass", b"collectParticles", b"GPU particles active"),
    "com/cursedtech/client/render/RenderRegion.class": (b"pixels", b"Rect"),
    "com/cursedtech/client/render/GpuTimer.class": (b"glBeginQuery", b"glGetQueryObjectui64"),
    "com/cursedtech/client/render/RenderDiagnostics.class": (b"GPU", b"Render diagnostics", b"p95", b"sampleId", b"RenderBudget$Window"),
    "com/cursedtech/client/render/RenderBudget.class": (b"lod", b"particleCount"),
    "com/cursedtech/client/render/RenderBudget$Slots.class": (b"offer", b"improve", b"begin"),
    "com/cursedtech/client/render/RenderBudget$Window.class": (b"record", b"p95", b"clear"),
    "com/cursedtech/client/render/GpuParticleRenderer$Collector.class": (b"RenderBudget$Slots", b"particleCount"),
    "com/cursedtech/client/render/WorldLightRenderer$Collector.class": (b"RenderBudget$Slots", b"improve", b"projectionData"),
    "com/cursedtech/client/CursedTechClient.class": (b"AFTER_TRANSLUCENT", b"WorldLightRenderer", b"RENDER_DIAGNOSTICS"),
}
with zipfile.ZipFile(jar_path) as jar:
    assert jar.testzip() is None, "CRC failure"
    names = set(jar.namelist())
    assert len(names) == len(jar.namelist()), "duplicate JAR entries"
    for entry, symbols in expected.items():
        data = jar.read(entry)
        for symbol in symbols:
            assert symbol in data, (entry, symbol)
    assert jar.read(asset) == (resources / asset).read_bytes(), "shrine GLB differs"
    shader_root = resources / "assets/cursedtech/shaders"
    shaders = sorted(p for p in shader_root.rglob("*") if p.is_file())
    for source in shaders:
        entry = source.relative_to(resources).as_posix()
        assert jar.read(entry) == source.read_bytes(), entry
    assert b"BloomMode == 2" in jar.read("assets/cursedtech/shaders/post/cursedtech_bloom.fsh")
    for profile in ("purple", "fire", "slash"):
        prefix = "assets/cursedtech/shaders/core/cursedtech_" + profile
        assert b"HdrEmission" in jar.read(prefix + ".fsh")
        assert any(u["name"] == "HdrEmission" for u in json.loads(jar.read(prefix + ".json"))["uniforms"])
    assert b"volumeScene" in jar.read("assets/cursedtech/shaders/post/cursedtech_world_light.fsh")
    assert b"gl_InstanceID" in jar.read("assets/cursedtech/shaders/post/cursedtech_particles.vsh")
    for lang in ("ru_ru", "en_us"):
        assert "key.cursedtech.render_diagnostics" in json.loads(jar.read(f"assets/cursedtech/lang/{lang}.json"))
    meta = json.loads(jar.read("fabric.mod.json"))
    assert meta["id"] == "cursedtech"
    print("CRC_OK", len(names), "unique entries")
    print("HDR_CLASSES_OK", len(expected), "SHADERS_IDENTICAL", len(shaders))
    print("SHRINE_IDENTICAL", len(jar.read(asset)), hashlib.sha256(jar.read(asset)).hexdigest())
print("JAR_OK", jar_path.stat().st_size, hashlib.sha256(jar_path.read_bytes()).hexdigest())
