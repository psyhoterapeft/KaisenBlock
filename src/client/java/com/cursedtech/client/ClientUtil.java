package com.cursedtech.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import com.cursedtech.client.render.CursedGuiLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

public final class ClientUtil {
    private ClientUtil() {}

    public static int argb(int rgb, float alpha) {
        int a = (int) (MathHelper.clamp(alpha, 0f, 1f) * 255f);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    public static int mix(int c1, int c2, float t) {
        int r = (int) MathHelper.lerp(t, (c1 >> 16) & 255, (c2 >> 16) & 255);
        int g = (int) MathHelper.lerp(t, (c1 >> 8) & 255, (c2 >> 8) & 255);
        int b = (int) MathHelper.lerp(t, c1 & 255, c2 & 255);
        return (r << 16) | (g << 8) | b;
    }

    public static void color(VertexConsumer vc, int argb) {
        vc.color((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255);
    }

    public static Identifier abilityIcon(String id) {
        return Identifier.of("cursedtech", "textures/gui/ability/" + id + ".png");
    }

    public static Identifier emblem(String id) {
        return Identifier.of("cursedtech", "textures/gui/emblem/" + id + ".png");
    }

    /** Screen-space rectangles, independent of world depth; preserve DrawContext ordering. */
    public static void fill(DrawContext ctx,int x1,int y1,int x2,int y2,int color) {
        if(x1==x2||y1==y2||(color>>>24)==0)return;
        ctx.fill(CursedGuiLayer.COLOR,x1,y1,x2,y2,color);
    }

    public static void gradient(DrawContext ctx,int x1,int y1,int x2,int y2,int top,int bottom) {
        if(x1==x2||y1==y2||((top|bottom)>>>24)==0)return;
        ctx.fillGradient(CursedGuiLayer.COLOR,x1,y1,x2,y2,top,bottom,0);
    }

    /** Draws a square texture scaled to size with alpha. */
    public static void tex(DrawContext ctx, Identifier id, float x, float y, float size, int texSize, float alpha) {
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        MatrixStack m = ctx.getMatrices();
        m.push();
        try {
            m.translate(x, y, 0);
            float k = size / texSize;
            m.scale(k, k, 1f);
            ctx.drawTexture(id, 0, 0, 0f, 0f, texSize, texSize, texSize, texSize);
        } finally {
            m.pop();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    /** Ring sector in GUI space (one winding, culling disabled by the GUI layer). Call ctx.draw() after a batch. */
    public static void arc(DrawContext ctx, float cx, float cy, float r0, float r1, double a0, double a1, int inner, int outer) {
        VertexConsumer vc = ctx.getVertexConsumers().getBuffer(CursedGuiLayer.COLOR);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        int seg = Math.max(2, (int) Math.ceil((a1 - a0) / 0.07));
        for (int i = 0; i < seg; i++) {
            double b0 = a0 + (a1 - a0) * i / seg;
            double b1 = a0 + (a1 - a0) * (i + 1) / seg;
            float c0 = (float) Math.cos(b0), s0 = (float) Math.sin(b0);
            float c1 = (float) Math.cos(b1), s1 = (float) Math.sin(b1);
            float x00 = cx + c0 * r0, y00 = cy + s0 * r0;
            float x01 = cx + c0 * r1, y01 = cy + s0 * r1;
            float x11 = cx + c1 * r1, y11 = cy + s1 * r1;
            float x10 = cx + c1 * r0, y10 = cy + s1 * r0;
            vc.vertex(m, x00, y00, 0); color(vc, inner);
            vc.vertex(m, x10, y10, 0); color(vc, inner);
            vc.vertex(m, x11, y11, 0); color(vc, outer);
            vc.vertex(m, x01, y01, 0); color(vc, outer);

        }
    }

    public static void border(DrawContext ctx, int x, int y, int w, int h, int argb) {
        fill(ctx, x, y, x + w, y + 1, argb);
        fill(ctx, x, y + h - 1, x + w, y + h, argb);
        fill(ctx, x, y + 1, x + 1, y + h - 1, argb);
        fill(ctx, x + w - 1, y + 1, x + w, y + h - 1, argb);
    }
}
