package com.omni.power;

import com.omni.power.impl.EmberheartPower;
import com.omni.power.impl.StonefistPower;
import com.omni.power.impl.StormbornPower;
import com.omni.power.impl.VoidwalkerPower;
import com.omni.power.impl.WardenPower;
import com.omni.power.impl.FrostPower;
import com.omni.power.impl.WoodPower;
import com.omni.power.impl.SpectralPower;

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
        // register(new MyCustomPower());   // <-- your powers go here
    }

    private Powers() {}

    public static void register(Power power) {
        ALL.add(power);
    }

    public static List<Power> all() { return List.copyOf(ALL); }

    /** Internal ids never change (save compat). Display
     *  names: PYREHEART/TEMPEST/UMBRA/TITANFIST/THE WARDEN/
     *  WINTERFALL/HEARTWOOD/SOULFORGE. Old names + new names
     *  both work as command aliases. */
    public static final java.util.Map<String, String> ALIASES =
            java.util.Map.ofEntries(
                    java.util.Map.entry("pyreheart", "emberheart"),
                    java.util.Map.entry("ember", "emberheart"),
                    java.util.Map.entry("tempest", "stormborn"),
                    java.util.Map.entry("storm", "stormborn"),
                    java.util.Map.entry("umbra", "voidwalker"),
                    java.util.Map.entry("void", "voidwalker"),
                    java.util.Map.entry("titanfist", "stonefist"),
                    java.util.Map.entry("stone", "stonefist"),
                    java.util.Map.entry("thewarden", "warden"),
                    java.util.Map.entry("winterfall", "frost"),
                    java.util.Map.entry("heartwood", "wood"),
                    java.util.Map.entry("soulforge", "spectral"));

    @Nullable
    public static Power byId(String id) {
        if (id == null) return null;
        String key = id.toLowerCase().replace(" ", "")
                .replace("_", "").replace("-", "");
        String resolved = ALIASES.getOrDefault(key, id.toLowerCase());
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
