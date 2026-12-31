package com.omni.network;

import com.omni.power.armor.SuitWorkshop;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: one Workshop intent. The server
 * re-validates everything (ARCHEART gate, inventory
 * recount, dust 1-64, name sanitised) in
 * SuitWorkshop.handle - the client only says what it wants.
 *
 * Field use per action:
 *  BUILD       designId, name, trim, dust loaded
 *  EDIT        suitId + same fields as BUILD (design must
 *              match; rename/re-trim only, dust pool is
 *              changed by RELOAD only)
 *  DISMANTLE   suitId (must be unlocked first)
 *  LOCK        suitId (possession is enough)
 *  UNLOCK      suitId (or "" for whatever is locked)
 *  RELOAD      suitId (or "" = locked), dust to add
 *  TAKE_ITEM   suitId (must be unlocked first)
 *  REPAIR      suitId (or "" = locked), dust = iron ingot
 *              budget offered (0 = as many as needed)
 *  ASSIGN_SLOT legacy: refused, slots 1-3 are fixed
 *              universal abilities since dev22
 *  REFRESH     no fields: Workshop opened, server answers
 *              with a WorkshopSyncPacket
 *  SAVE_DRAFT  suitId = edit target ("" = new suit) +
 *              design/name/trim/dust, stored server-side
 *
 * The features/slots arrays ride the wire only for shape
 * compatibility with older clients; the server ignores
 * them entirely (no installs, no assignment).
 *
 * Costs are paid server-side from inventory -> Ender
 * Chest -> Shulker Boxes, or free in creative mode.
 */
public class WorkshopActionPacket {
    public static final int BUILD = 0;
    public static final int EDIT = 1;
    public static final int DISMANTLE = 2;
    public static final int LOCK = 3;
    public static final int UNLOCK = 4;
    public static final int RELOAD = 5;
    public static final int TAKE_ITEM = 6;
    public static final int ASSIGN_SLOT = 7;
    public static final int REPAIR = 8; // dev12, appended
    public static final int REFRESH = 9; // dev12 item sources
    public static final int SAVE_DRAFT = 10; // dev12 draft

    public final int action;
    public final String suitId;
    public final String designId;
    public final String name;
    public final String trim;
    public final String[] features; // legacy, ignored
    public final String[] slots;    // legacy, ignored
    public final int dust;
    public final int slot;          // 0-based, -1 = whole

    public WorkshopActionPacket(int action, String suitId,
                                String designId, String name,
                                String trim, String[] features,
                                String[] slots, int dust, int slot) {
        this.action = action;
        this.suitId = suitId == null ? "" : suitId;
        this.designId = designId == null ? "" : designId;
        this.name = name == null ? "" : name;
        this.trim = trim == null ? "" : trim;
        this.features = features == null ? new String[0] : features;
        this.slots = slots == null ? new String[0] : slots;
        this.dust = dust;
        this.slot = slot;
    }

    public static void encode(WorkshopActionPacket p,
                              FriendlyByteBuf buf) {
        buf.writeVarInt(p.action);
        buf.writeUtf(p.suitId, 64);
        buf.writeUtf(p.designId, 32);
        buf.writeUtf(p.name, 64);
        buf.writeUtf(p.trim, 32);
        buf.writeVarInt(Math.min(11, p.features.length));
        for (int i = 0; i < Math.min(11, p.features.length); i++) {
            buf.writeUtf(p.features[i] == null ? "" : p.features[i], 48);
        }
        buf.writeVarInt(Math.min(5, p.slots.length));
        for (int i = 0; i < Math.min(5, p.slots.length); i++) {
            buf.writeUtf(p.slots[i] == null ? "" : p.slots[i], 48);
        }
        buf.writeVarInt(p.dust);
        buf.writeVarInt(p.slot);
    }

    public static WorkshopActionPacket decode(FriendlyByteBuf buf) {
        int action = buf.readVarInt();
        String suitId = buf.readUtf(64);
        String designId = buf.readUtf(32);
        String name = buf.readUtf(64);
        String trim = buf.readUtf(32);
        int featureCount = Math.max(0, Math.min(11, buf.readVarInt()));
        String[] features = new String[featureCount];
        for (int i = 0; i < featureCount; i++) {
            features[i] = buf.readUtf(48);
        }
        int slotCount = Math.max(0, Math.min(5, buf.readVarInt()));
        String[] slots = new String[slotCount];
        for (int i = 0; i < slotCount; i++) {
            slots[i] = buf.readUtf(48);
        }
        int dust = buf.readVarInt();
        int slot = buf.readVarInt();
        return new WorkshopActionPacket(action, suitId, designId,
                name, trim, features, slots, dust, slot);
    }

    public static void handle(WorkshopActionPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) SuitWorkshop.handle(player, p);
        });
        ctx.get().setPacketHandled(true);
    }
}
