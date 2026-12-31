package com.omni.network;

import com.omni.power.armor.SuitLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: suit-flight held-key intent while
 * flying (owner control correction 2026-12-25: Sprint key
 * = afterburner, Sneak key = descend/land).
 *
 * Why a packet at all: vanilla isSprinting() cannot report
 * a pure Sprint-key hold - sprint only starts with forward
 * impulse (W) and cancels when it stops, so boosting from
 * a hover or aiming straight up/down would never trigger.
 * Jump-held is here too so sneak+jump can cancel to hover
 * server-side (the server never sees the jump key). Sneak
 * itself needs no packet: it is server-observed via the
 * vanilla input packet (isShiftKeyDown).
 *
 * Sent on CHANGE only (ClientSetup), never per tick, and
 * only while suit-flying (landing/flight-stop flips both
 * to false, which is also the clear). This is a held-key
 * claim like sneak, nothing more: SuitLogic.tickFlight
 * re-validates flying/worn/Power/water/passenger/mode,
 * recomputes direction from server look angles, caps
 * speed in SuitFlightMath and charges the drain itself.
 * Protocol stays 18: v4.0.0-dev is unreleased, so this
 * packet + the SuitSyncPacket braking boolean join the
 * same dev protocol (both sides must run the same build).
 */
public class SuitFlightInputPacket {
    public final boolean boostHeld; // Sprint key held
    public final boolean jumpHeld;  // Jump key held

    public SuitFlightInputPacket(boolean boostHeld,
                                 boolean jumpHeld) {
        this.boostHeld = boostHeld;
        this.jumpHeld = jumpHeld;
    }

    public static void encode(SuitFlightInputPacket p,
                              FriendlyByteBuf buf) {
        buf.writeBoolean(p.boostHeld);
        buf.writeBoolean(p.jumpHeld);
    }

    public static SuitFlightInputPacket decode(FriendlyByteBuf buf) {
        return new SuitFlightInputPacket(buf.readBoolean(),
                buf.readBoolean());
    }

    public static void handle(SuitFlightInputPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                SuitLogic.setFlightInput(player, p.boostHeld,
                        p.jumpHeld);
                // Same held-key claim drives Storm Fly
                // (TEMPEST slot 4): Sprint = surge toward
                // aim, Jump = sneak+jump hover cancel.
                // Each manager accepts a true only while
                // its own flight is actually active.
                com.omni.power.StormFly.setInput(player,
                        p.boostHeld, p.jumpHeld);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
