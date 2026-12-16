package com.cursedtech.item;

import com.cursedtech.Tech;
import com.cursedtech.entity.TechniqueProjectileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/** Cursed katana: right click throws a flying slash for 15 energy. */
public class KatanaItem extends SwordItem {
    public KatanaItem(Item.Settings settings) {
        super(ToolMaterials.NETHERITE, settings.attributeModifiers(SwordItem.createAttributeModifiers(ToolMaterials.NETHERITE, 4, -2.2f)));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            if (sp.getItemCooldownManager().isCoolingDown(this)
                || !com.cursedtech.ability.TechniqueEngine.beginItem(sp, "katana_slash", 15, 8))
                return TypedActionResult.fail(stack);
            Vec3d look = Tech.look(sp);
            TechniqueProjectileEntity.shoot(sp, TechniqueProjectileEntity.KATANA,
                sp.getEyePos().add(look.multiply(0.8)).add(0, -0.2, 0), look, 2.4, 1.3f, 10f, 18);
            Tech.sound(world, sp.getPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 1.5f);
            sp.getItemCooldownManager().set(this, 20);
        }
        user.swingHand(hand);
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.cursedtech.katana.desc").formatted(Formatting.GRAY));
    }
}
