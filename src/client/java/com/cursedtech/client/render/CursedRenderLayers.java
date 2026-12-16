package com.cursedtech.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

/** Custom shader drawn through vanilla buffer/state management, not raw global OpenGL state. */
final class CursedRenderLayers extends RenderLayer {
    static final RenderLayer PLASMA = RenderLayer.of("cursedtech_plasma", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 1024, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(CursedRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer VOID = RenderLayer.of("cursedtech_void", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 65536, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(VoidRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer FIRE = RenderLayer.of("cursedtech_fire", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 4096, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(FireRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer SLASH = RenderLayer.of("cursedtech_slash", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 4096, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(SlashRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer SHRINE = RenderLayer.of("cursedtech_shrine", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 65536, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(ShrineRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer AWAKEN = RenderLayer.of("cursedtech_awaken", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 4096, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(AwakenRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer SHADOW = RenderLayer.of("cursedtech_shadow", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 8192, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(ShadowRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer IMPACT = RenderLayer.of("cursedtech_impact", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 8192, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(ImpactRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer BOND = RenderLayer.of("cursedtech_bond", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 8192, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(BondRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    static final RenderLayer SIMPLE_DOMAIN = RenderLayer.of("cursedtech_simple_domain", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.QUADS, 8192, false, true, MultiPhaseParameters.builder()
            .program(new ShaderProgram(SimpleDomainRenderEngine::program))
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    private CursedRenderLayers(String name, VertexFormat format, VertexFormat.DrawMode mode, int size,
                               boolean crumbling, boolean translucent, Runnable begin, Runnable end) {
        super(name, format, mode, size, crumbling, translucent, begin, end);
    }
}
