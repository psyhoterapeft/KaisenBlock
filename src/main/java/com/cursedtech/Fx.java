package com.cursedtech;

import com.cursedtech.net.FxPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/** Server-side helper that sends visual effects to nearby clients. */
public final class Fx {
    public static final int SPHERE = 0;
    public static final int RING = 1;
    public static final int DOME = 2;
    public static final int BEAM = 3;
    public static final int SLASH = 4;
    public static final int BOLTS = 5;
    public static final int FLASH = 6;
    public static final int SHAKE = 7;
    public static final int REMOVE = 8;
    public static final int PILLAR = 9;
    public static final int SPIRAL = 10;
    /** Ring spreading across a barrier from a hit (dir = surface normal, scale = dome radius, id = dome id). */
    public static final int RIPPLE = 11;
    public static final int BOLT = 12;
    /** Advances a persistent territory's scenery at the moment of its server-side strike. */
    public static final int DOMAIN_PULSE = 13;
    /** Beam with an explicit reach vector and gameplay radius. */
    public static final int WIDE_BEAM = 14;
    /** Optional shader enhancement, ignored by older clients. */
    public static final int PURPLE_CHARGE = 15;
    /** Compact spatial incision during World Cutting Slash windup. */
    public static final int WORLD_SLASH_CHARGE = 16;
    /** Character-specific awakening: dir.x = profile, dir.y = entity id; transient only. */
    public static final int CHARACTER_AWAKEN = 17;
    public static final int DISMANTLE_CUT = 18;
    public static final int CLEAVE_CUT = 19;
    /** Shadow opening/closing/burst/wake. dir.x encodes the visual phase. */
    public static final int SHADOW_FLOW = 20;
    public static final int PHYSICAL_IMPACT = 21;
    public static final int DASH_WAKE = 22;
    public static final int YUTA_TRACE = 23;
    public static final int YUTA_AURA = 24;
    /** Client-only short pause of our two player animation layers. */
    public static final int HITSTOP = 25;
    /** Simple Domain state: id is the owner's entity id, duration 0 ends the visual. */
    public static final int SIMPLE_DOMAIN = 26;
    /** Budgeted Simple Domain ripple: color carries the owner's entity id. */
    public static final int SIMPLE_DOMAIN_RIPPLE = 27;
    /** Blink endpoints share one transient event. Direction carries the full teleport displacement. */
    public static final int BLINK_TRACE = 28;
    /** The incoming side of a projectile blocked by Gojo's passive. */
    public static final int INFINITY_IMPACT = 29;
    /** Domain intersection circle. Direction is its normal, color packs the two palettes. */
    public static final int DOMAIN_CLASH = 30;
    public static final int CREATURE_HIT = 31;
    /** Fixed danger boundary. id persists until REMOVE; dx = elapsed server ticks on replay. */
    public static final int ERUPTION_WARNING = 32;
    public static final int METEOR_WARNING = 33;
    /** Local technique accent: packed semantic profile/phase in color, no new payload. */
    public static final int TECHNIQUE_PHASE = 36;

    /** Returns zero on refusal. A caller must not commit an attack without a marker. */
    public static int warning(ServerWorld world, int type, Vec3d site, float radius, int duration) {
        return com.cursedtech.vfx.ImpactWarnings.start(world, type, site, radius, duration);
    }

    public static void replayWarning(ServerPlayerEntity player, int id) {
        com.cursedtech.vfx.ImpactWarnings.replay(player, id);
    }

    public static boolean isWarningActive(ServerWorld world, int id) {
        return com.cursedtech.vfx.ImpactWarnings.active(world, id);
    }

    public static void cancelWarning(ServerWorld world, int id) {
        com.cursedtech.vfx.ImpactWarnings.cancel(world, id);
    }

    public static void creatureHit(ServerWorld world, Entity attacker, LivingEntity target, int color, float size) {
        Vec3d center = target.getBoundingBox().getCenter();
        Vec3d offset = center.subtract(attacker.getBoundingBox().getCenter());
        Vec3d axis = offset.lengthSquared() < 1.0E-6 ? Tech.look(attacker) : offset.normalize();
        double surface = Math.min(target.getWidth() * 0.55, offset.length() * 0.5);
        send(world, CREATURE_HIT, center.subtract(axis.multiply(surface)), axis, color, size, 8, 0);
    }
    public static void hitstop(ServerPlayerEntity attacker,net.minecraft.entity.LivingEntity target,int ticks){
        if(ticks<=0 || attacker.getWorld()!=target.getWorld())return;
        send(attacker.getServerWorld(),HITSTOP,target.getPos(),new Vec3d(attacker.getId(),target.getId(),0),0,1,Math.min(2,ticks),0);
    }
    public static void yutaAura(ServerWorld w,Vec3d pos,int color,float size,int duration,int phase){
        send(w,YUTA_AURA,pos,new Vec3d(phase,0,0),color,size,duration,0);
    }
    public static void punchImpact(ServerWorld w,Vec3d pos,Vec3d direction,int color,float size,int duration){
        send(w,PHYSICAL_IMPACT,pos,direction,color,size,duration,0);
    }
    public static void shadow(ServerWorld w,Vec3d pos,int color,float radius,int duration,int phase){
        send(w,SHADOW_FLOW,pos,new Vec3d(phase,0,0),color,radius,duration,0);
    }

    private static int nextId = 1;

    private Fx() {}

    /** Optional Fuga rendering profile in the otherwise unused direction of radial effects.
     * Older clients ignore this vector for SPHERE, RING and PILLAR and keep their original visuals. */
    public static void fuga(ServerWorld world, int type, Vec3d pos, int color, float scale, int duration) {
        send(world,type,pos,com.cursedtech.vfx.EffectProfile.FUGA.radial,color,scale,duration,0);
    }

    public static int newId() {
        if (nextId == 0) nextId++; // Zero denotes an untracked or refused effect.
        return nextId++;
    }

    private static FxPayload payload(int type, Vec3d pos, Vec3d dir, int color, float scale, int duration, int id) {
        return new FxPayload(type, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z,
            color, scale, duration, id);
    }

    public static void send(ServerWorld world, int type, Vec3d pos, Vec3d dir, int color, float scale, int duration, int id) {
        if (!com.cursedtech.vfx.VfxEngine.admit(world, type, id)) return;
        FxPayload payload = payload(type, pos, dir, color, scale, duration, id);
        double range = 160 + com.cursedtech.vfx.VfxEngine.extent(type, scale, dir);
        for (ServerPlayerEntity p : world.getPlayers()) {
            if (p.squaredDistanceTo(pos) < range * range) ServerPlayNetworking.send(p, payload);
        }
    }

    public static void send(ServerWorld world, int type, Vec3d pos, int color, float scale, int duration) {
        send(world, type, pos, Vec3d.ZERO, color, scale, duration, 0);
    }

    public static void wideBeam(ServerWorld world, Vec3d from, Vec3d to, int color, float radius, int duration) {
        send(world, WIDE_BEAM, from, to.subtract(from), color, radius, duration, 0);
    }

    /** Sends an effect to every player in the world regardless of distance (used for persistent domains). */
    public static void sendAll(ServerWorld world, int type, Vec3d pos, Vec3d dir, int color, float scale, int duration, int id) {
        FxPayload payload = payload(type, pos, dir, color, scale, duration, id);
        for (ServerPlayerEntity p : world.getPlayers()) ServerPlayNetworking.send(p, payload);
    }

    /** Sends an effect to a single player (late joiners, dimension changes). */
    public static void sendTo(ServerPlayerEntity p, int type, Vec3d pos, Vec3d dir, int color, float scale, int duration, int id) {
        ServerPlayNetworking.send(p, payload(type, pos, dir, color, scale, duration, id));
    }

    /** Ends a persistent effect for everyone; domes play their shatter animation (scale 1 = animate). */
    public static void remove(ServerWorld world, int id) {
        FxPayload payload = new FxPayload(REMOVE, 0, 0, 0, 0, 0, 0, 0, 1f, 0, id);
        for (ServerPlayerEntity p : world.getPlayers()) ServerPlayNetworking.send(p, payload);
    }

    /** Removes a persistent effect for one player only (e.g. when they leave the dimension). */
    public static void removeFor(ServerPlayerEntity p, int id) {
        ServerPlayNetworking.send(p, new FxPayload(REMOVE, 0, 0, 0, 0, 0, 0, 0, 0, 0, id));
    }

    public static void shake(ServerWorld world, Vec3d pos, float intensity, int duration, double radius) {
        for (ServerPlayerEntity p : world.getPlayers()) {
            double d = Math.sqrt(p.squaredDistanceTo(pos));
            if (d < radius) {
                float k = (float) (intensity * (1.0 - d / radius * 0.7));
                ServerPlayNetworking.send(p, new FxPayload(SHAKE, 0, 0, 0, 0, 0, 0, 0, k, duration, 0));
            }
        }
    }

    public static void flash(ServerPlayerEntity p, int color, float alpha) {
        ServerPlayNetworking.send(p, new FxPayload(FLASH, 0, 0, 0, 0, 0, 0, color, Math.min(0.4f, alpha), 10, 0));
    }

    public static void flashArea(ServerWorld world, Vec3d pos, double radius, int color, float alpha) {
        for (ServerPlayerEntity p : world.getPlayers()) {
            if (p.squaredDistanceTo(pos) < radius * radius) flash(p, color, alpha);
        }
    }
}
