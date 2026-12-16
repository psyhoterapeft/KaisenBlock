package com.cursedtech.client.fx;

import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Verify produced scene geometry with vertex sinks, not a graphics API or a game instance. */
public final class CoffinGeometryCheck {
    private static final class Sink implements VertexConsumer {
        int n, hot;
        final Set<Integer> palette = new HashSet<>();
        final Vec3d center;
        final List<Vec3d> vertices = new ArrayList<>();
        double maxRadius, minHeight=Double.MAX_VALUE, maxHeight=Double.NEGATIVE_INFINITY;
        Sink(Vec3d center) { this.center=center; }
        public VertexConsumer vertex(float x, float y, float z) {
            var p = new Vec3d(x,y,z).subtract(center);
            assertThat(Double.isFinite(p.lengthSquared()),"nonfinite scene");
            vertices.add(p);
            maxRadius=Math.max(maxRadius,p.length());
            minHeight=Math.min(minHeight,p.y);
            maxHeight=Math.max(maxHeight,p.y);
            n++;
            return this;
        }
        public VertexConsumer color(int r,int g,int b,int a) {
            if (r>180 && g>25 && a>12) hot++;
            palette.add(a<<24 | r<<16 | g<<8 | b);
            return this;
        }
        public VertexConsumer texture(float u,float v) { throw new AssertionError("needs no atlas"); }
        public VertexConsumer overlay(int u,int v) { throw new AssertionError("unexpected overlay"); }
        public VertexConsumer light(int u,int v) { throw new AssertionError("unexpected lightmap"); }
        public VertexConsumer normal(float x,float y,float z) { throw new AssertionError("unexpected normal"); }
    }

    private static void assertThat(boolean b,String hint) { if(!b)throw new AssertionError(hint); }

    private static double faceAt(Vec3d direction, Vec3d a, Vec3d b, Vec3d c) {
        Vec3d u=b.subtract(a), v=c.subtract(a), h=direction.crossProduct(v), s=a.negate();
        double det=u.dotProduct(h);
        if(Math.abs(det)<1.e-10) return Double.POSITIVE_INFINITY;
        double x=s.dotProduct(h)/det;
        if(x<-.00001 || x>1.00001) return Double.POSITIVE_INFINITY;
        Vec3d q=s.crossProduct(u);
        double y=direction.dotProduct(q)/det;
        double t=v.dotProduct(q)/det;
        return y<-.00001 || x+y>1.00001 || t<=0 ? Double.POSITIVE_INFINITY : t;
    }

    private static void aheadOfWall(Sink shell,Sink molten) {
        List<Vec3d> rock=shell.vertices;
        var probes=new ArrayList<>(molten.vertices);
        for(int i=0;i<molten.n;i+=4) {
            probes.add(molten.vertices.get(i).add(molten.vertices.get(i+1))
                .add(molten.vertices.get(i+2)).add(molten.vertices.get(i+3)).multiply(.25));
        }
        for(var sample:probes) {
            var dir=sample.normalize();
            double wall=Double.POSITIVE_INFINITY;
            for(int i=0;i<rock.size();i+=4) {
                var a=rock.get(i); var b=rock.get(i+1); var c=rock.get(i+2); var d=rock.get(i+3);
                wall=Math.min(wall,Math.min(faceAt(dir,a,b,c),faceAt(dir,a,c,d)));
            }
            double clearance=wall-sample.length();
            assertThat(clearance > .075 && clearance < 1.7, "molten ribbon behind basalt (or floating): clearance="+clearance);
        }
    }

    public static void main(String[] args) {
        var matrix=new Matrix4f();
        Vec3d center=new Vec3d(4,-3,17);
        int meshes=0, peakLow=0, peakHigh=0;
        for(float age : new float[]{0,6,19.5f,20,31,32,55.95f,56,120,199,217}) {
            for(boolean detail : new boolean[]{false,true}) {
                Sink shell=new Sink(center), streams=new Sink(center), shards=new Sink(center);
                CoffinScenery.shell(shell,matrix,center,18,age,age/3,31713,detail);
                CoffinScenery.streams(streams,matrix,center,18,age,1,.6f,31713,detail);
                CoffinScenery.falls(shards,matrix,center,18,age,1,31713,detail ? 1f : .28f);
                for (Sink geo : new Sink[]{shell,streams,shards}) {
                    assertThat(geo.n%4==0 && geo.maxRadius <= 18.001,"geometry left the true shell");
                    meshes++;
                }
                assertThat(shell.n >= 260 && shell.n <= (detail ? 2200 : 780)
                    && shell.palette.size()>9 && shell.maxRadius > 17.65, "shell lacked texture, was too small or over budget");
                assertThat(streams.n>=30 && streams.n<720 && streams.hot>0 && streams.maxHeight>9 && streams.minHeight<=.7,
                    "lava streams not descending along walls");
                assertThat(shards.n<=320 && shards.hot>0 && shards.minHeight>=.08 && shards.maxHeight<14.5,
                    "floating decor lost or escaped the cave");
                assertThat(streams.n+shell.n+shards.n <= (detail ? 3072 : 1010), "unbounded draw");
                if(age==56) aheadOfWall(shell,streams);
                int count=streams.n+shell.n+shards.n;
                if(detail)peakHigh=Math.max(peakHigh,count);else peakLow=Math.max(peakLow,count);
            }
        }
        Sink noDecor=new Sink(center);
        CoffinScenery.falls(noDecor,matrix,center,18,150,1,31713,0);
        assertThat(noDecor.n==0,"particle slider did not suppress rocks");
        System.out.printf("COFFIN_GEOMETRY_PASS %d meshes, max %d vertices LOW / %d HIGH before shared barrier and lights; depth guard at both tiers%n",meshes,peakLow,peakHigh);
    }
}
