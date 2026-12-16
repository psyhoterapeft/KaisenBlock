package com.cursedtech.test;

import com.cursedtech.combat.CombatRhythm;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

public class CombatRhythmTests implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cursedtech_stagger")
    public void staggerExpires(TestContext ctx){
        var pig=ctx.spawnEntity(EntityType.PIG,new BlockPos(2,1,2));
        CombatRhythm.stagger(pig,5);
        ctx.assertTrue(CombatRhythm.staggered(pig),"stagger should be active");
        ctx.waitAndRun(7,()->{
            ctx.assertTrue(!CombatRhythm.staggered(pig),"stagger should expire");
            ctx.complete();
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cursedtech_counter")
    public void counterIsTargetBoundAndSingleUse(TestContext ctx){
        var p=FakePlayer.get(ctx.getWorld());
        var a=ctx.spawnEntity(EntityType.PIG,new BlockPos(2,1,2));
        var b=ctx.spawnEntity(EntityType.PIG,new BlockPos(3,1,2));
        CombatRhythm.armCounter(p,a);
        ctx.assertTrue(!CombatRhythm.consumeCounter(p,b),"wrong target");
        ctx.assertTrue(CombatRhythm.consumeCounter(p,a),"correct target");
        ctx.assertTrue(!CombatRhythm.consumeCounter(p,a),"counter consumed");
        ctx.complete();
    }
}
