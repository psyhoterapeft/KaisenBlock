package com.cursedtech.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

/** Mod HUD/menu geometry must not depend on world depth or the vanilla GUI shader. */
public final class CursedGuiLayer extends RenderLayer {
    public static final RenderLayer COLOR = RenderLayer.of("cursedtech_gui_color", VertexFormats.POSITION_COLOR,
        VertexFormat.DrawMode.QUADS, 4096, false, false,
        MultiPhaseParameters.builder().program(COLOR_PROGRAM)
            .transparency(TRANSLUCENT_TRANSPARENCY).depthTest(ALWAYS_DEPTH_TEST)
            .writeMaskState(COLOR_MASK).cull(DISABLE_CULLING).target(MAIN_TARGET).build(false));

    private CursedGuiLayer(String name,VertexFormat format,VertexFormat.DrawMode mode,int size,
                           boolean crumbling,boolean translucent,Runnable begin,Runnable end) {
        super(name,format,mode,size,crumbling,translucent,begin,end);
    }
}
