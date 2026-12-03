package com.kingbrezz.herobrine.network;

import com.kingbrezz.herobrine.HerobrineMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server -> client: play a screen effect. */
public record JumpscarePayload(int kind) implements CustomPacketPayload {
    /** Full-screen face + scream. */
    public static final int FULL = 0;
    /** Short static flicker. */
    public static final int SOFT = 1;
    /** Fake "The Herobrine has stopped working" dialog. */
    public static final int ERROR = 2;

    public static final Identifier ID = HerobrineMod.id("jumpscare");
    public static final CustomPacketPayload.Type<JumpscarePayload> TYPE = new CustomPacketPayload.Type<>(ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, JumpscarePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, JumpscarePayload::kind, JumpscarePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
