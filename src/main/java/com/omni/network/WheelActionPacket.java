package com.omni.network;

import com.omni.capability.OmniCapability;
import com.omni.power.armor.SuitLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: hidden-abilities wheel choice
 * (dev15, default Y). Framework packet for every power:
 * future powers append Action values (ids are wire-stable,
 * never renumber) and add wheel entries client-side; the
 * server re-validates the state each action needs, so a
 * forged packet from a player without a worn suit does
 * nothing. Only ARCHEART actions exist today, both gated
 * on a live worn suit (Battle + locked, any Main Power -
 * shared suits included): FACEPLATE reuses the sneak+jump
 * toggle (SuitLogic.toggleFaceplate, incl. its anti-spam
 * floor), LEAVE_SUIT stands the suit in the world
 * (SuitLogic.leaveSuit). Protocol 27 (appended id 26).
 */
public class WheelActionPacket {

    /** Wheel actions. Ids are append-only wire values. */
    public enum Action {
        LEAVE_SUIT(0),
        FACEPLATE(1),
        JETS_STOP(2);

        public final int id;

        Action(int id) {
            this.id = id;
        }

        /** Action for a wire id, or null if unknown
         *  (newer client / forged packet: ignored). */
        public static Action fromId(int id) {
            for (Action action : values()) {
                if (action.id == id) return action;
            }
            return null;
        }
    }

    public final Action action;

    public WheelActionPacket(Action action) {
        this.action = action;
    }

    public static void encode(WheelActionPacket p,
                              FriendlyByteBuf buf) {
        buf.writeVarInt(p.action == null ? -1 : p.action.id);
    }

    public static WheelActionPacket decode(FriendlyByteBuf buf) {
        return new WheelActionPacket(
                Action.fromId(buf.readVarInt()));
    }

    public static void handle(WheelActionPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || p.action == null) return;
            // One gate for every current action: a live
            // suit actually worn, never spectator. Each
            // SuitLogic call re-checks its own details.
            boolean[] worn = {false};
            OmniCapability.get(player).ifPresent(data ->
                    worn[0] = data.canUseSuitAbilities());
            if (!worn[0] || player.isSpectator()) return;
            switch (p.action) {
                case FACEPLATE -> SuitLogic.toggleFaceplate(player);
                case LEAVE_SUIT -> SuitLogic.leaveSuit(player);
                case JETS_STOP -> SuitLogic.jetsStop(player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
