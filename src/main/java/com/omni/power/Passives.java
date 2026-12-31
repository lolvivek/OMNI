package com.omni.power;

import java.util.List;

/**
 * Plain-English passive list for the K Origin page
 * (dev57). Only the real passives of each power, written
 * simply: what it does + how to use it. No old generic
 * rows. Effects live in OmniLogic/ModEvents.
 */
public final class Passives {
    private Passives() {}

    public record Passive(String name, String description,
                          String iconPath) {}

    /** 1st, 2nd, 3rd, 4th... for the Origin page. */
    public static String ordinal(int n) {
        return switch (n) {
            case 1 -> "1st";
            case 2 -> "2nd";
            case 3 -> "3rd";
            default -> n + "th";
        };
    }

    private static Passive p(String text) {
        return new Passive("", text, "node/passive.png");
    }

    public static List<Passive> forPower(Power power) {
        return switch (power.id()) {
            case "emberheart" -> List.of(
                p("Fire cannot hurt you. Always on, "
                        + "nothing to press."),
                p("Hold raw food and hold right-click "
                        + "to cook it in your hand."),
                p("Hold a stick and right-click to "
                        + "turn it into a torch."),
                p("Sneak and right-click a furnace, "
                        + "campfire, candle or anything that "
                        + "can burn to light it. Double-sneak "
                        + "stops the furnace connection."),
                p("Your fire attacks set the target or "
                        + "block you aim at on fire."));
            case "stormborn" -> List.of(
                p("You always run faster. Nothing "
                        + "to press."),
                p("Double-sneak to turn your electric "
                        + "charge on or off. While it is on, "
                        + "nearby redstone gets power, and "
                        + "redstone dust in your hand and "
                        + "your suit get charged."),
                p("Sneak and right-click redstone with "
                        + "an empty hand to power the whole "
                        + "chunk. Double-sneak to stop it."));
            case "voidwalker" -> List.of(
                p("You can see in the dark. Always on."),
                p("Sneak in darkness and mobs lose "
                        + "you. They cannot find you."),
                p("Fall damage is half for you."),
                p("You can look Endermen in the eyes. "
                        + "They will not get angry."));
            case "stonefist" -> List.of(
                p("You are very hard to knock back. "
                        + "Always on."),
                p("Sneak and jump to travel through "
                        + "earth. Aim down to dig in, aim "
                        + "forward for a tunnel, aim up to "
                        + "make stairs out. Only natural "
                        + "earth, never player builds."),
                p("Double-sneak to open an earth path "
                        + "in front of you. It closes again "
                        + "after a few seconds."),
                p("Press K and use Repair ground to "
                        + "bring back destroyed ground near "
                        + "you, in its original block type."));
            case "warden" -> List.of(
                p("In Normal mode, tap sneak to sense "
                        + "movement. Moving things near you "
                        + "show through walls for 2 seconds."),
                p("In Battle mode you are blind like "
                        + "the real Warden. Mobs and players "
                        + "glow red, players within 60 "
                        + "blocks. Only you see it."),
                p("Sonic boom damage is half for you."),
                p("Battle form is a real Warden: "
                        + "about 200 HP, heavy armor, "
                        + "knockback cannot move you. "
                        + "Attack button and Super Punch "
                        + "hit for about 30 and disable "
                        + "shields. Sonic boom ignores "
                        + "armor."));
            case "frost" -> List.of(
                p("You cannot freeze at all. Powder "
                        + "snow and freeze damage never "
                        + "hurt you."),
                p("You move faster on ice and snow."),
                p("You can walk on water. It freezes "
                        + "under your feet. Sneak to turn "
                        + "this off."));
            case "wood" -> List.of(
                p("You heal slowly near trees and "
                        + "in forests. Nothing to press."),
                p("Stand or swim in water, or stand "
                        + "in rain, and your hunger slowly "
                        + "fills up."),
                p("Poison cannot hurt you."));
            case "spectral" -> List.of(
                p("Your Soul Sword appears when you "
                        + "enter Battle or an enemy is near. "
                        + "It fights and blocks for you for "
                        + "40 seconds, then needs 18 seconds "
                        + "to recharge. Double-sneak to "
                        + "turn it on or off."));
            case "archeart" -> List.of(
                p("Press K to open the Workshop and "
                        + "build your suits there."),
                p("Your suit can fly. Double-jump to "
                        + "start flying, press your Sprint "
                        + "key for afterburner, hold Sneak "
                        + "to go down and land."),
                p("Your suit uses 15% less power "
                        + "while flying and standing."),
                p("Lightning charges your suit. "
                        + "Thunder will not destroy it."));
            default -> List.of(p(power.passiveDescription()));
        };
    }
}
