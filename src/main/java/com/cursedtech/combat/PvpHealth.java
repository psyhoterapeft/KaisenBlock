package com.cursedtech.combat;

import com.cursedtech.ability.CharacterDef;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** Stable additive attribute modifier; preserve health percentage on migration/character switch. */
public final class PvpHealth {
    private static final Identifier ID=Identifier.of("cursedtech","pvp_health");
    private PvpHealth(){}
    public static void apply(ServerPlayerEntity p,CharacterDef def){
        if(!p.isAlive())return;
        var attribute=p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if(attribute==null)return;
        double bonus=PvpBalance.health(def==null?"":def.id())-20;
        var old=attribute.getModifier(ID);
        if(old!=null&&old.value()==bonus)return;
        float fraction=p.getMaxHealth()>0?p.getHealth()/p.getMaxHealth():1;
        if(old!=null)attribute.removeModifier(ID);
        attribute.addPersistentModifier(new EntityAttributeModifier(ID,bonus,EntityAttributeModifier.Operation.ADD_VALUE));
        p.setHealth(Math.max(.01f,Math.min(p.getMaxHealth(),fraction*p.getMaxHealth())));
    }
}
