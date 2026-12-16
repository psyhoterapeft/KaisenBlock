package com.cursedtech.item;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Playful Cloud: three-section staff with huge knockback. */
public class PlayfulCloudItem extends SwordItem {
    public PlayfulCloudItem(Item.Settings settings) {
        super(ToolMaterials.NETHERITE, settings.attributeModifiers(SwordItem.createAttributeModifiers(ToolMaterials.NETHERITE, 6, -2.8f)));
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (target.getWorld() instanceof ServerWorld sw) {
            Tech.knockFrom(target, attacker.getPos(), 1.8, 0.5);
            Vec3d c = target.getPos().add(0, target.getHeight() * 0.5, 0);
            Fx.send(sw, Fx.RING, c, 0xFF4040, 3f, 10);
            Fx.shake(sw, c, 1f, 6, 8);
            Tech.sound(sw, c, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.6f);
        }
        return super.postHit(stack, target, attacker);
    }

    @Override
    public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.cursedtech.playful_cloud.desc").formatted(Formatting.GRAY));
    }
}
