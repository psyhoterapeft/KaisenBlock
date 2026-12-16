package com.cursedtech.client.fx;

import com.cursedtech.client.render.RenderQuality;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Meteor art is derived from one reserved warning. No decorative world entities or streaming packets. */
public final class JogoSky {
    private static final Vec3d[] LOW = crust(12);
    private static final Vec3d[] HIGH = crust(34);

    private JogoSky() {}

    /** The same normalized clock drives the telegraph, its lighting and this accelerating fall. */
    public static double height(double progress) {
        double t = Math.clamp(progress, 0, 1);
        return 28 * (1 - t*t*t);
    }

    static void render(VertexConsumerProvider buffers, Matrix4f m, Vec3d ground, double radius, double progress) {
        boolean detail = RenderQuality.current() != RenderQuality.LOW && ground.lengthSquared() < 48*48;
        var out = buffers.getBuffer(FxLayers.SHADE);
        double r = Math.min(3.2, radius*.4);
        double drop = height(progress);
        var center = ground.add(0, drop + r*.74, 0);
        rock(out, m, center, r, progress, detail);
        double speed = progress*progress;
        // Interrupted tongues of fire read as a wake, not a solid vertical cylinder.
        int tongues = detail ? 19 : 9;
        for (int i=0; i<tongues; i++) {
            double phase = i*2.399963;
            double pulse = .5 + .5*Math.sin(phase*4 + progress*21);
            double a = phase + progress*1.1;
            double ca = Math.cos(a), sa = Math.sin(a);
            double lean = .25*Math.sin(a*3+progress*12);
            double height = (.97+1.49*pulse)*(.88+speed*.97);
            double w = detail ? .34 : .53;
            double x = center.x + ca*r*.93, y = center.y + r*.04, z = center.z + sa*r*.93;
            double mx = center.x + r*(ca*1.01 - sa*lean), my = y + r*(.24+.29*pulse), mz = center.z + r*(sa*1.01+ca*lean);
            double tx = center.x + r*(ca*(.42+.5*pulse)+sa*lean), tz = center.z+r*(sa*(.42+.5*pulse)-ca*lean);
            double dx = sa*r*w, dz = -ca*r*w;
            int base = (i&1)==0 ? 0xC6FF9812 : 0xAAFF4213;
            edge(out,m,x,y,z,dx,dz,base);
            edge(out,m,mx,my,mz,-dx*.72,-dz*.72,0x88FF5106);
            edge(out,m,mx,my,mz,dx*.72,dz*.72,0x88FF5106);
            edge(out,m,tx,y+height*r,tz,-dx*.06,-dz*.06,0x00E71D08);
        }
        if (!detail || RenderQuality.particles() <= 0f) return;
        int flakes = Math.clamp((int)(18 * RenderQuality.particles()),0,18);
        for (int i=0;i<flakes;i++) {
            double a = i * 2.399963 + progress * 2.8;
            double pulse = (progress*3.4 + i*.381966) % 1;
            double radial = r*(1.02+pulse*.44);
            double x = center.x + Math.cos(a)*radial, z = center.z + Math.sin(a)*radial;
            double y = center.y + r*(-.24 + pulse*1.6);
            double length = r*(.24+speed+pulse*.47);
            double width = .11*(1-pulse*.64);
            double dx = Math.sin(a)*width, dz = -Math.cos(a)*width;
            edge(out,m,x,y,z,dx,dz,0xFFFFCF61);
            edge(out,m,x+dx*2,y+length,z+dz*2,-dx*.12,-dz*.12,0x00FF2800);
        }
    }

    private static void edge(VertexConsumer out, Matrix4f m, double x,double y,double z, double dx,double dz,int color) {
        out.vertex(m, (float)(x-dx),(float)y,(float)(z-dz)).color(color);
        out.vertex(m, (float)(x+dx),(float)y,(float)(z+dz)).color(color);
    }

    /** Bake two deterministic spherical Voronoi meshes. No per-frame cuts, normals or random numbers.
     * Each cell is clipped against the bisectors of all other sites in its tangent plane. */
    private static Vec3d[] crust(int count) {
        var random = new Random(0xCA1DE4AL);
        Vec3d[] sites = new Vec3d[count];
        for (int i=0;i<count;i++) {
            double y = (2*i+1.0)/count-1;
            double z = Math.sqrt(1-y*y), a=i*2.399963 + .55*(random.nextDouble()-.5);
            sites[i] = new Vec3d(z*Math.cos(a), y, z*Math.sin(a));
        }
        List<Vec3d> mesh = new ArrayList<>();
        for (Vec3d site: sites) {
            Vec3d u = FxDraw.perp(site).multiply(3), v = site.crossProduct(u);
            List<Vec3d> cell = List.of(site.add(u).add(v),site.add(u).subtract(v),site.subtract(u).subtract(v),site.subtract(u).add(v));
            for (Vec3d other: sites) {
                if (other == site) continue;
                Vec3d normal = site.subtract(other);
                var next = new ArrayList<Vec3d>();
                Vec3d a = cell.getLast();
                double da = normal.dotProduct(a);
                for (Vec3d b: cell) {
                    double db = normal.dotProduct(b);
                    if ((db>=0) != (da>=0)) next.add(a.lerp(b,da/(da-db)));
                    if (db>=0) next.add(b);
                    a=b;
                    da=db;
                }
                cell=next;
            }
            Vec3d peak = site.multiply(.98+.19*random.nextDouble());
            Vec3d[] base = new Vec3d[cell.size()], inset = new Vec3d[cell.size()];
            double crack = .01 + .175 * random.nextDouble();
            for (int i=0;i<cell.size();i++) {
                Vec3d dir = cell.get(i).normalize();
                double roughness = Math.sin(7*dir.x+4*dir.y-2*dir.z)*Math.cos(6*dir.z-5*dir.y);
                base[i] = dir.multiply(.97+.155*roughness);
                inset[i] = base[i].lerp(peak,crack*(.36+random.nextDouble())).multiply(1.035);
            }
            for (int i=0;i<cell.size();i++) {
                int j = (i+1)%cell.size();
                mesh.add(base[i]); mesh.add(base[j]); mesh.add(inset[j]); mesh.add(inset[i]);
                mesh.add(inset[i]); mesh.add(inset[j]); mesh.add(peak); mesh.add(peak);
            }
        }
        return mesh.toArray(Vec3d[]::new);
    }

    static void rock(VertexConsumer out, Matrix4f m, Vec3d center, double r, double p, boolean detail) {
        Vec3d[] mesh = detail ? HIGH : LOW;
        double angle = 1.8*p + p*p*1.2;
        double cos = Math.cos(angle)*r, sin = Math.sin(angle)*r;
        int heat = (int)(95 + 108*p);
        for (int i=0;i<mesh.length;i++) {
            Vec3d v = mesh[i];
            int shade = ((i>>3)*137)&31;
            double height = .5 + .5*v.y;
            int glow = Math.clamp((int)(heat + shade + 60*(.52-height)), 54, 255);
            int basalt = Math.clamp((int)(13+shade+height*23), 12, 72);
            int color = switch (i&7) {
                case 0,1 -> 0xFFFF0009 | (glow<<8);
                case 2,3 -> 0xFFE62903;
                case 4,5 -> 0xFF000000 | ((basalt+55+(int)(31*p))<<16) | ((basalt/2)<<8) | 21;
                default -> 0xFF000000 | (basalt<<16) | ((7+basalt/3)<<8) | (14+basalt/3);
            };
            out.vertex(m, (float)(center.x + cos*v.x - sin*v.z), (float)(center.y + r*v.y),
                (float)(center.z + sin*v.x + cos*v.z)).color(color);
        }
    }
}
