package com.omni.power;

import com.omni.power.impl.EmberheartPower;
import com.omni.power.impl.StonefistPower;
import com.omni.power.impl.StormbornPower;
import com.omni.power.impl.VoidwalkerPower;
import com.omni.power.impl.WardenPower;
import com.omni.power.impl.FrostPower;
import com.omni.power.impl.WoodPower;
import com.omni.power.impl.SpectralPower;
import com.omni.power.impl.ArcheartPower;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Registry of every power in the mod.
 *
 * >>> ADD YOUR CUSTOM POWER HERE: one register(...) line. <<<
 */
public final class Powers {
    private static final List<Power> ALL = new ArrayList<>();

    static {
        register(new EmberheartPower());
        register(new StormbornPower());
        register(new VoidwalkerPower());
        register(new StonefistPower());
        register(new WardenPower());
        register(new FrostPower());
        register(new WoodPower());
        register(new SpectralPower()); // 8th power v3.4.0
        register(new ArcheartPower()); // 9th power v4.0.0-dev (armor)
        // register(new MyCustomPower());   // <-- your powers go here
    }

    private Powers() {}

    public static void register(Power power) {
        ALL.add(power);
    }

    public static List<Power> all() { return List.copyOf(ALL); }

    /** Internal ids never change (save compat). Display
     *  names: PYREHEART/TEMPEST/UMBRA/TITANFIST/THE WARDEN/
     *  WINTERFALL/HEARTWOOD/SOULFORGE/ARCHEART. Commands accept ONLY
     *  the new names (v3.6.4 cleanup - old names like
     *  emberheart/storm/wood no longer work in commands,
     *  help or tab-complete; saved data still uses ids). */
    public static final java.util.Map<String, String> COMMAND_NAMES =
            new java.util.LinkedHashMap<>();
    static {
        COMMAND_NAMES.put("pyreheart", "emberheart");
        COMMAND_NAMES.put("tempest", "stormborn");
        COMMAND_NAMES.put("umbra", "voidwalker");
        COMMAND_NAMES.put("titanfist", "stonefist");
        COMMAND_NAMES.put("warden", "warden");
        COMMAND_NAMES.put("winterfall", "frost");
        COMMAND_NAMES.put("heartwood", "wood");
        COMMAND_NAMES.put("soulforge", "spectral");
        COMMAND_NAMES.put("archeart", "archeart");
    }

    /** Command/GUI lookup: new name -> power, else null.
     *  Internal ids and old names are rejected here. */
    @Nullable
    public static Power byCommandName(String name) {
        if (name == null) return null;
        String id = COMMAND_NAMES.get(name.toLowerCase());
        return id == null ? null : byId(id);
    }

    @Nullable
    public static Power byId(String id) {
        if (id == null) return null;
        String key = id.toLowerCase().replace(" ", "")
                .replace("_", "").replace("-", "");
        // Internal lookup: exact id, or a NEW display name.
        String resolved = COMMAND_NAMES.getOrDefault(key,
                id.toLowerCase());
        for (Power p : ALL) if (p.id().equals(resolved)) return p;
        return null;
    }

    public static Power random() {
        return ALL.get(ThreadLocalRandom.current().nextInt(ALL.size()));
    }

    /** Random power different from the current one (utility). */
    public static Power randomOther(String currentId) {
        if (ALL.size() <= 1) return ALL.get(0);
        Power p;
        do { p = random(); } while (p.id().equals(currentId));
        return p;
    }
}
