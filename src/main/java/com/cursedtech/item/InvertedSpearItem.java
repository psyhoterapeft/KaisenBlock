package com.cursedtech.item;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.state.PlayerStates;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Inverted Spear of Heaven: blocks techniques of the target for 3 seconds and breaks domains. */
public class InvertedSpearItem extends SwordItem {
    public InvertedSpearItem(Item.Settings settings) {
        super(ToolMaterials.NETHERITE, settings.attributeModifiers(SwordItem.createAttributeModifiers(ToolMaterials.NETHERITE, 3, -2.4f)));
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (target.getWorld() instanceof ServerWorld sw) {
            if (target instanceof ServerPlayerEntity tp) {
                PlayerStates.get(tp).lock = 60;
                tp.sendMessage(Text.translatable("msg.cursedtech.locked").formatted(Formatting.DARK_RED), true);
            }
            DomainManager.closeOwned(target, true);
            Vec3d c = target.getPos().add(0, target.getHeight() * 0.5, 0);
            Fx.send(sw, Fx.RING, c, 0xD0D0D0, 2.5f, 10);
            Tech.particle(sw, ParticleTypes.ENCHANTED_HIT, c, 20, 0.4, 0.3);
            Tech.sound(sw, c, SoundEvents.BLOCK_ANVIL_LAND, 0.4f, 1.8f);
        }
        return super.postHit(stack, target, attacker);
    }

    @Override
    public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.cursedtech.inverted_spear.desc").formatted(Formatting.GRAY));
    }
}
