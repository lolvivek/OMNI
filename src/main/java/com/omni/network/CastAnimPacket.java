package com.omni.network;

import com.omni.power.CastType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> clients: "this player just cast an ability, play the
 * casting animation" (v1.6.0). Sent to everyone tracking the caster
 * plus the caster themselves, only after stamina was paid and the
 * ability actually fired - so failed casts never animate.
 *
 * The client only renders the pose; all gameplay already happened
 * server-side.
 */
public class CastAnimPacket {
    public final int entityId;      // caster's entity id on the client
    public final CastType castType; // RAISE / BUFF / CHARGE
    /** Move name for the caster's small cast announcement (v2.7.0),
     *  "" = no announcement (heal/mode/scroll poses). */
    public final String label;

    public CastAnimPacket(int entityId, CastType castType) {
        this(entityId, castType, "");
    }

    public CastAnimPacket(int entityId, CastType castType, String label) {
        this.entityId = entityId;
        this.castType = castType;
        this.label = label == null ? "" : label;
    }

    public static void encode(CastAnimPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
        buf.writeVarInt(p.castType.ordinal());
        buf.writeUtf(p.label, 64);
    }

    public static CastAnimPacket decode(FriendlyByteBuf buf) {
        return new CastAnimPacket(buf.readVarInt(),
                CastType.byOrdinal(buf.readVarInt()), buf.readUtf(64));
    }

    public static void handle(CastAnimPacket p, Supplier<NetworkEvent.Context> ctx) {
        // DistExecutor: CastAnimations (client-only) never loads on a server.
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> {
                    com.omni.client.CastAnimations.start(p.entityId, p.castType, p.label);
                    if (!p.label.isEmpty()) {
                        com.omni.client.ClientSetup.announceCast(p.entityId, p.label);
                    }
                }));
        ctx.get().setPacketHandled(true);
    }
}
