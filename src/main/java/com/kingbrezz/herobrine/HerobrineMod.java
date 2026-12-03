package com.kingbrezz.herobrine;

import com.kingbrezz.herobrine.command.HerobrineCommand;
import com.kingbrezz.herobrine.entity.ModEntities;
import com.kingbrezz.herobrine.haunt.HauntDirector;
import com.kingbrezz.herobrine.item.ModItems;
import com.kingbrezz.herobrine.network.JumpscarePayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The Herobrine by KingBrezz - common (client + server) entrypoint. Minecraft 26.2, Mojang names. */
public class HerobrineMod implements ModInitializer {
    public static final String MOD_ID = "the_herobrine";
    public static final Logger LOGGER = LoggerFactory.getLogger("The Herobrine");

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        HerobrineConfig.load();
        ModSounds.register();
        ModEntities.register();
        ModItems.register();
        PayloadTypeRegistry.clientboundPlay().register(JumpscarePayload.TYPE, JumpscarePayload.CODEC);
        HauntDirector.init();
        HerobrineCommand.register();
        LOGGER.info("The Herobrine loaded. He is already watching.");
    }
}
