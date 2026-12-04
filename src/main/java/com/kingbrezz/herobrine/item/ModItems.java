package com.kingbrezz.herobrine.item;

import com.kingbrezz.herobrine.HerobrineMod;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

public final class ModItems {
    public static final ResourceKey<Item> SPAWN_EGG_KEY =
            ResourceKey.create(Registries.ITEM, HerobrineMod.id("herobrine_spawn_egg"));

    public static final Item HEROBRINE_SPAWN_EGG = Registry.register(BuiltInRegistries.ITEM, SPAWN_EGG_KEY,
            new HerobrineSpawnEggItem(new Item.Properties().setId(SPAWN_EGG_KEY)));

    private ModItems() {
    }

    public static void register() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries -> entries.accept(HEROBRINE_SPAWN_EGG));
    }
}
