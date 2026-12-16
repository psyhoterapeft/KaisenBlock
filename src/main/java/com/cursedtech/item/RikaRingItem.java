package com.cursedtech.item;

import com.cursedtech.ability.YutaTechniques;
import com.cursedtech.state.PlayerStates;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

public final class RikaRingItem extends Item {
    public RikaRingItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        if (player instanceof ServerPlayerEntity owner) {
            if (!PlayerStates.is(owner, "yuta")) {
                owner.sendMessage(Text.translatable("msg.cursedtech.rika_ring_owner").formatted(Formatting.GRAY), true);
                return TypedActionResult.fail(player.getStackInHand(hand));
            }
            PlayerStates.cast(owner, YutaTechniques.SUMMON_SLOT);
        }
        return TypedActionResult.success(player.getStackInHand(hand), world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.cursedtech.rika_ring.desc").formatted(Formatting.GRAY));
    }
}
