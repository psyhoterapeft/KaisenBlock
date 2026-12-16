package com.cursedtech.client.fx;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

/**
 * Render layers for procedural effects, built from vanilla shader programs only (no custom shaders).
 * Atmosphere and glow do not write depth. Domain scenery and shells use opaque passes.
 */
public final class FxLayers extends RenderLayer {
    /** Additive glow (lightning program). */
    public static final RenderLayer GLOW = RenderLayer.of("cursedtech_glow", VertexFormats.POSITION_COLOR,
        VertexFormat.DrawMode.QUADS, 1536, false, true,
        RenderLayer.MultiPhaseParameters.builder()
            .program(LIGHTNING_PROGRAM)
            .writeMaskState(COLOR_MASK)
            .transparency(LIGHTNING_TRANSPARENCY)
            .target(WEATHER_TARGET)
            .build(false));

    /** Alpha-blended darkness for domain interiors, ink and black flash. */
    public static final RenderLayer SHADE = RenderLayer.of("cursedtech_shade", VertexFormats.POSITION_COLOR,
        VertexFormat.DrawMode.QUADS, 1536, false, true,
        RenderLayer.MultiPhaseParameters.builder()
            .program(COLOR_PROGRAM)
            .writeMaskState(COLOR_MASK)
            .transparency(TRANSLUCENT_TRANSPARENCY)
            .cull(DISABLE_CULLING)
            .build(false));

    static final RenderLayer DOMAIN_SHELL = RenderLayer.of("cursedtech_domain_shell", VertexFormats.POSITION_COLOR,
        VertexFormat.DrawMode.QUADS, 65536, false, false,
        RenderLayer.MultiPhaseParameters.builder()
            .program(COLOR_PROGRAM)
            .transparency(NO_TRANSPARENCY)
            .depthTest(LEQUAL_DEPTH_TEST)
            .writeMaskState(ALL_MASK)
            .cull(DISABLE_CULLING)
            .build(false));

    static final RenderLayer SHRINE_MODEL = RenderLayer.of("cursedtech_shrine_model", VertexFormats.POSITION_TEXTURE_COLOR,
        VertexFormat.DrawMode.TRIANGLES, 65536, false, false, RenderLayer.MultiPhaseParameters.builder()
            .program(new ShaderProgram(net.minecraft.client.render.GameRenderer::getPositionTexColorProgram))
            .texture(new Texture(Identifier.of("cursedtech", "textures/effect/shrine_surfaces.png"), true, false))
            .depthTest(LEQUAL_DEPTH_TEST).writeMaskState(ALL_MASK).cull(DISABLE_CULLING).build(false));

    static final RenderLayer DOMAIN_SOLID = RenderLayer.of("cursedtech_domain_solid", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT,
        VertexFormat.DrawMode.QUADS, 65536, false, false,
        RenderLayer.MultiPhaseParameters.builder()
            .program(POSITION_COLOR_TEXTURE_LIGHTMAP_PROGRAM)
            .texture(new Texture(Identifier.of("cursedtech", "textures/effect/domain_materials.png"), false, false))
            .writeMaskState(ALL_MASK)
            .cull(DISABLE_CULLING)
            .build(false));

    private FxLayers(String name, VertexFormat format, VertexFormat.DrawMode mode, int size, boolean crumbling, boolean translucent,
                     Runnable begin, Runnable end) {
        super(name, format, mode, size, crumbling, translucent, begin, end);
    }
}
