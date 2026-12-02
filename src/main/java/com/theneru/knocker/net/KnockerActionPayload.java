package com.theneru.knocker.net;

import net.minecraft.util.Identifier;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload.Id;

public record KnockerActionPayload(int action) implements CustomPayload {
    public static final Id<KnockerActionPayload> ID = new Id(Identifier.of("aiknocker", "action"));
    public static final PacketCodec<RegistryByteBuf, KnockerActionPayload> CODEC = PacketCodec.tuple(
        PacketCodecs.INTEGER, KnockerActionPayload::action, KnockerActionPayload::new
    );

    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
