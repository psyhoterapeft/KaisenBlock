package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.Random;

/** Procedural geometry for techniques (POSITION_COLOR quads). */
public final class FxDraw {
    private FxDraw() {}

    public static void v(VertexConsumer vc, Matrix4f m, Vec3d p, int argb) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z);
        ClientUtil.color(vc, argb);
    }

    public static void quad(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, boolean both) {
        v(vc, m, a, ca); v(vc, m, b, ca); v(vc, m, c, cb); v(vc, m, d, cb);
        if (both) { v(vc, m, a, ca); v(vc, m, d, cb); v(vc, m, c, cb); v(vc, m, b, ca); }
    }

    public static Vec3d perp(Vec3d n) {
        Vec3d a = Math.abs(n.y) < 0.95 ? n.crossProduct(new Vec3d(0, 1, 0)) : n.crossProduct(new Vec3d(1, 0, 0));
        return a.normalize();
    }

    /** latMax = PI/2 for a full sphere, 0 for a hemisphere top-half start at 0. */
    public static void sphere(VertexConsumer vc, Matrix4f m, Vec3d c, double r, int argb, int lat, int lon, double latMin, boolean both) {
        if (lat <= 0 || lon <= 0) return;
        double[][] u = unitSphere(lat, lon, latMin);
        int row = lon + 1;
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                int a = i * row + j, b = a + 1, cc = a + row + 1, d = a + row;
                sv(vc,m,c,r,u[a],argb); sv(vc,m,c,r,u[b],argb); sv(vc,m,c,r,u[cc],argb); sv(vc,m,c,r,u[d],argb);
                if (both) {
                    sv(vc,m,c,r,u[a],argb); sv(vc,m,c,r,u[d],argb); sv(vc,m,c,r,u[cc],argb); sv(vc,m,c,r,u[b],argb);
                }
            }
        }
    }

    private static Vec3d pt(Vec3d c, double r, double lat, double lon) {
        return new Vec3d(c.x + Math.cos(lat) * Math.cos(lon) * r, c.y + Math.sin(lat) * r, c.z + Math.cos(lat) * Math.sin(lon) * r);
    }

    public static void ring(VertexConsumer vc, Matrix4f m, Vec3d c, double r0, double r1, int inner, int outer, int seg) {
        band(vc,m,c,r0,r1,0,inner,outer,seg);
    }

    public static void cylinder(VertexConsumer vc, Matrix4f m, Vec3d c, double r0, double r1, double h, int bottom, int top, int seg) {
        band(vc,m,c,r0,r1,h,bottom,top,seg);
    }

    private static void vertex(VertexConsumer vc,Matrix4f m,double x,double y,double z,int color) {
        vc.vertex(m,(float)x,(float)y,(float)z).color(color);
    }

    /** Keep adjacent edges in doubles until emission, including for large world coordinates. */
    private static void band(VertexConsumer vc, Matrix4f m, Vec3d c, double r0, double r1,
                             double h, int bottom, int top, int seg) {
        if (seg<=0) return;
        double y = c.y + h;
        double x0 = c.x + r0, x1 = c.x + r1, z0 = c.z, z1 = c.z;
        for (int i=1; i<=seg; i++) {
            double angle = Math.PI * 2 * i / seg;
            double cos = Math.cos(angle), sin = Math.sin(angle);
            double nx0=c.x+cos*r0, nz0=c.z+sin*r0;
            double nx1=c.x+cos*r1, nz1=c.z+sin*r1;
            twoSided(vc,m,x0,c.y,z0, nx0,c.y,nz0, nx1,y,nz1, x1,y,z1, bottom,top);
            x0=nx0; x1=nx1; z0=nz0; z1=nz1;
        }
    }

    /** Emit ABCD/ADCB without allocating temporary Vec3d corners on every segment. */
    private static void twoSided(VertexConsumer vc, Matrix4f m,
                                 double ax, double ay, double az, double bx, double by, double bz,
                                 double cx, double cy, double cz, double dx, double dy, double dz,
                                 int startColor, int endColor) {
        vertex(vc, m, ax, ay, az, startColor);
        vertex(vc, m, bx, by, bz, startColor);
        vertex(vc, m, cx, cy, cz, endColor);
        vertex(vc, m, dx, dy, dz, endColor);
        vertex(vc, m, ax, ay, az, startColor);
        vertex(vc, m, dx, dy, dz, endColor);
        vertex(vc, m, cx, cy, cz, endColor);
        vertex(vc, m, bx, by, bz, startColor);
    }

    /** Two crossed tapered quads along dir. */
    public static void beam(VertexConsumer vc, Matrix4f m, Vec3d from, Vec3d dir, double len, double w0, double w1, int c0, int c1) {
        Vec3d n = dir.normalize();
        Vec3d u = perp(n);
        Vec3d v = n.crossProduct(u).normalize();
        Vec3d to = from.add(n.multiply(len));
        beamFace(vc, m, from, to, u, w0, w1, c0, c1);
        beamFace(vc, m, from, to, v, w0, w1, c0, c1);
    }

    private static void beamFace(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, Vec3d axis,
                                 double w0, double w1, int c0, int c1) {
        double x0 = axis.x*w0, y0 = axis.y*w0, z0 = axis.z*w0;
        double x1 = axis.x*w1, y1 = axis.y*w1, z1 = axis.z*w1;
        twoSided(vc, m, a.x+x0, a.y+y0, a.z+z0, a.x-x0, a.y-y0, a.z-z0,
            b.x-x1, b.y-y1, b.z-z1, b.x+x1, b.y+y1, b.z+z1, c0, c1);
    }

    private static final int SLASH_SEGMENTS = 24;
    private static final double[] SLASH_X = new double[SLASH_SEGMENTS + 1];
    private static final double[] SLASH_Y = new double[SLASH_SEGMENTS + 1];
    private static final double[] SLASH_TAPER = new double[SLASH_SEGMENTS + 1];
    static {
        double span = Math.toRadians(150);
        for (int i = 0; i <= SLASH_SEGMENTS; i++) {
            double f = i / (double) SLASH_SEGMENTS;
            double angle = -span / 2 + span * f;
            SLASH_X[i] = Math.cos(angle);
            SLASH_Y[i] = Math.sin(angle);
            SLASH_TAPER[i] = Math.sin(Math.PI * f);
        }
    }

    /** Crescent slash perpendicular to normal. Reuse the end of one segment as the next start. */
    public static void slash(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d normal, double radius, double thick, double roll,
                             double progress, int edge, int core) {
        Vec3d n = normal.lengthSquared() < 1.0E-6 ? new Vec3d(0, 0, 1) : normal.normalize();
        Vec3d a = perp(n);
        Vec3d b = n.crossProduct(a).normalize();
        double co = Math.cos(roll), si = Math.sin(roll);
        Vec3d e1 = a.multiply(co).add(b.multiply(si));
        Vec3d e2 = a.multiply(-si).add(b.multiply(co));
        int drawn = Math.max(1, (int) (SLASH_SEGMENTS * Math.min(1.0, progress)));
        double ix = 0, iy = 0, iz = 0, ox = 0, oy = 0, oz = 0;
        for (int i = 0; i <= drawn; i++) {
            double x = e1.x * SLASH_X[i] + e2.x * SLASH_Y[i];
            double y = e1.y * SLASH_X[i] + e2.y * SLASH_Y[i];
            double z = e1.z * SLASH_X[i] + e2.z * SLASH_Y[i];
            double inner = radius - thick * SLASH_TAPER[i];
            double nx = c.x + x * inner, ny = c.y + y * inner, nz = c.z + z * inner;
            double fx = c.x + x * radius, fy = c.y + y * radius, fz = c.z + z * radius;
            if (i > 0) twoSided(vc, m, ix,iy,iz, nx,ny,nz, fx,fy,fz, ox,oy,oz, core, edge);
            ix = nx; iy = ny; iz = nz;
            ox = fx; oy = fy; oz = fz;
        }
    }

    /** Draws a constant-radius, open-ended envelope around a directional hit volume. */
    public static void tube(VertexConsumer vc, Matrix4f m, Vec3d from, Vec3d to, double radius, int color) {
        Vec3d axis = to.subtract(from).normalize();
        Vec3d u = perp(axis).multiply(radius);
        Vec3d v = axis.crossProduct(u);
        Vec3d previous = u;
        int segments = 16;
        for (int i = 1; i <= segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            Vec3d offset = u.multiply(Math.cos(angle)).add(v.multiply(Math.sin(angle)));
            quad(vc, m, from.add(previous), from.add(offset), to.add(offset), to.add(previous), color, color, true);
            previous = offset;
        }
    }

    /** Jagged lightning polylines from center. */
    public static void bolts(VertexConsumer vc, Matrix4f m, Vec3d c, double radius, long seed, double width, int color, int count) {
        Random r = new Random(seed);
        for (int k = 0; k < count; k++) {
            Vec3d dir = new Vec3d(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            Vec3d p = c;
            int steps = 5;
            for (int s = 0; s < steps; s++) {
                Vec3d jitter = new Vec3d(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).multiply(0.35);
                Vec3d next = p.add(dir.add(jitter).normalize().multiply(radius / steps));
                Vec3d d = next.subtract(p);
                double w = width * (1.0 - s / (double) steps);
                beam(vc, m, p, d, d.length(), w, w * 0.7, color, color);
                p = next;
            }
        }
    }

    // ------------------------------------------------------------------ cached geometry and barrier effects

    private record Grid(int lat,int lon,double minAngle) {}
    private static final java.util.Map<Grid, double[][]> UNIT_SPHERES = new java.util.HashMap<>();

    /** Cached spherical grid: same topology, angles and winding on every pulse of a primitive. */
    public static double[][] unitSphere(int lat, int lon, double latMin) {
        var key = new Grid(lat,lon,latMin);
        double[][] pts = UNIT_SPHERES.get(key);
        if (pts != null) return pts;
        double latMax = Math.PI / 2;
        pts = new double[(lat + 1) * (lon + 1)][];
        for (int i = 0; i <= lat; i++) {
            double t = latMin + (latMax - latMin) * i / lat;
            for (int j = 0; j <= lon; j++) {
                double ph = Math.PI * 2 * j / lon;
                pts[i * (lon + 1) + j] = new double[]{Math.cos(t) * Math.cos(ph), Math.sin(t), Math.cos(t) * Math.sin(ph)};
            }
        }
        UNIT_SPHERES.put(key, pts);
        return pts;
    }

    private static void sv(VertexConsumer vc, Matrix4f m, Vec3d c, double r, double[] u, int argb) {
        vc.vertex(m, (float) (c.x + u[0] * r), (float) (c.y + u[1] * r), (float) (c.z + u[2] * r));
        ClientUtil.color(vc, argb);
    }

    /** Sphere whose opacity depends on the view angle: coreA where it faces the camera, rimA at grazing angles. */
    public static void sphereFresnel(VertexConsumer vc, Matrix4f m, Vec3d c, double r, int rgb, float coreA, float rimA,
                                     double power, Vec3d cam, int lat, int lon, double latMin) {
        double[][] u = unitSphere(lat, lon, latMin);
        int[] col = new int[u.length];
        for (int k = 0; k < u.length; k++) {
            double vx = cam.x - (c.x + u[k][0] * r), vy = cam.y - (c.y + u[k][1] * r), vz = cam.z - (c.z + u[k][2] * r);
            double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double d = len < 1.0E-6 ? 1.0 : Math.abs((u[k][0] * vx + u[k][1] * vy + u[k][2] * vz) / len);
            float f = (float) Math.pow(1.0 - Math.min(1.0, d), power);
            col[k] = ClientUtil.argb(rgb, Math.max(0f, Math.min(1f, coreA + (rimA - coreA) * f)));
        }
        int row = lon + 1;
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                int a = i * row + j, b = a + 1, cc = a + row + 1, d = a + row;
                sv(vc, m, c, r, u[a], col[a]); sv(vc, m, c, r, u[b], col[b]); sv(vc, m, c, r, u[cc], col[cc]); sv(vc, m, c, r, u[d], col[d]);
                sv(vc, m, c, r, u[a], col[a]); sv(vc, m, c, r, u[d], col[d]); sv(vc, m, c, r, u[cc], col[cc]); sv(vc, m, c, r, u[b], col[b]);
            }
        }
    }

    /** Glowing seam from the ground up a dome along one longitude; progress 0..1 is how far it has climbed. */
    public static void meridian(VertexConsumer vc, Matrix4f m, Vec3d c, double r, double lon, double progress, double width, int argb) {
        if (progress <= 0) return;
        int seg = 16;
        Vec3d side = new Vec3d(-Math.sin(lon), 0, Math.cos(lon));
        double top = Math.PI / 2 * Math.min(1.0, progress);
        for (int s = 0; s < seg; s++) {
            double l0 = top * s / seg, l1 = top * (s + 1) / seg;
            Vec3d p0 = pt(c, r, l0, lon), p1 = pt(c, r, l1, lon);
            double w0 = width * (0.25 + 0.75 * Math.cos(l0)), w1 = width * (0.25 + 0.75 * Math.cos(l1));
            quad(vc, m, p0.subtract(side.multiply(w0)), p0.add(side.multiply(w0)), p1.add(side.multiply(w1)), p1.subtract(side.multiply(w1)), argb, argb, true);
        }
    }

    /** A band of blocky seal glyphs wrapped around a dome between two latitudes. */
    public static void runeBand(VertexConsumer vc, Matrix4f m, Vec3d c, double r, double lat0, double lat1, double phase, int count, long seed, int argb) {
        Random rnd = new Random(seed ^ 0x9E3779B97F4A7C15L);
        double step = Math.PI * 2 / count;
        for (int k = 0; k < count; k++) {
            double a0 = phase + k * step;
            int glyphs = 2 + rnd.nextInt(3);
            for (int g = 0; g < glyphs; g++) {
                double ga0 = a0 + step * (0.08 + 0.84 * g / glyphs);
                double ga1 = ga0 + step * 0.84 / glyphs * (0.35 + 0.3 * rnd.nextDouble());
                double h0 = lat0 + (lat1 - lat0) * rnd.nextDouble() * 0.45;
                double h1 = lat1 - (lat1 - lat0) * rnd.nextDouble() * 0.45;
                quad(vc, m, pt(c, r, h0, ga0), pt(c, r, h0, ga1), pt(c, r, h1, ga1), pt(c, r, h1, ga0), argb, argb, true);
            }
        }
    }

    /** Jagged cracks over a dome. Crack k is the same for any count, so cracks only ever get added as hp drops. */
    public static void cracks(VertexConsumer vc, Matrix4f m, Vec3d c, double r, long seed, int count, double width, int argb) {
        Random rnd = new Random(seed * 31 + 7);
        for (int k = 0; k < count; k++) {
            double lat = 0.08 + rnd.nextDouble() * 1.15;
            double lon = rnd.nextDouble() * Math.PI * 2;
            double dLat = (rnd.nextDouble() - 0.5) * 0.22;
            double dLon = (rnd.nextDouble() - 0.5) * 0.22;
            int steps = 4 + rnd.nextInt(4);
            Vec3d prev = pt(c, r, lat, lon);
            for (int s = 0; s < steps; s++) {
                lat = Math.max(0.02, Math.min(1.5, lat + dLat + (rnd.nextDouble() - 0.5) * 0.1));
                lon += dLon + (rnd.nextDouble() - 0.5) * 0.1;
                Vec3d next = pt(c, r, lat, lon);
                Vec3d d = next.subtract(prev);
                double len = d.length();
                if (len > 1.0E-4) beam(vc, m, prev, d, len, width * (1 - 0.6 * s / steps), width * (1 - 0.6 * (s + 1) / steps), argb, argb);
                prev = next;
            }
        }
    }

    /** Ring on a sphere around axis n, between polar angles th0 and th1 (radians from n). */
    public static void capRing(VertexConsumer vc, Matrix4f m, Vec3d c, double r, Vec3d n, double th0, double th1, int inner, int outer, int seg) {
        Vec3d u = perp(n);
        Vec3d w = n.crossProduct(u).normalize();
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            quad(vc, m, c.add(cap(n, u, w, th0, a0).multiply(r)), c.add(cap(n, u, w, th0, a1).multiply(r)),
                c.add(cap(n, u, w, th1, a1).multiply(r)), c.add(cap(n, u, w, th1, a0).multiply(r)), inner, outer, true);
        }
    }

    private static Vec3d cap(Vec3d n, Vec3d u, Vec3d w, double th, double a) {
        double s = Math.sin(th);
        return n.multiply(Math.cos(th)).add(u.multiply(s * Math.cos(a))).add(w.multiply(s * Math.sin(a)));
    }

    /** Dome shattering into panes that fly outward, spin, fall and shrink; t = ticks since the break. */
    public static void shards(VertexConsumer vc, Matrix4f m, Vec3d c, double r, long seed, float t, int edge, int core) {
        int lat = 7, lon = 20, row = lon + 1;
        double[][] u = unitSphere(lat, lon, 0);
        Random rnd = new Random(seed ^ 0x2545F4914F6CDD1DL);
        Vec3d[] q = new Vec3d[4];
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                int[] idx = {i * row + j, i * row + j + 1, (i + 1) * row + j + 1, (i + 1) * row + j};
                double speed = 0.07 + rnd.nextDouble() * 0.13;
                double spin = (rnd.nextDouble() - 0.5) * 0.4;
                double life = 20 + rnd.nextDouble() * 14;
                double shrink = Math.max(0.0, 1.0 - t / life);
                if (shrink <= 0) continue;
                double mx = 0, my = 0, mz = 0;
                for (int k : idx) {
                    mx += u[k][0];
                    my += u[k][1];
                    mz += u[k][2];
                }
                Vec3d mid = new Vec3d(mx / 4, my / 4, mz / 4);
                Vec3d nrm = mid.normalize();
                Vec3d center = c.add(nrm.multiply(r + speed * t)).add(0, -0.006 * t * t, 0);
                double ang = spin * t;
                for (int k = 0; k < 4; k++) {
                    double[] p = u[idx[k]];
                    Vec3d rel = new Vec3d(p[0] - mid.x, p[1] - mid.y, p[2] - mid.z).multiply(r * shrink * 0.92);
                    q[k] = center.add(rotate(rel, nrm, ang));
                }
                quad(vc, m, q[0], q[1], q[2], q[3], edge, core, true);
            }
        }
    }

    private static Vec3d rotate(Vec3d v, Vec3d k, double ang) {
        double cos = Math.cos(ang), sin = Math.sin(ang);
        return v.multiply(cos).add(k.crossProduct(v).multiply(sin)).add(k.multiply(k.dotProduct(v) * (1 - cos)));
    }

    /** Jagged camera-facing lightning from a to b; the seed keeps the shape stable between frames. */
    public static void bolt(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, long seed, double width, int argb, Vec3d cam, double jag) {
        boltPath(vc, m, a, b, new Random(seed), width, argb, cam, jag, 2);
    }

    private static void boltPath(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, Random r, double width, int argb, Vec3d cam, double jag, int depth) {
        Vec3d d = b.subtract(a);
        double len = d.length();
        if (len < 1.0E-4) return;
        Vec3d dir = d.multiply(1 / len);
        Vec3d s1 = perp(dir);
        Vec3d s2 = dir.crossProduct(s1).normalize();
        int segs = Math.max(4, (int) (len * 1.6));
        double amp = jag * Math.min(1.0, len * 0.15) * 2;
        Vec3d prev = a;
        for (int i = 1; i <= segs; i++) {
            double f = (double) i / segs;
            Vec3d pt = a.add(d.multiply(f));
            if (i < segs) {
                double k = Math.sin(f * Math.PI) * amp;
                pt = pt.add(s1.multiply((r.nextDouble() - 0.5) * 2 * k)).add(s2.multiply((r.nextDouble() - 0.5) * 2 * k));
            }
            segment(vc, m, prev, pt, width * (1 - 0.5 * f), argb, cam);
            if (depth > 0 && i < segs && r.nextDouble() < 0.22) {
                Vec3d br = pt.add(dir.multiply(len * 0.15 * r.nextDouble()))
                    .add(s1.multiply((r.nextDouble() - 0.5) * len * 0.35))
                    .add(s2.multiply((r.nextDouble() - 0.5) * len * 0.35));
                boltPath(vc, m, pt, br, r, width * 0.55, argb, cam, jag * 0.7, depth - 1);
            }
            prev = pt;
        }
    }

    /** Camera-facing ribbon segment from a to b. */
    public static void segment(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, double w, int argb, Vec3d cam) {
        Vec3d d = b.subtract(a);
        Vec3d mid = a.add(b).multiply(0.5);
        Vec3d side = d.crossProduct(mid.subtract(cam));
        double l = side.length();
        if (l < 1.0E-6) return;
        side = side.multiply(w * 0.5 / l);
        quad(vc, m, a.subtract(side), a.add(side), b.add(side), b.subtract(side), argb, argb, true);
    }
}
