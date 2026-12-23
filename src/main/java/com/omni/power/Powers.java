package com.omni.power;

import com.omni.power.impl.EmberheartPower;
import com.omni.power.impl.StonefistPower;
import com.omni.power.impl.StormbornPower;
import com.omni.power.impl.VoidwalkerPower;
import com.omni.power.impl.WardenPower;
import com.omni.power.impl.FrostPower;
import com.omni.power.impl.WoodPower;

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
        // register(new MyCustomPower());   // <-- your powers go here
    }

    private Powers() {}

    public static void register(Power power) {
        ALL.add(power);
    }

    public static List<Power> all() { return List.copyOf(ALL); }

    @Nullable
    public static Power byId(String id) {
        for (Power p : ALL) if (p.id().equals(id)) return p;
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
