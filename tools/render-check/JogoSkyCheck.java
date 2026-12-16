package com.cursedtech.client.fx;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Exercise the actual meteor mesh, including the lowest visual tier. No GL context needed. */
public final class JogoSkyCheck {
    private static class Sink implements VertexConsumer {
        int count, hot, dark;
        java.util.Set<Integer> shades = new java.util.HashSet<>();
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        public VertexConsumer vertex(float x, float y, float z) {
            check(Float.isFinite(x+y+z), "non-finite vertex");
            min = Math.min(min, y);
            max = Math.max(max, y);
            return this;
        }
        public VertexConsumer color(int r,int g,int b,int a) {
            count++;
            if (r > 220 && g > 55) hot++;
            if (r < 90 && b < 90) dark++;
            shades.add(r<<16 | g<<8 | b);
            return this;
        }
        public VertexConsumer texture(float u,float v) { throw new AssertionError(); }
        public VertexConsumer overlay(int u,int v) { throw new AssertionError(); }
        public VertexConsumer light(int u,int v) { throw new AssertionError(); }
        public VertexConsumer normal(float x,float y,float z) { throw new AssertionError(); }
    }
    private static void check(boolean b,String message) { if(!b)throw new AssertionError(message); }

    public static void main(String[] args) {
        check(JogoSky.height(0) == 28 && JogoSky.height(1) == 0, "fall missed terminal positions");
        check(JogoSky.height(-1) == 28 && JogoSky.height(1.2) == 0, "lag extrapolated beyond impact");
        double last = 28, descent = 0;
        for (int tick=1;tick<=50;tick++) {
            double progress = tick / 50.0;
            double height = JogoSky.height(progress);
            check(last - height > descent, "drop no longer accelerates");
            for (boolean detail : new boolean[]{false,true}) {
                Sink sink = new Sink();
                JogoSky.rock(sink, new Matrix4f(), new Vec3d(-12, height, 3), 2.7, progress, detail);
                check(sink.count > 50 && sink.count % 4 == 0 && sink.count <= 1600, "mesh not bounded quads");
                check(sink.hot > 0 && sink.dark > 0, "molten seams or crust lost");
                check(sink.shades.size() >= (detail ? 82 : 35), "flat or repeated plates");
                check(sink.min < height-2 && sink.max > height+2, "meteor detached from light");
            }
            descent = last-height;
            last=height;
        }
        System.out.println("JOGO_SKY_PASS 100 meshes / 50 accelerated steps / two LODs");
    }
}
