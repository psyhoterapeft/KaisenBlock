package com.cursedtech.item;

import com.cursedtech.Fx;
import com.cursedtech.Scheduler;
import com.cursedtech.Tech;
import com.cursedtech.ability.YutaTechniques;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public final class YutaKatanaItem extends SwordItem {
    private static final int MAX_USE_TIME = 72000;
    private static final int CHARGE_TIME = 16;
    private static final int ENERGY_COST = 18;

    public YutaKatanaItem(Settings settings) {
        super(ToolMaterials.NETHERITE, settings.attributeModifiers(SwordItem.createAttributeModifiers(ToolMaterials.NETHERITE, 4, -2.4f)));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        player.setCurrentHand(hand);
        return TypedActionResult.consume(player.getStackInHand(hand));
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return MAX_USE_TIME;
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (world instanceof ServerWorld serverWorld && MAX_USE_TIME - remainingUseTicks == CHARGE_TIME) {
            Vec3d focus = user.getEyePos().add(Tech.look(user).multiply(0.8));
            Fx.yutaAura(serverWorld,focus,YutaTechniques.COLOR,1.15f,10,2);
            Tech.sound(world, focus, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.6f);
        }
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (!(world instanceof ServerWorld serverWorld) || !(user instanceof ServerPlayerEntity player)
            || !player.isAlive() || player.isSpectator() || player.getItemCooldownManager().isCoolingDown(this)
            || MAX_USE_TIME - remainingUseTicks < CHARGE_TIME) return;
        if (!com.cursedtech.ability.TechniqueEngine.beginItem(player, "yuta_charged", ENERGY_COST, 10)) return;
        Hand hand = player.getActiveHand();
        player.getItemCooldownManager().set(this, 42);
        stack.damage(1, player, LivingEntity.getSlotForHand(hand));
        Scheduler.later(4, com.cursedtech.ability.TechniqueEngine.itemAction(player, () -> {
            if (Tech.alive(player) && !player.isSpectator() && player.getWorld() == serverWorld) {
                YutaTechniques.chargedKatana(player);
            }
        }));
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.cursedtech.yuta_katana.desc").formatted(Formatting.GRAY));
    }
}
