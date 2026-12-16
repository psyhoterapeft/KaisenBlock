package com.cursedtech.client.render;

import com.cursedtech.client.fx.FxDraw;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Small position/colour meshes. Their callers supply a non-culling alpha layer and a bounded detail budget. */
final class JogoVolcanics {
    // Inside the opening of the supplied 29.775 px head, in GeckoLib's unscaled head-local space.
    static final Vec3d VENT = new Vec3d(0, 29.54/16, -1.68/16);

    private JogoVolcanics() {}

    private static final double[][] DISC = disc();
    private static double[][] disc() {
        double[][] points = new double[11][2];
        for (int i = 0; i < points.length; i++) {
            double angle = Math.PI * 2 * i / 10;
            points[i][0] = VENT.x + Math.cos(angle)*.063;
            points[i][1] = VENT.z + Math.sin(angle)*.063;
        }
        return points;
    }

    static float plumeDetail(Matrix4f head, float quality) {
        if (!Float.isFinite(quality) || quality <= 0) return 0;
        float x = head.m30(), y = head.m31(), z = head.m32();
        float distance2 = x*x + y*y + z*z;
        if (!Float.isFinite(distance2) || distance2 >= 48*48) return 0;
        float fade = distance2 <= 24*24 ? 1f : (float)((48-Math.sqrt(distance2))/24);
        return Math.min(1f,quality)*fade;
    }

    static void crater(VertexConsumer out, Matrix4f m, double time, float heat, float detail, boolean triggered) {
        double pulse = .9 + .1*Math.sin(time*.49);
        if (triggered) {
            FxDraw.ring(out,m,VENT,0,.063,0xFFFFF3A9,0xFFFF5708,10);
        } else {
            // Opaque disc, with culling disabled in SHADE: draw one facing instead of double-writing it.
            for (int i = 1; i < DISC.length; i++) {
                vertex(out,m,VENT.x,VENT.y,VENT.z,0xFFFFF3A9);
                vertex(out,m,VENT.x,VENT.y,VENT.z,0xFFFFF3A9);
                vertex(out,m,DISC[i][0],VENT.y,DISC[i][1],0xFFFF5708);
                vertex(out,m,DISC[i-1][0],VENT.y,DISC[i-1][1],0xFFFF5708);
            }
        }
        FxDraw.cylinder(out,m,VENT,.063,.039,(.049+.103*heat)*pulse,
            ((int)(heat*135)<<24) | 0xFF7013,0x00FF3500,8);
        int embers = Math.clamp((int)(7*detail),0,7);
        for (int i=0;i<embers;i++) {
            double q = (time*(.029+.019*heat) + i*.381966) % 1;
            double a = i*2.399963 + q*1.6;
            double radius = .019 + q*q*.121;
            double x = VENT.x+radius*Math.cos(a), y = VENT.y+(.04+q*(.20+.36*heat)), z = VENT.z+radius*Math.sin(a);
            boolean smoke = i%3==0;
            double size = smoke ? .025+q*.067 : .009*(1-q*.65);
            int alpha = smoke ? (int)((triggered ? 48 : 30)*Math.sin(q*Math.PI)) : (int)((1-q)*224);
            int argb = alpha<<24 | (smoke ? 0x56434A : 0xFFB32C);
            if (triggered) {
                FxDraw.sphere(out,m,new Vec3d(x,y,z),size,argb,2,smoke ? 5 : 4,-Math.PI/2,false);
            } else {
                fleck(out,m,x,y,z,size,argb);
            }
        }
    }

    /** Three orthogonal diamonds: keep the rising silhouette from above, behind or edge-on. */
    private static void fleck(VertexConsumer out, Matrix4f m, double x, double y, double z, double r, int color) {
        vertex(out,m,x,y+r,z,color); vertex(out,m,x+r,y,z,color);
        vertex(out,m,x,y-r,z,color); vertex(out,m,x-r,y,z,color);
        vertex(out,m,x,y+r,z,color); vertex(out,m,x,y,z+r,color);
        vertex(out,m,x,y-r,z,color); vertex(out,m,x,y,z-r,color);
        vertex(out,m,x+r,y,z,color); vertex(out,m,x,y,z+r,color);
        vertex(out,m,x-r,y,z,color); vertex(out,m,x,y,z-r,color);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, double x, double y, double z, int color) {
        out.vertex(m,(float)x,(float)y,(float)z).color(color);
    }

    static void insect(VertexConsumer out, Matrix4f m, Vec3d velocity, double time, boolean detail) {
        boolean flying = velocity.lengthSquared() > .1;
        Vec3d front = flying ? velocity.normalize() : new Vec3d(Math.sin(time*.085),0,Math.cos(time*.085));
        Vec3d side = FxDraw.perp(front);
        Vec3d up = side.crossProduct(front);
        Vec3d core = new Vec3d(0,.23,0);
        Vec3d head = core.add(front.multiply(.132));
        Vec3d abdomen = core.subtract(front.multiply(.125));
        if (flying) FxDraw.beam(out,m,abdomen,front.negate(),detail ? 1.24 : .71,
            .095,.006,0xDAFFB122,0x00FF2600);
        int n = detail ? 7 : 5;
        if (detail) abdomen(out,m,core,front,side,up);
        else FxDraw.sphere(out,m,abdomen,.112,0xFFFF6210,3,n,-Math.PI/2,false);
        FxDraw.sphere(out,m,core,.101,0xFF361721,3,n,-Math.PI/2,false);
        FxDraw.sphere(out,m,head,.075,0xFF200F22,3,n,-Math.PI/2,false);
        for (int sign=-1;sign<=1;sign+=2) {
            Vec3d eye = head.add(side.multiply(.054*sign)).add(front.multiply(.049));
            FxDraw.sphere(out,m,eye,.031,0xFFFFE893,2,4,-Math.PI/2,false);
            if (detail) {
                Vec3d feeler = head.add(front.multiply(.15)).add(side.multiply(sign*.095)).add(up.multiply(.058));
                FxDraw.quad(out,m,eye,eye.add(up.multiply(.019)),feeler.add(up.multiply(.007)),feeler,
                    0xFF35101A,0xFFE55719,false);
                for (int k=-1;k<=1;k++) {
                    Vec3d leg = core.add(front.multiply(k*.058));
                    Vec3d knee = leg.add(side.multiply(sign*.14)).subtract(up.multiply(.071));
                    Vec3d toe = knee.add(front.multiply(k*.044-.037)).subtract(up.multiply(.08));
                    FxDraw.quad(out,m,leg,leg.add(up.multiply(.022)),knee.add(up.multiply(.014)),knee,0xFF361721,0xFF45101B,false);
                    FxDraw.quad(out,m,knee,knee.add(side.multiply(sign*.014)),toe,toe,0xFF45101B,0xFFC63805,false);
                }
            }
            for (int pair=0;pair<(detail ? 2 : 1);pair++) {
                double beat = Math.sin(time*1.94-pair*.76);
                Vec3d root = core.add(front.multiply(.055-.071*pair));
                Vec3d tip = root.add(side.multiply(sign*(.34-.075*pair)*(1-.26*beat*beat)))
                    .add(up.multiply(.184*beat+.041)).subtract(front.multiply(.061+.114*pair));
                FxDraw.quad(out,m,root,root.subtract(front.multiply(.059)),
                    tip.subtract(front.multiply(.087)),tip,0xFCFF9F29,0x85FFF5B4,false);
                if (detail) FxDraw.quad(out,m,root,root.subtract(front.multiply(.012)),
                    tip.subtract(front.multiply(.01)),tip,0xFFFFA535,0xFFFFDE77,false);
            }
        }
    }
    // Five chitin bands separated by incandescent folds. Local -Z follows the tail on any flight axis.
    private static final double[] TAIL = {.066, .112, .137, .161, .20, .274};
    private static final double[] WIDTH = {.049, .102, .093, .109, .094, .005};
    private static final int[] TINT = {0xFF270F1C, 0xFFFF5005, 0xFFFFDA46, 0xFF470E10, 0xFFFF6912, 0xFFFFE55E};

    private static void abdomen(VertexConsumer out, Matrix4f m, Vec3d core, Vec3d front, Vec3d side, Vec3d up) {
        Vec3d prev = side;
        for (int i=1;i<=7;i++) {
            double a = i*Math.TAU/7;
            Vec3d next = side.multiply(Math.cos(a)).add(up.multiply(Math.sin(a)));
            for (int j=0;j<TAIL.length-1;j++) {
                tailVertex(out,m,core,front,prev,j);
                tailVertex(out,m,core,front,next,j);
                tailVertex(out,m,core,front,next,j+1);
                tailVertex(out,m,core,front,prev,j+1);
            }
            prev=next;
        }
    }

    private static void tailVertex(VertexConsumer out, Matrix4f m, Vec3d c, Vec3d f, Vec3d radial, int j) {
        double d=TAIL[j], r=WIDTH[j];
        out.vertex(m, (float)(c.x-f.x*d+radial.x*r),(float)(c.y-f.y*d+radial.y*r),
            (float)(c.z-f.z*d+radial.z*r)).color(TINT[j]);
    }
}
