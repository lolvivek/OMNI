package com.omni.power.armor;

/**
 * Sneak + Jump faceplate gesture (owner design, plan
 * docs/ARMOR_POWER_PLAN.md "Faceplate: sneak + jump
 * toggles faceplate open/close"). Pure logic, no
 * Minecraft imports, unit-tested in TestOmni. Client
 * glue is ClientSetup.clientTick, server glue is
 * SuitLogic.toggleFaceplate.
 *
 * Order contract: Sneak HELD first, then a Jump PRESS
 * edge toggles the faceplate exactly once per press,
 * on the ground, airborne and while suit-flying.
 * Releasing and pressing Jump again (Sneak still held)
 * toggles back - repeat works. Holding Jump never
 * re-toggles (press edges only, counted by the client
 * from the Jump binding's click queue + isDown edge).
 *
 * No conflicts, by construction:
 * - The combo press is CONSUMED for flight: it never
 *   counts toward the double-jump takeoff (grounded
 *   double-tap or airborne press) and never toward
 *   double-tap-to-land, and it clears any half-finished
 *   double-tap so the next plain Jump cannot pair with
 *   it. Jump ALONE still takes off / ascends / lands.
 * - Sneak ALONE still descends/lands while flying.
 *   Holding BOTH keys down after the toggle keeps the
 *   established sneak+jump hover cancel (descend +
 *   ascend); releasing Jump resumes the descend. Only
 *   the press edge is the faceplate.
 * - Dead suit (Power 0) still toggles: the faceplate
 *   opening is the dead-suit exit affordance, so Power
 *   is deliberately NOT an input here.
 */
public final class FaceplateCombo {
    private FaceplateCombo() {}

    /**
     * Faceplate toggles owed for this tick's Jump press
     * edges: one per press while Sneak is held and a
     * suit is worn in Battle (spectator excluded).
     * Ground/air/flying deliberately do not gate it.
     */
    public static int toggles(boolean suitWorn,
                              boolean spectator,
                              boolean sneakHeld,
                              int jumpPresses) {
        if (!suitWorn || spectator || !sneakHeld
                || jumpPresses <= 0) {
            return 0;
        }
        return jumpPresses;
    }

    /**
     * Jump presses the flight handler may still see:
     * combo presses are consumed (0), every other press
     * passes through untouched (jump alone = takeoff /
     * ascend / double-tap land, exactly as before).
     */
    public static int flightPresses(boolean suitWorn,
                                    boolean spectator,
                                    boolean sneakHeld,
                                    int jumpPresses) {
        return toggles(suitWorn, spectator, sneakHeld,
                jumpPresses) > 0 ? 0 : Math.max(0, jumpPresses);
    }

    /** Server gate, re-checked on the toggle packet:
     *  Battle + a real locked design + not spectator.
     *  Power, ground and flying never block it. */
    public static boolean canToggle(boolean battleMode,
                                    boolean hasDesign,
                                    boolean spectator) {
        return battleMode && hasDesign && !spectator;
    }
}
