package com.cursedtech.combat;

import com.cursedtech.Tech;
import com.cursedtech.Scheduler;
import com.cursedtech.domain.DomainManager;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import java.util.WeakHashMap;

/** Server-only, bounded terrain damage. Entity damage is kept in CombatSystem. */
public final class DestructionEngine {
    public enum Profile {
        BLUE(6, false), RED(12, false), PURPLE(50, false),
        DISMANTLE(6, false), CLEAVE(8, false), WORLD_SLASH(50, false),
        FUGA(30, false), SHRINE(12, false), NUE(2, false),
        SHADOW(1.5f, false), BLACK_FLASH(5, false), DIVERGENT(2.5f, false),
        COMBO(2, false), KATANA(3, false), YUTA_SLASH(4, false), RIKA_BEAM(12, false),
        FIRE(1.5f, false), MELEE_IMPACT(1.5f,false);
        final float hardness;
        final boolean drops;
        Profile(float hardness, boolean drops){this.hardness=hardness;this.drops=drops;}
    }
    private static final int MAX_CHANGES=640, MAX_CHECKS=24000;
    private static final WeakHashMap<ServerWorld,Budget> BUDGETS=new WeakHashMap<>();
    private static final class Budget {long tick=Long.MIN_VALUE;int changes,checks;}
    private DestructionEngine(){}
    private static Budget budget(ServerWorld w){
        Budget b=BUDGETS.computeIfAbsent(w,k->new Budget());
        if(b.tick!=w.getTime()){b.tick=w.getTime();b.changes=0;b.checks=0;}
        return b;
    }
    public static boolean permitted(ServerWorld w,BlockPos pos,BlockState state,Entity owner,Vec3d origin,float hardness){
        if(!Tech.griefing(w)||!w.isInBuildLimit(pos)||!w.getWorldBorder().contains(pos)
            ||!w.getChunkManager().isChunkLoaded(pos.getX()>>4,pos.getZ()>>4)
            ||state.isAir()||state.hasBlockEntity()||!state.getFluidState().isEmpty())return false;
        float h=state.getHardness(w,pos);
        if(h<0||h>hardness||!Float.isFinite(h))return false;
        if(owner instanceof PlayerEntity player&&!w.canPlayerModifyAt(player,pos))return false;
        return !DomainManager.blockProjectile(w,origin,Vec3d.ofCenter(pos),null,0f);
    }
    public static boolean block(ServerWorld w,Entity owner,Vec3d origin,BlockPos pos,Profile profile){
        return block(w,owner,origin,pos,profile.hardness,profile.drops);
    }
    private static boolean block(ServerWorld w,Entity owner,Vec3d origin,BlockPos pos,float hardness,boolean drops){
        Budget b=budget(w);
        if(b.changes>=MAX_CHANGES||b.checks>=MAX_CHECKS)return false;
        b.checks++;
        if(!Tech.griefing(w)||!w.isInBuildLimit(pos)||!w.getChunkManager().isChunkLoaded(pos.getX()>>4,pos.getZ()>>4))return false;
        BlockState state=w.getBlockState(pos);
        if(!permitted(w,pos,state,owner,origin,hardness))return false;
        // Direct cuts remove blocks without spawning drops or triggering a vanilla TNT explosion.
        boolean changed=drops?w.breakBlock(pos,true,owner,512):w.removeBlock(pos,false);
        if(changed){
            b.changes++;
            // Sparse, real block fragments: no falling-block entities or additional block changes.
            if(b.changes%14==1)Tech.particle(w,new net.minecraft.particle.BlockStateParticleEffect(
                net.minecraft.particle.ParticleTypes.BLOCK,state),Vec3d.ofCenter(pos),4,.24,.13);
        }
        return changed;
    }
    public static int sphere(ServerWorld w,Entity owner,Vec3d center,double radius,Profile profile){
        return sphere(w,owner,center,radius,profile.hardness,profile.drops);
    }
    public static int sphere(ServerWorld w,Entity owner,Vec3d center,double radius,float hardness,boolean drops){
        if(!Tech.griefing(w)||!Double.isFinite(radius)||radius<=0)return 0;
        radius=Math.min(12,radius);
        if(owner!=null&&DomainManager.blockProjectile(w,owner.getPos(),center,null,0f))return 0;
        int n=0;
        BlockPos min=BlockPos.ofFloored(center.x-radius,center.y-radius,center.z-radius);
        BlockPos max=BlockPos.ofFloored(center.x+radius,center.y+radius,center.z+radius);
        for(BlockPos pos:BlockPos.iterate(min,max)){
            if(Vec3d.ofCenter(pos).squaredDistanceTo(center)>radius*radius)continue;
            if(block(w,owner,center,pos,hardness,drops))n++;
            Budget b=budget(w);if(b.changes>=MAX_CHANGES||b.checks>=MAX_CHECKS)break;
        }
        return n;
    }
    /** Swept segment, no gaps between projectile ticks. Bounds traversal by sampled local spheres. */
    public static void trail(ServerWorld w,Entity owner,Vec3d from,Vec3d to,double radius,Profile profile){
        if(!Tech.griefing(w))return;
        double length=from.distanceTo(to);
        int steps=Math.max(1,Math.min(96,(int)Math.ceil(length/Math.max(.7,radius*.65))));
        for(int i=0;i<=steps;i++){
            Vec3d center=from.lerp(to,i/(double)steps);
            if(DomainManager.blockProjectile(w,from,center,null,0f))break;
            cutSphere(w,center,radius,profile.hardness,profile.drops,owner,from);
            Budget b=budget(w);if(b.changes>=MAX_CHANGES||b.checks>=MAX_CHECKS)break;
        }
    }
    // A projectile may be far from its caster; use the actual segment origin for barriers, owner for permissions.
    private static void cutSphere(ServerWorld w,Vec3d center,double radius,float hardness,boolean drops,Entity owner,Vec3d origin){
        BlockPos min=BlockPos.ofFloored(center.x-radius,center.y-radius,center.z-radius);
        BlockPos max=BlockPos.ofFloored(center.x+radius,center.y+radius,center.z+radius);
        for(BlockPos pos:BlockPos.iterate(min,max)){
            if(Vec3d.ofCenter(pos).squaredDistanceTo(center)>radius*radius)continue;
            block(w,owner,origin,pos,hardness,drops);
            Budget b=budget(w);if(b.changes>=MAX_CHANGES||b.checks>=MAX_CHECKS)return;
        }
    }
    /** Impact-centered burst without needing the projectile's caster to remain alive or nearby. */
    public static void impact(ServerWorld w,Entity owner,Vec3d center,double radius,Profile profile){
        if(Tech.griefing(w))cutSphere(w,center,radius,profile.hardness,profile.drops,owner,center);
    }
    /** Fuga's crater and upward column are released in slices over nine ticks, not one huge block loop. */
    public static void fuga(ServerWorld w,Entity owner,Vec3d center){
        if(!Tech.griefing(w))return;
        BlockPos anchor=BlockPos.ofFloored(center);
        for(int y=-5;y<=15;y++){
            final int dy=y;
            int delay=y<=0?1+(-y)/2:2+y/2;
            Scheduler.later(delay,()->{
                if(!Tech.griefing(w))return;
                double radius=dy<=0?7.5*Math.sqrt(Math.max(0,1-Math.pow(dy/5.5,2))):
                    5.2*(1-dy/19.0)+.65*Math.sin(dy*.42);
                int r=(int)Math.ceil(radius);
                int removed=0;
                for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
                    double noise=.86+.14*Math.sin(dx*12.9898+dz*78.233+dy*17.31);
                    if(dx*dx+dz*dz>radius*radius*noise)continue;
                    if(block(w,owner,center,anchor.add(dx,dy,dz),Profile.FUGA))removed++;
                }
                if(dy>0&&removed>0) {
                    Vec3d top=Vec3d.ofCenter(anchor.up(dy));
                    Tech.particle(w,net.minecraft.particle.ParticleTypes.FLAME,top,Math.min(18,removed),radius*.35,.14);
                    Tech.particle(w,net.minecraft.particle.ParticleTypes.LARGE_SMOKE,top,Math.min(8,removed),radius*.25,.09);
                }
            });
        }
    }
}
