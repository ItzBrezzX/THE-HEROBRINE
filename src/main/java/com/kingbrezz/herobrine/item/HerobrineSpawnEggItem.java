package com.kingbrezz.herobrine.item;

import com.kingbrezz.herobrine.haunt.HauntDirector;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * Herobrine spawn egg. He only exists while haunting a player, so a plain spawn egg cannot be used:
 * this one spawns a Herobrine that stares at whoever used it (meet his eyes = teleport + curse).
 */
public class HerobrineSpawnEggItem extends Item {
    public HerobrineSpawnEggItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        if (HauntDirector.spawnFromEgg(level, player, pos) && !player.isCreative()) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.SUCCESS;
    }
}
