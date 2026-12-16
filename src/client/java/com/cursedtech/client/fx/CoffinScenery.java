package com.cursedtech.client.fx;

import com.cursedtech.domain.CoffinRules;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** A sealed basalt cave drawn over existing world geometry, never a fake collision floor. */
final class CoffinScenery {
    private static final double AUREOLE = 2.399963229728653;
    private static final Mesh LOW = bake(9, 18);
    private static final Mesh HIGH = bake(13, 34);
    private static final int LOW_STREAMS = 5, HIGH_STREAMS = 9, LOW_STEPS = 5, HIGH_STEPS = 6;
    private static final float[] LOW_LAVA = fitStreams(LOW, LOW_STREAMS, LOW_STEPS);
    private static final float[] HIGH_LAVA = fitStreams(HIGH, HIGH_STREAMS, HIGH_STEPS);
    private record Mesh(float[] xyz, int[] material) {}

    private CoffinScenery() {}

    static void shell(VertexConsumer out, Matrix4f m, Vec3d center, double radius, float age,
                      float hit, long seed, boolean detail) {
        Mesh mesh = detail ? HIGH : LOW;
        double theta = seedAngle(seed);
        double cos = Math.cos(theta) * radius, sin = Math.sin(theta) * radius;
        float heat = CoffinRules.heat(age);
        int warm = (int)(12*heat + 10*Math.clamp(hit, 0f, 1f));
        for (int i=0, j=0; i<mesh.xyz.length; i+=3,j++) {
            double x=mesh.xyz[i], y=mesh.xyz[i+1], z=mesh.xyz[i+2];
            int tint=mesh.material[j];
            int r=((tint>>>16)&255)+warm, g=((tint>>>8)&255)+(warm>>2);
            out.vertex(m, (float)(center.x + cos*x - sin*z), (float)(center.y + radius*y),
                (float)(center.z + sin*x + cos*z)).color(0xFF000000 | (r<<16) | (g<<8) | (tint&255));
        }
    }

    /** Inward-facing molten ribbons creak down the wall. Their winding matches the additive inner face. */
    static void streams(VertexConsumer out, Matrix4f m, Vec3d center, double radius, float age,
                         float visible, float pulse, long seed, boolean detail) {
        float[] lava = detail ? HIGH_LAVA : LOW_LAVA;
        int count = detail ? HIGH_STREAMS : LOW_STREAMS, steps = detail ? HIGH_STEPS : LOW_STEPS;
        double spin = seedAngle(seed), cos = radius*Math.cos(spin), sin = radius*Math.sin(spin);
        double heat = .4+.6*CoffinRules.heat(age);
        int xyz=0;
        for (int i=0;i<count;i++) for (int step=1;step<=steps;step++) {
            double h=step/(double)steps;
            float load=(float)(.57+.32*Math.sin(age*.17-h*11+i));
            int edge=rgba(0xD3290D, visible*(.3f+load*.37f));
            int lip=rgba(0xFF7122, visible*(.36f+load*.41f));
            int yellow=rgba(0xFFBD47, visible*(.42f+.18f*pulse+(float)heat*.12f));
            for (int n=0;n<8;n++) {
                double x=lava[xyz++], y=lava[xyz++], z=lava[xyz++];
                vertex(out,m,center.x+cos*x-sin*z,center.y+radius*y,center.z+sin*x+cos*z,
                    (n&2)==2 ? lip : n<4 ? edge : yellow);
            }
        }
    }

    /** At load time, fit each strip to the visible side of the actual faceted wall.
     * The old analytic sphere could be behind the inward plane of an opaque wall face. */
    private static float[] fitStreams(Mesh rock, int count, int steps) {
        float[] lava = new float[count*steps*24];
        int n = 0;
        // The shell and ribbons are baked without their common seed rotation.
        Vec3d[] wall = new Vec3d[rock.xyz.length / 3];
        for (int i=0,j=0;i<wall.length;i++,j+=3)
            wall[i] = new Vec3d(rock.xyz[j], rock.xyz[j+1], rock.xyz[j+2]);
        Face[] faces = new Face[wall.length / 2];
        // QUADS have the 0–2 diagonal. Build both planes once; a ray test now only uses dot products.
        for (int i=0,j=0;i<wall.length;i+=4) {
            faces[j++] = face(wall[i],wall[i+1],wall[i+2]);
            faces[j++] = face(wall[i],wall[i+2],wall[i+3]);
        }
        for (int i=0;i<count;i++) {
            double a=i*AUREOLE, top=.70+.26*Math.sin(i*1.89+.5);
            double lat=.027, lon=a, width=.033+.014*Math.sin(i*.88);
            for (int step=1;step<=steps;step++) {
                double h=step/(double)steps;
                double nlat=.027+h*top, nlon=a+.068*Math.sin(h*6.7+i*.62)+.12*h;
                double nw=Math.max(.010,width*(1-.45*h)+.008*Math.sin(h*19-i));
                n=fitBand(lava,n,faces,lat,lon-width,lon+width,nlat,nlon-nw,nlon+nw,.027);
                n=fitBand(lava,n,faces,lat,lon-width*.26,lon+width*.24,nlat,nlon-nw*.19,nlon+nw*.32,.030);
                lat=nlat; lon=nlon; width=nw;
            }
        }
        return lava;
    }

    private static int fitBand(float[] target, int n, Face[] faces, double y, double a, double b,
                               double yy, double aa, double bb, double offset) {
        n=fitPoint(target,n,faces,y,a,offset);
        n=fitPoint(target,n,faces,y,b,offset);
        n=fitPoint(target,n,faces,yy,bb,offset);
        return fitPoint(target,n,faces,yy,aa,offset);
    }

    private static int fitPoint(float[] target, int n, Face[] faces, double lat, double a, double offset) {
        Vec3d ray = new Vec3d(Math.cos(lat)*Math.cos(a),Math.sin(lat),Math.cos(lat)*Math.sin(a));
        double t = Double.POSITIVE_INFINITY;
        for (Face f : faces) t = Math.min(t, f.hit(ray));
        double r=Double.isFinite(t) ? t-offset : .90;
        target[n++]=(float)(r*ray.x);
        target[n++]=(float)(r*ray.y);
        target[n++]=(float)(r*ray.z);
        return n;
    }

    private static Face face(Vec3d a, Vec3d b, Vec3d c) {
        Vec3d u=b.subtract(a), v=c.subtract(a), s=a.negate(), second=s.crossProduct(u);
        return new Face(v.crossProduct(u), v.crossProduct(s), second, v.dotProduct(second));
    }

    private record Face(Vec3d normal, Vec3d first, Vec3d second, double depth) {
        double hit(Vec3d ray) {
            double det=normal.dotProduct(ray);
            if(Math.abs(det)<1.e-10) return Double.POSITIVE_INFINITY;
            double one=first.dotProduct(ray)/det;
            if(one < -1.e-6 || one>1.000001) return Double.POSITIVE_INFINITY;
            double two=second.dotProduct(ray)/det, distance=depth/det;
            return two < -1.e-6 || one+two>1.000001 || distance<=0 ? Double.POSITIVE_INFINITY : distance;
        }
    }

    /** Noninteractive basalt chips near the walls. No particles, blocks, raycasts or queues allocated each frame. */
    static void falls(VertexConsumer out, Matrix4f m, Vec3d center, double radius, float age,
                      float visible, long seed, float budget) {
        int count=Math.clamp((int)(9*budget),0,9);
        double spin=seedAngle(seed);
        for (int i=0;i<count;i++) {
            double cycle=34+(i%4)*4, t=frac(age/cycle + i*.381966);
            double angle=spin+i*AUREOLE+ .035*Math.sin(t*7+i);
            double h=radius*(.54-.48*t*t), along=Math.sqrt(radius*radius-h*h)*(.795+.072*(i%3)*.5);
            double size=.10+.24*frac(i*.63211+.29);
            float alpha=visible*(float)Math.min(1,Math.min(t*15,(1-t)*11));
            double x=center.x+along*Math.cos(angle), y=center.y+h, z=center.z+along*Math.sin(angle);
            int hot=rgba(0xDE591A,alpha);
            for (int face=0;face<4;face++) {
                double a=angle+face*Math.TAU*.25, b=a+Math.TAU*.25;
                double ax=size*Math.cos(a), az=size*Math.sin(a);
                double bx=size*Math.cos(b), bz=size*Math.sin(b);
                int obsidian=rgba(face%2==0?0x382237:0x5E2920,alpha);
                int glow=rgba(face%2==0?0x9E3B18:0xC93D0B,alpha);
                vertex(out,m,x+ax,y,z+az,obsidian);
                vertex(out,m,x+bx,y,z+bz,obsidian);
                vertex(out,m,x,y+size*1.14,z,glow);
                vertex(out,m,x,y+size*1.14,z,glow);
                vertex(out,m,x+bx,y,z+bz,obsidian);
                vertex(out,m,x+ax,y,z+az,obsidian);
                vertex(out,m,x,y-size,z,hot);
                vertex(out,m,x,y-size,z,hot);
            }
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f m, double x,double y,double z,int color) {
        out.vertex(m,(float)x,(float)y,(float)z).color(color);
    }

    private static double frac(double d) { return d - Math.floor(d); }
    private static double seedAngle(long seed) { return Math.TAU*(seed&1023)/1024; }
    private static int rgba(int rgb,float alpha) { return Math.clamp((int)(alpha*255),0,255)<<24 | rgb; }

    /** Triangulated appearance from two deterministic colour tints per baked quad, no normals/material textures. */
    private static Mesh bake(int rows,int rings) {
        float[] xyz = new float[rows*rings*12];
        int[] tint = new int[rows*rings*4];
        int n=0,c=0;
        for (int row=0;row<rows;row++) for(int ring=0;ring<rings;ring++) {
            for(int corner=0;corner<4;corner++) {
                int j = row+(corner>=2 ? 1:0), k = (ring+((corner==1||corner==2)?1:0))%rings;
                double a = k*Math.TAU/rings + j*.21 + .12*Math.sin(k*2.7+j*.98);
                double f = (double)j/rows;
                double lat = (f-.5)*Math.PI + .34/rows*Math.sin(k*1.4+j*2.6)*Math.sin(f*Math.PI);
                double relief = .5+.5*Math.sin(12*a + lat*9)*Math.cos(5*lat-7*a);
                double r = .973+.027*relief, cos=Math.cos(lat)*r;
                if(j==0 || j==rows){r=1;cos=0;}
                xyz[n++]=(float)(Math.cos(a)*cos);
                xyz[n++]=(float)(r*Math.sin(lat));
                xyz[n++]=(float)(Math.sin(a)*cos);
                double seam = Math.pow(.5+.5*Math.sin(a*4 - lat*7+.16*Math.sin(a*23+lat*16)),4);
                int noise = (ring*117 + row*53) & 21;
                int red=(int)(18+noise+40*seam+9*relief), green=(int)(11+noise*.42+7*seam), blue=(int)(19+noise*.5+4*relief);
                if(corner==1 || corner==3){red+=6;green+=3;}
                tint[c++]=red<<16 | green<<8 | blue;
            }
        }
        return new Mesh(xyz,tint);
    }
}
