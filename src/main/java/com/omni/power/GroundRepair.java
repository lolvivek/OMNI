package com.omni.power;

import com.omni.OmniConfig;
import com.omni.capability.OmniCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * TITANFIST ground repair (dev9, owner 2026-12-26: "rock
 * user can repair destroyed ground any type").
 *
 * HOW IT WORKS
 * Every block Omni abilities actually DESTROY is recorded
 * before removal (position, the blockstate repair will put
 * back, game time) in a per-dimension SavedData
 * ("omni_destroyed_ground"), capped + expiring (config
 * repair.*). Recording sites: all UltDestruction shapes
 * (every ult, incl. Meteor crater/fissures/ring, Frost
 * shatter, Spectral crater), dev12 non-ult surface cracks
 * (Seismic Slam, roots/bloom, ice-spike pierce, boulder/
 * missile/chunk dents, void wither, Warden punch, siege
 * fissures - via crackSurface/burstPoints), SOULFORGE
 * Spectral Hands punch, TEMPEST Thunder Weapon smash.
 * Conversions (scorch/freeze/snow) and temporary blocks
 * (TempBlocks) are not recorded: they delete nothing /
 * restore themselves. A TITANFIST player
 * presses K -> "Repair ground": destroyed blocks within
 * RADIUS come back as their ORIGINAL type - grass, sand,
 * stone, deepslate, netherrack, end stone, terracotta,
 * planks, stone bricks, glass, any material - bottom-up,
 * nearest first, only into air/replaceable cells (never
 * overwrites anything a player placed since, never
 * suffocates an entity standing in the cell; blocked
 * entries stay tracked for a later repair).
 *
 * ANTI-DUPE / ANTI-EXPLOIT (restoreKind, decided at record
 * time, so repair itself is dumb and safe):
 *  - Block-entity blocks (chests, furnaces, hoppers,
 *    beds, signs, shulkers...) are NEVER recorded: their
 *    contents already drop on destruction, and an empty
 *    container coming back would still be a free block.
 *  - Bedrock/unbreakable/portals/spawners/ender chests/
 *    beacons/enchanting/respawn anchors/lodestones/
 *    conduits/reinforced deepslate/budding amethyst/fire/
 *    fluids: never recorded.
 *  - Ores restore as their host rock (diamond ore ->
 *    stone, deepslate ores -> deepslate, nether ores +
 *    ancient debris -> netherrack, gilded blackstone ->
 *    blackstone): ult + repair + fortune-mine can never
 *    farm minerals.
 *  - Valuable blocks (diamond/emerald/netherite/gold/
 *    iron/lapis/redstone/amethyst/raw-metal blocks,
 *    obsidian, crying obsidian, anvils, copper-block
 *    family) restore as plain stone; TNT restores as
 *    dirt. No player-placed valuable can be cycled.
 *  - Carried blocks are NOT recorded: Boulder Throw rip
 *    and Spectral Hands chunk grab MOVE blocks (they can
 *    be placed/thrown back), so recording them too could
 *    duplicate. EarthSink already restores itself.
 *    Inferno scorch (blackstone/magma conversion) is a
 *    conversion, not destruction, and is not reverted.
 *  - Repair only fills air/replaceable cells, so other
 *    players' builds and Wood Build pieces are never
 *    overwritten; there is no claim system to consult
 *    beyond spawn protection, which repair respects by
 *    only ever undoing Omni damage (tracked) - the
 *    untracked fallback fill is refused inside spawn
 *    protection. mobGriefing does not block repair
 *    (repair is constructive, and destruction already
 *    respected the rule when it happened).
 *
 * FALLBACK (untracked craters - made before this update,
 * or by creepers/TNT): only when NO tracked entries are
 * in radius. Conservative natural-terrain fill: rim
 * height = median natural surface in the 6-8 block
 * annulus; columns within 6 whose natural surface sits
 * 1-4 below the rim are filled with that column's own
 * surface material (grass top + dirt under, sand, stone,
 * netherrack...). Crafted surfaces, deep holes (>4),
 * slopes without a real crater bowl, occupied cells and
 * spawn protection are all refused. Capped, same
 * stamina/cooldown.
 *
 * COST: stamina BASE + PER_BLOCK x blocks restored
 * (partial restore nearest-first if stamina is short -
 * the rest stays tracked), COOLDOWN_TICKS between uses
 * (persisted in OmniData, shown on the K button).
 * Server-authoritative: the packet carries no values.
 */
public final class GroundRepair {
    private GroundRepair() {}

    /** Repair radius around the player (blocks, 3D). Covers
     *  a full Meteor Fist crater + fissures (reach ~10.5)
     *  from its centre with room to spare. */
    public static final double RADIUS = 16.0;
    /** Hard cap restored per use (server safety; a Meteor
     *  crater is <=560, so one use normally finishes it). */
    public static final int MAX_RESTORE_PER_USE = 600;
    public static final float STAMINA_BASE = 25f;
    public static final float STAMINA_PER_BLOCK = 0.05f;
    public static final int COOLDOWN_TICKS = 200; // 10s
    /** Fallback untracked fill: search/fill geometry. */
    public static final int FALLBACK_FILL_RADIUS = 6;
    public static final int FALLBACK_RIM_RADIUS = 8;
    public static final int FALLBACK_MAX_DEPTH = 4;
    public static final int FALLBACK_MAX_FILL = 256;
    public static final int FALLBACK_MIN_FILL = 12;

    // ---------------- pure rules (unit-tested) ----------------

    /** Never recorded, never restored. */
    private static final Set<String> NEVER = Set.of(
            "minecraft:bedrock", "minecraft:barrier",
            "minecraft:command_block",
            "minecraft:chain_command_block",
            "minecraft:repeating_command_block",
            "minecraft:structure_block",
            "minecraft:structure_void", "minecraft:jigsaw",
            "minecraft:end_portal", "minecraft:end_portal_frame",
            "minecraft:end_gateway", "minecraft:nether_portal",
            "minecraft:spawner", "minecraft:ender_chest",
            "minecraft:respawn_anchor", "minecraft:lodestone",
            "minecraft:beacon", "minecraft:conduit",
            "minecraft:enchanting_table",
            "minecraft:reinforced_deepslate",
            "minecraft:budding_amethyst",
            "minecraft:dragon_egg", "minecraft:light",
            "minecraft:moving_piston", "minecraft:piston_head",
            "minecraft:bubble_column", "minecraft:fire",
            "minecraft:soul_fire", "minecraft:water",
            "minecraft:lava", "minecraft:air",
            "minecraft:cave_air", "minecraft:void_air");

    /** Valuable blocks that come back as plain stone. */
    private static final Set<String> TO_STONE = Set.of(
            "minecraft:diamond_block", "minecraft:emerald_block",
            "minecraft:netherite_block", "minecraft:gold_block",
            "minecraft:iron_block", "minecraft:lapis_block",
            "minecraft:redstone_block",
            "minecraft:amethyst_block",
            "minecraft:raw_iron_block",
            "minecraft:raw_gold_block",
            "minecraft:raw_copper_block",
            "minecraft:obsidian", "minecraft:crying_obsidian",
            "minecraft:anvil", "minecraft:chipped_anvil",
            "minecraft:damaged_anvil");

    /**
     * Pure: what repair puts back for a destroyed block.
     * Returns "" = the original blockstate, a block id =
     * safe substitute, null = never record/restore.
     */
    public static String restoreKind(String blockId,
                                     boolean hasBlockEntity,
                                     float hardness) {
        if (blockId == null || hasBlockEntity || hardness < 0) {
            return null;
        }
        if (NEVER.contains(blockId)) return null;
        // Ores -> host rock (no fortune farming).
        if (blockId.endsWith("_ore")) {
            if (blockId.contains("deepslate")) {
                return "minecraft:deepslate";
            }
            if (blockId.contains("nether")) {
                return "minecraft:netherrack";
            }
            return "minecraft:stone";
        }
        if (blockId.equals("minecraft:ancient_debris")) {
            return "minecraft:netherrack";
        }
        if (blockId.equals("minecraft:gilded_blackstone")) {
            return "minecraft:blackstone";
        }
        if (blockId.equals("minecraft:tnt")) {
            return "minecraft:dirt";
        }
        if (TO_STONE.contains(blockId)
                || blockId.contains("copper_block")
                || blockId.contains("cut_copper")
                || blockId.contains("amethyst")) {
            return "minecraft:stone";
        }
        return ""; // original type, any material
    }

    /** Pure: stamina for restoring {@code blocks} blocks. */
    public static float staminaCost(int blocks) {
        return blocks <= 0 ? 0f
                : STAMINA_BASE + STAMINA_PER_BLOCK * blocks;
    }

    /** Pure: how many of {@code wanted} blocks the player
     *  can afford right now (0 if not even the base cost). */
    public static int affordableBlocks(float stamina, int wanted) {
        if (wanted <= 0 || stamina < STAMINA_BASE
                + STAMINA_PER_BLOCK) return 0;
        int n = (int) ((stamina - STAMINA_BASE)
                / STAMINA_PER_BLOCK);
        return Math.max(0, Math.min(wanted, n));
    }

    /** Pure: entry older than the configured max age?
     *  maxAgeTicks <= 0 = never expires. */
    public static boolean expired(long time, long now,
                                  long maxAgeTicks) {
        return maxAgeTicks > 0 && now - time > maxAgeTicks;
    }

    /** Pure: median of rim surface heights. */
    public static int median(int[] values) {
        if (values.length == 0) return 0;
        int[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }

    /**
     * Pure: fallback fill material for a natural surface
     * block id: {topId, underId}, or null if the surface
     * is not natural terrain (crafted/unknown = refuse).
     */
    public static String[] fallbackFillMaterial(String id) {
        if (id == null) return null;
        return switch (id) {
            case "minecraft:grass_block", "minecraft:podzol",
                 "minecraft:mycelium" -> new String[]{
                    id, "minecraft:dirt"};
            case "minecraft:dirt", "minecraft:coarse_dirt",
                 "minecraft:rooted_dirt", "minecraft:stone",
                 "minecraft:deepslate", "minecraft:granite",
                 "minecraft:diorite", "minecraft:andesite",
                 "minecraft:tuff", "minecraft:calcite",
                 "minecraft:dripstone_block", "minecraft:clay",
                 "minecraft:mud", "minecraft:moss_block",
                 "minecraft:snow_block", "minecraft:gravel",
                 "minecraft:sand", "minecraft:red_sand",
                 "minecraft:netherrack", "minecraft:basalt",
                 "minecraft:blackstone", "minecraft:soul_sand",
                 "minecraft:soul_soil", "minecraft:end_stone" ->
                    new String[]{id, id};
            default -> null;
        };
    }

    // ---------------- tracked storage ----------------

    /**
     * Per-dimension destroyed-block record. Insertion
     * ordered (oldest first) for FIFO eviction + expiry
     * pruning from the head. Stored as parallel arrays:
     * packed pos, restore-state id, game time.
     */
    public static final class Data extends SavedData {
        // pos -> {restoreStateId, gameTime}
        final LinkedHashMap<Long, long[]> entries =
                new LinkedHashMap<>();

        public int size() { return entries.size(); }

        /** Record/refresh one entry, pruning expired +
         *  evicting oldest beyond cap. cap <= 0 = store
         *  nothing. Pure of registries (ids are ints). */
        public void put(long pos, int stateId, long time,
                        int cap, long maxAgeTicks, long now) {
            if (cap <= 0) return;
            entries.remove(pos); // refresh = newest
            pruneExpired(now, maxAgeTicks);
            while (entries.size() >= cap) {
                var it = entries.keySet().iterator();
                it.next();
                it.remove();
            }
            entries.put(pos, new long[]{stateId, time});
            setDirty();
        }

        /** Drop expired entries from the oldest end.
         *  Returns how many were dropped. */
        public int pruneExpired(long now, long maxAgeTicks) {
            if (maxAgeTicks <= 0) return 0;
            int dropped = 0;
            var it = entries.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                if (!expired(e.getValue()[1], now, maxAgeTicks)) {
                    break; // insertion order ~ time order
                }
                it.remove();
                dropped++;
            }
            if (dropped > 0) setDirty();
            return dropped;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            long[] pos = new long[entries.size()];
            int[] state = new int[entries.size()];
            long[] time = new long[entries.size()];
            int i = 0;
            for (Map.Entry<Long, long[]> e : entries.entrySet()) {
                pos[i] = e.getKey();
                state[i] = (int) e.getValue()[0];
                time[i] = e.getValue()[1];
                i++;
            }
            tag.putLongArray("pos", pos);
            tag.putIntArray("state", state);
            tag.putLongArray("time", time);
            return tag;
        }

        public static Data load(CompoundTag tag) {
            Data d = new Data();
            long[] pos = tag.getLongArray("pos");
            int[] state = tag.getIntArray("state");
            long[] time = tag.getLongArray("time");
            int n = Math.min(pos.length,
                    Math.min(state.length, time.length));
            for (int i = 0; i < n; i++) {
                d.entries.put(pos[i],
                        new long[]{state[i], time[i]});
            }
            return d;
        }
    }

    private static Data data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                Data::load, Data::new, "omni_destroyed_ground");
    }

    /**
     * Record one block an Omni ability is about to destroy.
     * Call BEFORE removal, with the live state. Cheap:
     * classification + one map put; safe inside ult loops.
     */
    public static void record(ServerLevel level, BlockPos pos,
                              BlockState state) {
        if (!OmniConfig.groundRepairEnabled()) return;
        var key = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        String kind = restoreKind(key == null ? null
                        : key.toString(),
                level.getBlockEntity(pos) != null,
                state.getDestroySpeed(level, pos));
        if (kind == null) return;
        BlockState restore = state;
        if (!kind.isEmpty()) {
            Block sub = ForgeRegistries.BLOCKS.getValue(
                    new ResourceLocation(kind));
            if (sub == null) return;
            restore = sub.defaultBlockState();
        }
        long now = level.getGameTime();
        data(level).put(pos.asLong(), Block.getId(restore), now,
                OmniConfig.groundRepairMaxTracked(),
                OmniConfig.groundRepairMaxAgeTicks(), now);
    }

    // ---------------- repair action ----------------

    private record Candidate(BlockPos pos, int stateId,
                             double distSqr) {}

    /**
     * K-menu "Repair ground" (TITANFIST only). Everything
     * is decided here server-side; the packet is empty.
     * Returns blocks restored/filled.
     */
    public static int repair(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)
                || !player.isAlive()) return 0;
        boolean[] titanfist = {false};
        float[] stamina = {0f};
        long[] cooldownEnd = {0};
        OmniCapability.get(player).ifPresent(d -> {
            titanfist[0] = "stonefist".equals(d.powerId);
            stamina[0] = d.stamina;
            cooldownEnd[0] = d.groundRepairCooldownEnd;
        });
        if (!titanfist[0]) return 0;
        if (!OmniConfig.groundRepairEnabled()) {
            msg(player, "Ground repair is disabled on this "
                    + "server", ChatFormatting.YELLOW);
            return 0;
        }
        long now = level.getGameTime();
        if (cooldownEnd[0] > now) {
            msg(player, "🪨 Ground repair ready in "
                    + ((cooldownEnd[0] - now + 19) / 20) + "s",
                    ChatFormatting.YELLOW);
            return 0;
        }
        Data data = data(level);
        data.pruneExpired(now,
                OmniConfig.groundRepairMaxAgeTicks());
        Vec3 centre = player.position();
        List<Candidate> nearby = new ArrayList<>();
        for (Map.Entry<Long, long[]> e : data.entries.entrySet()) {
            BlockPos pos = BlockPos.of(e.getKey());
            double d2 = pos.distToCenterSqr(centre);
            if (d2 <= RADIUS * RADIUS) {
                nearby.add(new Candidate(pos,
                        (int) e.getValue()[0], d2));
            }
        }
        if (nearby.isEmpty()) {
            return fallbackFill(player, level, stamina[0], now);
        }
        // Only cells that can take a block right now:
        // air/replaceable, no living entity inside.
        List<AABB> bodies = bodyBoxes(level, centre, RADIUS + 1);
        List<Candidate> restorable = new ArrayList<>();
        for (Candidate c : nearby) {
            BlockState cur = level.getBlockState(c.pos());
            BlockState restore = Block.stateById(c.stateId());
            if (restore.isAir()
                    || !(cur.isAir() || cur.canBeReplaced())
                    || occupied(c.pos(), bodies)) {
                continue; // stays tracked for a later repair
            }
            restorable.add(c);
        }
        if (restorable.isEmpty()) {
            msg(player, "🪨 " + nearby.size() + " destroyed "
                    + "blocks nearby, but something sits in "
                    + "every hole - clear it, then repair",
                    ChatFormatting.YELLOW);
            return 0;
        }
        restorable.sort((a, b) ->
                Double.compare(a.distSqr(), b.distSqr()));
        int wanted = Math.min(restorable.size(),
                MAX_RESTORE_PER_USE);
        int count = affordableBlocks(stamina[0], wanted);
        if (count == 0) {
            msg(player, "🪨 Repair needs "
                    + (int) Math.ceil(staminaCost(
                            Math.min(wanted, 100)))
                    + "+ stamina (you: " + (int) stamina[0]
                    + ")", ChatFormatting.RED);
            return 0;
        }
        List<Candidate> chosen =
                new ArrayList<>(restorable.subList(0, count));
        // Place bottom-up so supports/doors/plants land
        // in a sane order; selection was nearest-first.
        chosen.sort((a, b) -> Integer.compare(
                a.pos().getY(), b.pos().getY()));
        int restored = 0;
        for (Candidate c : chosen) {
            BlockState cur = level.getBlockState(c.pos());
            if (!(cur.isAir() || cur.canBeReplaced())) continue;
            level.setBlock(c.pos(), Block.stateById(c.stateId()), 3);
            data.entries.remove(c.pos().asLong());
            restored++;
            if (restored % 8 == 0) {
                Fx.burst(level, Fx.dust(0xB08968, 1.4f),
                        c.pos().getCenter(), 3, 0.4, 0.06);
            }
        }
        if (restored == 0) return 0;
        data.setDirty();
        finish(player, level, restored, now);
        int remaining = nearby.size() - restored;
        msg(player, "🪨 Ground repaired: " + restored
                + " blocks back as their original type, -"
                + (int) staminaCost(restored) + " stamina"
                + (remaining > 0 ? " · " + remaining
                        + " still broken nearby, repair again"
                        : ""),
                ChatFormatting.GREEN);
        return restored;
    }

    /**
     * Untracked-crater fallback: natural terrain only,
     * shallow bowl only, never inside spawn protection.
     * See class doc for the safety rules.
     */
    private static int fallbackFill(ServerPlayer player,
                                    ServerLevel level,
                                    float stamina, long now) {
        var spawn = level.getSharedSpawnPos();
        if (OmniConfig.inSpawnProtection(player.getX(),
                player.getZ(), spawn.getX(), spawn.getZ(),
                OmniConfig.spawnProtection())) {
            msg(player, "🪨 Nothing tracked to repair here, "
                    + "and terrain fill is off near spawn",
                    ChatFormatting.YELLOW);
            return 0;
        }
        if (!player.onGround()) {
            msg(player, "🪨 Stand on the ground to repair it",
                    ChatFormatting.YELLOW);
            return 0;
        }
        int cx = player.blockPosition().getX();
        int cz = player.blockPosition().getZ();
        int py = player.blockPosition().getY();
        // Rim reference: median natural surface height in
        // the annulus; fill columns inside it.
        List<Integer> rim = new ArrayList<>();
        record Column(int x, int z, int surfaceY, String[] mat,
                      double dist) {}
        List<Column> columns = new ArrayList<>();
        for (int dx = -FALLBACK_RIM_RADIUS;
             dx <= FALLBACK_RIM_RADIUS; dx++) {
            for (int dz = -FALLBACK_RIM_RADIUS;
                 dz <= FALLBACK_RIM_RADIUS; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > FALLBACK_RIM_RADIUS) continue;
                int x = cx + dx, z = cz + dz;
                int surfaceY = surfaceY(level, x, z, py);
                if (surfaceY == Integer.MIN_VALUE) continue;
                BlockState surf = level.getBlockState(
                        new BlockPos(x, surfaceY, z));
                var key = ForgeRegistries.BLOCKS.getKey(
                        surf.getBlock());
                String[] mat = fallbackFillMaterial(
                        key == null ? null : key.toString());
                if (mat == null) continue; // crafted: refuse
                if (dist > FALLBACK_FILL_RADIUS) {
                    rim.add(surfaceY);
                } else {
                    columns.add(new Column(x, z, surfaceY,
                            mat, dist));
                }
            }
        }
        if (rim.size() < 8 || columns.isEmpty()) {
            nothingTracked(player);
            return 0;
        }
        int rimY = median(rim.stream().mapToInt(i -> i).toArray());
        // Player must be in/near the bowl, not on a cliff
        // above or far below the rim.
        if (rimY - py < -1 || rimY - py > FALLBACK_MAX_DEPTH) {
            nothingTracked(player);
            return 0;
        }
        List<Column> fill = new ArrayList<>();
        int totalCells = 0, maxDeficit = 0, centreDeficit = 0;
        for (Column c : columns) {
            int deficit = rimY - c.surfaceY();
            if (deficit < 1 || deficit > FALLBACK_MAX_DEPTH) {
                continue;
            }
            fill.add(c);
            totalCells += deficit;
            maxDeficit = Math.max(maxDeficit, deficit);
            if (c.dist() <= 2.5) {
                centreDeficit = Math.max(centreDeficit, deficit);
            }
        }
        // A real crater bowl, not a hillside: enough cells,
        // a genuinely deep middle, average depth > 1.
        if (totalCells < FALLBACK_MIN_FILL || maxDeficit < 2
                || centreDeficit < 2
                || totalCells < fill.size() * 3 / 2) {
            nothingTracked(player);
            return 0;
        }
        fill.sort((a, b) -> Double.compare(a.dist(), b.dist()));
        int budget = Math.min(FALLBACK_MAX_FILL,
                affordableBlocks(stamina, totalCells));
        if (budget == 0) {
            msg(player, "🪨 Terrain fill needs "
                    + (int) Math.ceil(staminaCost(
                            Math.min(totalCells, 100)))
                    + "+ stamina (you: " + (int) stamina + ")",
                    ChatFormatting.RED);
            return 0;
        }
        List<AABB> bodies = bodyBoxes(level, player.position(),
                FALLBACK_RIM_RADIUS + 1);
        int filled = 0;
        for (Column c : fill) {
            int deficit = rimY - c.surfaceY();
            if (filled + deficit > budget) continue;
            Block top = ForgeRegistries.BLOCKS.getValue(
                    new ResourceLocation(c.mat()[0]));
            Block under = ForgeRegistries.BLOCKS.getValue(
                    new ResourceLocation(c.mat()[1]));
            if (top == null || under == null) continue;
            // Whole column or nothing, bottom-up, only into
            // air/replaceable, never into a body.
            boolean clear = true;
            for (int y = c.surfaceY() + 1; y <= rimY; y++) {
                BlockPos pos = new BlockPos(c.x(), y, c.z());
                BlockState cur = level.getBlockState(pos);
                if (!(cur.isAir() || cur.canBeReplaced())
                        || occupied(pos, bodies)) {
                    clear = false;
                    break;
                }
            }
            if (!clear) continue;
            for (int y = c.surfaceY() + 1; y <= rimY; y++) {
                level.setBlock(new BlockPos(c.x(), y, c.z()),
                        (y == rimY ? top : under)
                                .defaultBlockState(), 3);
                filled++;
            }
            if (filled % 24 < deficit) {
                Fx.burst(level, Fx.dust(0xB08968, 1.4f),
                        new Vec3(c.x() + 0.5, rimY + 0.5,
                                c.z() + 0.5), 3, 0.4, 0.06);
            }
        }
        if (filled == 0) {
            nothingTracked(player);
            return 0;
        }
        finish(player, level, filled, now);
        msg(player, "🪨 Terrain filled: " + filled
                + " blocks (untracked crater, natural ground "
                + "only), -" + (int) staminaCost(filled)
                + " stamina", ChatFormatting.GREEN);
        return filled;
    }

    /** First solid, non-replaceable, dry block scanning
     *  down from just above the player. MIN_VALUE = none
     *  in range (deep hole / cliff). */
    private static int surfaceY(ServerLevel level, int x,
                                int z, int py) {
        for (int y = py + 2; y >= py - 8; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState st = level.getBlockState(pos);
            if (st.isAir() || st.canBeReplaced()
                    || !st.getFluidState().isEmpty()) continue;
            return y;
        }
        return Integer.MIN_VALUE;
    }

    private static List<AABB> bodyBoxes(ServerLevel level,
                                        Vec3 centre,
                                        double radius) {
        List<AABB> out = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(centre, centre).inflate(radius))) {
            out.add(e.getBoundingBox());
        }
        return out;
    }

    private static boolean occupied(BlockPos pos,
                                    List<AABB> bodies) {
        AABB cell = new AABB(pos);
        for (AABB body : bodies) {
            if (cell.intersects(body)) return true;
        }
        return false;
    }

    /** Charge stamina, start cooldown, feedback FX. */
    private static void finish(ServerPlayer player,
                               ServerLevel level, int blocks,
                               long now) {
        OmniCapability.get(player).ifPresent(d -> {
            d.stamina = Math.max(0f,
                    d.stamina - staminaCost(blocks));
            d.groundRepairCooldownEnd = now + COOLDOWN_TICKS;
        });
        com.omni.event.OmniLogic.sync(player);
        Fx.expandingRing(level, Fx.dust(0xB08968, 1.8f),
                player.position().add(0, 0.3, 0), 0.6, 4.5,
                10, 1);
        Fx.burst(level, Fx.dust(0xC8A165, 1.6f),
                player.position().add(0, 0.6, 0), 30, 1.2, 0.1);
        AbilityUtil.sound(player, SoundEvents.STONE_PLACE,
                1.2f, 0.7f);
        Fx.schedule(level, 4, () -> AbilityUtil.sound(player,
                SoundEvents.GRAVEL_PLACE, 1.0f, 0.8f));
    }

    private static void nothingTracked(ServerPlayer player) {
        msg(player, "🪨 No destroyed ground to repair within "
                + (int) RADIUS + " blocks", ChatFormatting.YELLOW);
    }

    private static void msg(ServerPlayer player, String text,
                            ChatFormatting color) {
        player.displayClientMessage(Component.literal(text)
                .withStyle(color), true);
    }
}
