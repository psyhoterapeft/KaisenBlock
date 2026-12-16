package com.cursedtech.combat;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.entity.CursedSpiritEntity;
import com.cursedtech.entity.JogoEntity;
import com.cursedtech.entity.TechniqueProjectileEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Resolves hostile technique clashes on the server before the current attack applies damage. */
public final class TechniqueClashEngine {
    // Covers the fastest current projectile step plus the largest combined clash radii.
    private static final double SEARCH_MARGIN = 6.25;
    private static final double CONTACT_TOLERANCE = 0.15;

    private record Candidate(TechniqueProjectileEntity projectile,
                             TechniqueClashRules.Closest closest) {}

    public record LineClash(double distance, float remainingPower) {}
    public record LineRelease(ServerWorld world, LivingEntity owner, Vec3d from, Vec3d to,
                              double radius,float power,int color,boolean piercesBlocks,
                              java.util.function.BooleanSupplier valid,
                              java.util.function.Consumer<LineClash> finish) {}
    private record ProjectileContact(TechniqueProjectileEntity projectile,double distance) {}
    private static final java.util.List<LineRelease> LINES=new java.util.ArrayList<>();

    public static void enqueueLine(LineRelease release) { LINES.add(release); }
    public static void clearLines() { LINES.clear(); }

    private static LineClashRules.Point point(Vec3d v){return new LineClashRules.Point(v.x,v.y,v.z);}
    private static Vec3d vec(LineClashRules.Point p){return new Vec3d(p.x(),p.y(),p.z());}
    private static Vec3d at(LineRelease l,double distance){
        return l.from.add(l.to.subtract(l.from).normalize().multiply(distance));
    }

    /** All fixed windup releases in this scheduler tick are collected before any line hits. */
    public static void flushLines() {
        if(LINES.isEmpty())return;
        var batch=new java.util.ArrayList<>(LINES);
        LINES.clear();
        batch.removeIf(l->!l.valid.getAsBoolean());
        batch.sort(java.util.Comparator.comparing(l->l.owner.getUuid()));
        var results=new LineClash[batch.size()];
        var nearest=new double[batch.size()];
        var candidates=new java.util.ArrayList<LineClashRules.Pair>();
        for(int i=0;i<batch.size();i++){
            var a=batch.get(i);
            var p=findProjectile(a.world,a.owner,a.from,a.to,a.radius,a.piercesBlocks);
            nearest[i]=p==null?Double.POSITIVE_INFINITY:p.distance;
            for(int j=i+1;j<batch.size();j++){
                var b=batch.get(j);
                if(a.world!=b.world||a.piercesBlocks==b.piercesBlocks||!hostileOwners(a.world,a.owner,b.owner)
                    ||a.owner.isTeammate(b.owner)||b.owner.isTeammate(a.owner))continue;
                if(!new Box(a.from,a.to).expand(a.radius+b.radius+CONTACT_TOLERANCE).intersects(new Box(b.from,b.to).expand(.01)))continue;
                var hit=LineClashRules.contact(point(a.from),point(a.to),point(b.from),point(b.to),a.radius+b.radius+CONTACT_TOLERANCE);
                if(hit==null)continue;
                Vec3d pa=at(a,hit.firstDistance()),pb=at(b,hit.secondDistance());
                if(pa.squaredDistanceTo(pb)>1e-8){
                    if(DomainManager.blockProjectile(a.world,pa,pb,a.owner,0f)
                        ||DomainManager.blockProjectile(a.world,pb,pa,b.owner,0f))continue;
                    var beam=a.piercesBlocks?b:a;
                    if(a.world.raycast(new RaycastContext(pa,pb,
                        RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,beam.owner)).getType()==HitResult.Type.BLOCK)continue;
                }
                candidates.add(new LineClashRules.Pair(i,j,hit));
            }
        }
        for(var pair:LineClashRules.match(batch.size(),candidates,nearest)){
            var a=batch.get(pair.first());var b=batch.get(pair.second());
            var result=LineClashRules.resolvePair(a.power,b.power);
            results[pair.first()]=new LineClash(pair.contact().firstDistance(),result.first());
            results[pair.second()]=new LineClash(pair.contact().secondDistance(),result.second());
            playClash(a.world,vec(pair.contact().midpoint()),a.to.subtract(a.from).normalize()
                .subtract(b.to.subtract(b.from).normalize()),blend(a.color,b.color),a.power+b.power);
        }
        // Resolve projectile contacts before applying any line damage. The old one-contact budget remains.
        for(int i=0;i<batch.size();i++){
            if(results[i]!=null)continue;
            var l=batch.get(i);
            results[i]=resolveLine(l.world,l.owner,l.from,l.to,l.radius,l.power,l.color,l.piercesBlocks);
        }
        for(int i=0;i<batch.size();i++){
            try{batch.get(i).finish.accept(results[i]);}
            catch(RuntimeException e){com.cursedtech.CursedTech.LOGGER.error("Line release failed",e);}
        }
    }

    private TechniqueClashEngine() {}

    /** Returns true only when the current projectile is discarded by this clash. */
    public static boolean resolve(TechniqueProjectileEntity current, ServerWorld world, Vec3d from, Vec3d to) {
        long tick = world.getTime();
        if (current.getLastClashTick() == tick) return false;
        current.recordClashSegment(from, to, tick);

        Entity owner = current.getOwner();
        if (owner == null || owner.getWorld() != world) return false;

        Box search = new Box(
            Math.min(from.x, to.x), Math.min(from.y, to.y), Math.min(from.z, to.z),
            Math.max(from.x, to.x), Math.max(from.y, to.y), Math.max(from.z, to.z)
        ).expand(SEARCH_MARGIN);

        Candidate nearest = null;
        double nearestT = Double.POSITIVE_INFINITY;
        for (TechniqueProjectileEntity other : world.getEntitiesByClass(
            TechniqueProjectileEntity.class, search, projectile -> projectile != current && !projectile.isRemoved()
        )) {
            if (!TechniqueClashRules.pairAvailable(tick, current.getLastClashTick(), other.getLastClashTick())) continue;
            Entity otherOwner = other.getOwner();
            if (!hostileOwners(world, owner, otherOwner)) continue;

            boolean movedThisTick = other.getClashSegmentTick() == tick;
            if (!movedThisTick && other.expiresNextTick()) continue;
            Vec3d otherFrom = movedThisTick ? other.getClashSegmentStart() : other.getPos();
            Vec3d otherTo = movedThisTick ? other.getClashSegmentEnd() : other.getPos().add(other.getVelocity());

            // A projectile stopped by a domain barrier cannot clash on the far side of it.
            if (DomainManager.blockProjectile(world, otherFrom, otherTo, otherOwner, 0f)) continue;

            TechniqueClashRules.Closest closest = TechniqueClashRules.closest(
                from.x, from.y, from.z, to.x, to.y, to.z,
                otherFrom.x, otherFrom.y, otherFrom.z, otherTo.x, otherTo.y, otherTo.z
            );
            double radius = current.getClashRadius() + other.getClashRadius() + CONTACT_TOLERANCE;
            if (!TechniqueClashRules.intersects(closest, radius)) continue;

            Vec3d currentContact = from.lerp(to, closest.firstT());
            Vec3d otherContact = otherFrom.lerp(otherTo, closest.secondT());
            if (blockedBefore(world, current, from, currentContact)
                || blockedBefore(world, other, otherFrom, otherContact)
                || blockedByImpactTargetBefore(world, current, from, currentContact)
                || blockedByImpactTargetBefore(world, other, otherFrom, otherContact)) continue;

            if (closest.firstT() < nearestT) {
                nearestT = closest.firstT();
                nearest = new Candidate(other, closest);
            }
        }
        if (nearest == null) return false;

        TechniqueProjectileEntity other = nearest.projectile();
        if (!TechniqueClashRules.pairAvailable(tick, current.getLastClashTick(), other.getLastClashTick())) return false;
        current.markClash(tick);
        other.markClash(tick);

        TechniqueClashRules.Result result = TechniqueClashRules.resolve(
            current.getClashPower(), other.getClashPower()
        );
        playClash(world, current, other, nearest.closest());

        return switch (result.outcome()) {
            case DRAW -> {
                current.discard();
                other.discard();
                yield true;
            }
            case FIRST_WINS -> {
                current.weakenAfterClash(result.remainingPower(), tick);
                other.discard();
                yield false;
            }
            case SECOND_WINS -> {
                other.weakenAfterClash(result.remainingPower(), tick);
                current.discard();
                yield true;
            }
        };
    }

    /** One contact per instantaneous line release, using projectile positions at the cast. */
    public static LineClash resolveLine(ServerWorld world, LivingEntity owner, Vec3d from, Vec3d to,
                                        double radius, float power, int lineColor, boolean piercesBlocks) {
        var contact=findProjectile(world,owner,from,to,radius,piercesBlocks);
        if(contact==null)return null;
        TechniqueProjectileEntity nearest=contact.projectile;
        double nearestDistance=contact.distance;
        Vec3d direction=to.subtract(from).normalize();
        long tick=world.getTime();
        nearest.markClash(tick);
        float projectilePower = nearest.getClashPower();
        TechniqueClashRules.Result result = TechniqueClashRules.resolve(power, projectilePower);
        playClash(world, from.add(direction.multiply(nearestDistance)), direction.subtract(nearest.getVelocity()),
            blend(lineColor, color(nearest.getKind())), power + projectilePower);
        if (result.outcome() == TechniqueClashRules.Outcome.SECOND_WINS) {
            nearest.weakenAfterClash(result.remainingPower(), tick);
        } else {
            nearest.discard();
        }
        float remainingPower = result.outcome() == TechniqueClashRules.Outcome.FIRST_WINS ? result.remainingPower() : 0f;
        return new LineClash(nearestDistance, remainingPower);
    }

    private static ProjectileContact findProjectile(ServerWorld world, LivingEntity owner, Vec3d from, Vec3d to,
                                                    double radius,boolean piercesBlocks) {
        double length = from.distanceTo(to);
        if (length < 0.05) return null;
        Vec3d direction = to.subtract(from).multiply(1.0 / length);
        long tick = world.getTime();
        TechniqueProjectileEntity nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (TechniqueProjectileEntity projectile : world.getEntitiesByClass(TechniqueProjectileEntity.class,
                new Box(from, to).expand(radius + SEARCH_MARGIN),
                entity -> !entity.isRemoved() && entity.getLastClashTick() != tick)) {
            if (!hostileOwners(world, owner, projectile.getOwner())) continue;
            Vec3d position = projectile.getPos();
            Vec3d offset = position.subtract(from);
            double projection = offset.dotProduct(direction);
            double distance = TechniqueClashRules.firstLineContact(length, projection,
                offset.subtract(direction.multiply(projection)).lengthSquared(),
                radius + projectile.getClashRadius() + CONTACT_TOLERANCE);
            if (!Double.isFinite(distance) || distance > nearestDistance
                || (distance == nearestDistance && nearest != null && projectile.getId() >= nearest.getId())) continue;
            if (DomainManager.blockProjectile(world, from, position, owner, 0f)
                || !piercesBlocks && world.raycast(new RaycastContext(from, position, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, owner)).getType() == HitResult.Type.BLOCK) continue;
            nearest = projectile;
            nearestDistance = distance;
        }
        return nearest == null ? null : new ProjectileContact(nearest,nearestDistance);

    }

    private static boolean hostileOwners(ServerWorld world, Entity owner, Entity other) {
        boolean hasOwners = other != null && other.getWorld() == world;
        boolean sameOwner = hasOwners && owner.getUuid().equals(other.getUuid());
        boolean allied = hasOwners && (Tech.isAlly(owner, other) || Tech.isAlly(other, owner)
            || (owner instanceof JogoEntity && other instanceof CursedSpiritEntity)
            || (other instanceof JogoEntity && owner instanceof CursedSpiritEntity));
        return TechniqueClashRules.canClashOwners(hasOwners, sameOwner, allied);
    }

    private static boolean blockedBefore(ServerWorld world, TechniqueProjectileEntity projectile,
                                         Vec3d from, Vec3d contact) {
        int kind = projectile.getKind();
        if (kind == TechniqueProjectileEntity.PURPLE || from.squaredDistanceTo(contact) < 1.0E-10) return false;
        var hit = world.raycast(new RaycastContext(from, contact, RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE, projectile));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        if (kind == TechniqueProjectileEntity.SLASH || kind == TechniqueProjectileEntity.KATANA) {
            DestructionEngine.Profile profile = kind == TechniqueProjectileEntity.SLASH
                ? DestructionEngine.Profile.DISMANTLE : DestructionEngine.Profile.KATANA;
            return !DestructionEngine.permitted(world, hit.getBlockPos(), world.getBlockState(hit.getBlockPos()),
                projectile.getOwner(), from, profile.hardness);
        }
        return true;
    }

    /** Skip clashes that would be pre-empted by a first impact or a limited projectile's third living hit. */
    private static boolean blockedByImpactTargetBefore(ServerWorld world, TechniqueProjectileEntity projectile,
                                                        Vec3d from, Vec3d contact) {
        int kind = projectile.getKind();
        boolean singleImpact = kind == TechniqueProjectileEntity.RED || kind == TechniqueProjectileEntity.FIRE_ARROW
            || kind == TechniqueProjectileEntity.FIRE;
        boolean limitedPierce = kind == TechniqueProjectileEntity.SLASH || kind == TechniqueProjectileEntity.KATANA;
        if (!singleImpact && !limitedPierce) return false;
        Entity owner = projectile.getOwner();
        Box path = new Box(
            Math.min(from.x, contact.x), Math.min(from.y, contact.y), Math.min(from.z, contact.z),
            Math.max(from.x, contact.x), Math.max(from.y, contact.y), Math.max(from.z, contact.z)
        ).expand(4.0);
        int hitCount = projectile.getHitCount();
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, path, entity ->
            entity.isAlive() && !entity.isSpectator() && entity != owner && !Tech.isAlly(owner, entity)
                && !(owner instanceof JogoEntity && entity instanceof CursedSpiritEntity))) {
            if (projectile.hasHitTarget(target.getUuid())) continue;
            Vec3d center = target.getPos().add(0, target.getHeight() * 0.5, 0);
            double radius = projectile.getClashRadius() + target.getWidth() * 0.5 + target.getHeight() * 0.3;
            if (Tech.distToSegment(center, from, contact) > radius) continue;
            if (world.raycast(new RaycastContext(from, center, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, projectile)).getType() == HitResult.Type.BLOCK) continue;
            if (singleImpact || ++hitCount >= 3) return true;
        }
        return false;
    }

    private static void playClash(ServerWorld world, TechniqueProjectileEntity first,
                                  TechniqueProjectileEntity second, TechniqueClashRules.Closest closest) {
        Vec3d at = new Vec3d(closest.x(), closest.y(), closest.z());
        Vec3d axis = first.getVelocity().subtract(second.getVelocity());
        playClash(world, at, axis, blend(color(first.getKind()), color(second.getKind())),
            first.getClashPower() + second.getClashPower());
    }

    private static void playClash(ServerWorld world, Vec3d at, Vec3d axis, int color, float power) {
        if (axis.lengthSquared() < 1.0E-6) axis = new Vec3d(0, 1, 0);
        else axis = axis.normalize();

        float strength = Math.min(1f, power / 60f);
        Fx.send(world, Fx.RING, at, color, 0.9f + strength * 1.1f, 10);
        Fx.send(world, Fx.BOLTS, at, axis, color, 1.2f + strength * 1.8f, 8, 0);
        Fx.send(world, Fx.FLASH, at, color, 0.45f + strength * 0.4f, 5);
        Fx.shake(world, at, 0.25f + strength * 0.5f, 5, 14);
        com.cursedtech.audio.AudioEngine.impact(world, at, "clash");
    }

    private static int color(int kind) {
        return switch (kind) {
            case TechniqueProjectileEntity.RED -> 0xFF2A3A;
            case TechniqueProjectileEntity.PURPLE -> 0xA040FF;
            case TechniqueProjectileEntity.SLASH -> 0xE0303A;
            case TechniqueProjectileEntity.FIRE_ARROW, TechniqueProjectileEntity.FIRE -> 0xFF7A1A;
            case TechniqueProjectileEntity.KATANA -> 0xFFFFFF;
            default -> 0xA9C8FF;
        };
    }

    private static int blend(int first, int second) {
        int r = (((first >> 16) & 255) + ((second >> 16) & 255)) / 2;
        int g = (((first >> 8) & 255) + ((second >> 8) & 255)) / 2;
        int b = ((first & 255) + (second & 255)) / 2;
        return (r << 16) | (g << 8) | b;
    }
}
