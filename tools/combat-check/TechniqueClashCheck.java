import com.cursedtech.combat.TechniqueClashRules;

public final class TechniqueClashCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }
    private static void near(double actual, double expected, String name) {
        check(Math.abs(actual - expected) < 0.0001, name + ": " + actual + " != " + expected);
    }
    private static TechniqueClashRules.Closest closest(
        double ax0,double ay0,double az0,double ax1,double ay1,double az1,
        double bx0,double by0,double bz0,double bx1,double by1,double bz1) {
        return TechniqueClashRules.closest(ax0,ay0,az0,ax1,ay1,az1,bx0,by0,bz0,bx1,by1,bz1);
    }
    public static void main(String[] args) {
        var crossing = closest(0,0,0, 10,0,0, 5,-5,0, 5,5,0);
        near(crossing.distanceSquared(), 0, "perpendicular segments intersect");
        near(crossing.firstT(), .5, "first crossing parameter");
        near(crossing.secondT(), .5, "second crossing parameter");
        near(crossing.x(), 5, "crossing midpoint x");
        near(crossing.y(), 0, "crossing midpoint y");
        var reversed = closest(5,-5,0, 5,5,0, 0,0,0, 10,0,0);
        near(reversed.distanceSquared(), crossing.distanceSquared(), "segment order preserves distance");
        near(reversed.firstT(), crossing.firstT(), "segment order preserves shared time");
        near(reversed.x(), crossing.x(), "segment order preserves contact point");

        var asynchronousCross = closest(0,0,0, 10,0,0, 5,-5,0, 5,0,0);
        near(asynchronousCross.distanceSquared(), 5, "geometric crossing at different times is not a clash");
        near(asynchronousCross.firstT(), .6, "time-synchronized first parameter");
        near(asynchronousCross.secondT(), .6, "time-synchronized second parameter");
        check(!TechniqueClashRules.intersects(asynchronousCross, 2), "asynchronous path crossing stays separated");

        var parallel1 = closest(0,0,0, 10,0,0, 0,1,0, 10,1,0);
        near(parallel1.distanceSquared(), 1, "parallel distance one");
        check(TechniqueClashRules.intersects(parallel1, 1), "collision radius is inclusive");
        check(!TechniqueClashRules.intersects(parallel1, .99), "outside collision radius");
        var parallel2 = closest(0,0,0, 10,0,0, 0,2,0, 10,2,0);
        near(parallel2.distanceSquared(), 4, "parallel distance two");

        var pointSegment = closest(2,1,0, 2,1,0, 0,0,0, 4,0,0);
        near(pointSegment.distanceSquared(), 1, "degenerate point to segment");
        near(pointSegment.firstT(), .5, "degenerate first parameter uses shared tick time");
        near(pointSegment.secondT(), .5, "degenerate second parameter");
        var twoPoints = closest(1,2,3, 1,2,3, 4,6,3, 4,6,3);
        near(twoPoints.distanceSquared(), 25, "two degenerate segments");

        var disjoint = closest(0,0,0, 1,0,0, 3,0,0, 2,0,0);
        near(disjoint.distanceSquared(), 1, "disjoint synchronized endpoint distance");
        near(disjoint.firstT(), 1, "first endpoint clamped");
        near(disjoint.secondT(), 1, "second endpoint clamped");

        check(!TechniqueClashRules.canClashOwners(false, false, false), "missing owner rejected");
        check(!TechniqueClashRules.canClashOwners(true, true, false), "same owner rejected");
        check(!TechniqueClashRules.canClashOwners(true, false, true), "allied owners rejected");
        check(TechniqueClashRules.canClashOwners(true, false, false), "hostile owners allowed");

        long none = Long.MIN_VALUE;
        check(TechniqueClashRules.pairAvailable(10, none, none), "fresh pair available");
        check(!TechniqueClashRules.pairAvailable(10, 10, none), "first clash suppresses duplicate");
        check(!TechniqueClashRules.pairAvailable(10, none, 10), "second clash suppresses duplicate");
        check(TechniqueClashRules.pairAvailable(11, 10, 10), "pair available next tick");
        check(!TechniqueClashRules.speedChangeDue(10,10), "winner keeps same-tick movement independent of tick order");
        check(TechniqueClashRules.speedChangeDue(10,11), "winner slows on the next world tick");
        check(TechniqueClashRules.speedChangeDue(10,12), "deferred speed change remains due");
        check(!TechniqueClashRules.speedChangeDue(Long.MIN_VALUE,12), "no pending speed change");

        near(TechniqueClashRules.scaleAfterClash(2,16,4), 1, "residual scale uses square root");
        near(TechniqueClashRules.scaleAfterClash(2,16,.1f), .35, "scale has safe minimum");
        near(TechniqueClashRules.speedMultiplier(16,4), .8875, "residual speed multiplier");
        near(TechniqueClashRules.speedMultiplier(16,16), 1, "full power keeps speed");

        var tie = TechniqueClashRules.resolve(12,12);
        check(tie.outcome()==TechniqueClashRules.Outcome.DRAW && tie.remainingPower()==0, "equal power draws");
        check(TechniqueClashRules.resolve(12,11).outcome()==TechniqueClashRules.Outcome.DRAW, "near equal power draws");
        var first = TechniqueClashRules.resolve(16,12);
        check(first.outcome()==TechniqueClashRules.Outcome.FIRST_WINS, "first stronger wins");
        near(first.remainingPower(),4,"first residual power");
        var charged = TechniqueClashRules.resolve(24,16);
        check(charged.outcome()==TechniqueClashRules.Outcome.FIRST_WINS,"stronger charged projectile wins");
        near(charged.remainingPower(),8,"charged residual power");
        var second = TechniqueClashRules.resolve(12,24);
        check(second.outcome()==TechniqueClashRules.Outcome.SECOND_WINS,"second stronger wins");
        near(second.remainingPower(),12,"second residual power");
        check(TechniqueClashRules.resolve(16,14).outcome()==TechniqueClashRules.Outcome.DRAW,"minimum tie threshold");
        check(TechniqueClashRules.resolve(16,13).outcome()==TechniqueClashRules.Outcome.FIRST_WINS,"outside tie threshold");
        check(TechniqueClashRules.resolve(100,90).outcome()==TechniqueClashRules.Outcome.DRAW,"fractional tie threshold");
        var fractional = TechniqueClashRules.resolve(100,87);
        check(fractional.outcome()==TechniqueClashRules.Outcome.FIRST_WINS,"outside fractional tie threshold");
        near(fractional.remainingPower(),13,"fractional residual power");
        check(TechniqueClashRules.resolve(Float.NaN,10).outcome()==TechniqueClashRules.Outcome.DRAW,"NaN power draws safely");
        check(TechniqueClashRules.resolve(Float.POSITIVE_INFINITY,10).outcome()==TechniqueClashRules.Outcome.DRAW,"infinite power draws safely");
        check(TechniqueClashRules.resolve(0,10).outcome()==TechniqueClashRules.Outcome.DRAW,"zero power draws safely");
        check(TechniqueClashRules.resolve(-1,10).outcome()==TechniqueClashRules.Outcome.DRAW,"negative power draws safely");

        near(TechniqueClashRules.firstLineContact(20, 8, 0, 2), 6, "beam meets front of projectile");
        near(TechniqueClashRules.firstLineContact(20, 8, 4, 2), 8, "tangent contact");
        near(TechniqueClashRules.firstLineContact(20, 1, 0, 2), 0, "beam starts inside contact radius");
        near(TechniqueClashRules.firstLineContact(6, 8, 0, 2), 6, "contact at clipped endpoint");
        check(Double.isInfinite(TechniqueClashRules.firstLineContact(5, 8, 0, 2)), "contact beyond clipped beam");
        check(Double.isInfinite(TechniqueClashRules.firstLineContact(20, -3, 0, 2)), "projectile behind beam");
        check(Double.isInfinite(TechniqueClashRules.firstLineContact(20, 8, 4.01, 2)), "outside beam radius");
        check(Double.isInfinite(TechniqueClashRules.firstLineContact(20, Double.NaN, 0, 2)), "invalid contact");
        check(Double.isInfinite(TechniqueClashRules.firstLineContact(0, 0, 0, 2)), "empty beam");
        check(TechniqueClashRules.firstLineContact(20, 8, 0, 2)
            < TechniqueClashRules.firstLineContact(20, 7, 0, .5), "order by entry, not projectile center");
        near(TechniqueClashRules.linePower(36, 12, 6, 5.99), 36, "target before clash takes initial power");
        near(TechniqueClashRules.linePower(36, 12, 6, 6), 12, "contact belongs to residual segment");
        near(TechniqueClashRules.linePower(36, 12, 6, 8), 12, "target after clash takes residual power");
        near(TechniqueClashRules.linePower(36, 0, 6, 8), 0, "stopped beam cannot damage beyond clash");
        near(TechniqueClashRules.lineTerrainEnd(51, 1.9, false), 51, "unopposed slash retains its full terrain path");
        near(TechniqueClashRules.lineTerrainEnd(17, 1.9, true), 15.1, "last slash sphere stays before a stopping contact");
        near(TechniqueClashRules.lineTerrainEnd(1, 1.9, true), 0, "close contact leaves no terrain slice");
        var slashWins = TechniqueClashRules.resolve(46, 38);
        near(slashWins.remainingPower(), 8, "World Cutting Slash beats full Maximum Fuga");
        near(TechniqueClashRules.linePower(46, slashWins.remainingPower(), 10, 8), 46, "slash damage before contact");
        near(TechniqueClashRules.linePower(46, slashWins.remainingPower(), 10, 12), 8, "slash damage after contact");
        var purpleWins = TechniqueClashRules.resolve(46, 68);
        check(purpleWins.outcome() == TechniqueClashRules.Outcome.SECOND_WINS
            && purpleWins.remainingPower() == 22, "full Maximum Purple stops World Cutting Slash");

        System.out.println("PASS " + checks + " checks");
    }
}
