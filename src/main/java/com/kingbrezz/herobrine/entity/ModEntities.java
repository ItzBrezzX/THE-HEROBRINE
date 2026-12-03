package com.kingbrezz.herobrine.entity;

import com.kingbrezz.herobrine.HerobrineMod;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    public static final ResourceKey<EntityType<?>> KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, HerobrineMod.id("herobrine"));

    public static final EntityType<HerobrineEntity> HEROBRINE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, KEY,
            EntityType.Builder.<HerobrineEntity>of(HerobrineEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(12)
                    .fireImmune()
                    .noSave()      // never written to disk: he only exists while haunting someone
                    .noSummon()    // use /herobrine instead
                    .build(KEY));

    private ModEntities() {
    }

    public static void register() {
        FabricDefaultAttributeRegistry.register(HEROBRINE, HerobrineEntity.createAttributes());
    }
}
