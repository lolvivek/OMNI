package com.omni.power;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The branching mastery skill tree for a power (v2.0.0).
 *
 * Shape: shared basics first (COMMON abilities M0/M15 + passive
 * spine M10/25/40/55/70/90), then at mastery 35 the tree FORKS
 * into Branch A and Branch B, each with its own M35 / M60 / M85
 * ult abilities. The player clicks a branch in the K screen to
 * choose; that branch continues and the other is locked FOREVER
 * (per power, saved in player data). M100 capstone on top.
 *
 * No constant aura node anymore - v2.0.0 removed the laggy M90/M100
 * body particles. M90 is Master's Focus (+10% damage), capstone is
 * +20% damage + upgraded ult + title.
 *
 * This class only describes nodes for the screen; effects live in
 * OmniData (maths) and OmniLogic/ModEvents (passives, choices).
 */
public final class SkillTree {
    private SkillTree() {}

    public enum Kind { ABILITY, PASSIVE, CAPSTONE }

    /**
     * @param mastery     unlock level
     * @param name        node title
     * @param description hover tooltip line
     * @param iconPath    texture path under assets/omni/textures/gui/
     * @param kind        ability / passive / capstone (frame colour)
     * @param branch      COMMON / A / B - which fork this node is on
     * @param abilityIndex index into power.abilities(), -1 for passives
     */
    public record Node(int mastery, String name, String description,
                       String iconPath, Kind kind, Branch branch,
                       int abilityIndex) {}

    public static List<Node> nodesFor(Power power) {
        List<Node> nodes = new ArrayList<>();
        List<Ability> abilities = power.abilities();
        for (int i = 0; i < abilities.size(); i++) {
            Ability a = abilities.get(i);
            String branchTag = a.branch() == Branch.COMMON ? ""
                    : " [" + (a.branch() == Branch.A
                            ? power.branchAName() : power.branchBName()) + "]";
            String desc = (a.description().isEmpty()
                    ? "Stamina cost: " + (int) a.staminaCost()
                    : a.description() + " (stamina " + (int) a.staminaCost() + ")")
                    + branchTag;
            nodes.add(new Node(a.unlockMastery(), a.name(), desc,
                    "ability/" + power.id() + "_" + i + ".png",
                    Kind.ABILITY, a.branch(), i));
        }
        nodes.add(passive(10, "Growing Power", "+10% ability damage.", "node/damage.png"));
        nodes.add(passive(25, "Efficient Flow", "Abilities cost 10% less stamina.", "node/stamina.png"));
        nodes.add(passive(40, power.passiveName(), power.passiveDescription(), "node/passive.png"));
        nodes.add(passive(55, "Master's Edge", "+15% ability damage.", "node/damage.png"));
        nodes.add(passive(70, "Deep Reserves", "+50% stamina regeneration.", "node/regen.png"));
        nodes.add(passive(90, "Master's Focus",
                "+10% ability damage. (No constant aura - clean and lag-free.)",
                "node/aura.png"));
        nodes.add(new Node(100, "CAPSTONE: " + power.capstoneTitle(),
                "+20% damage, upgraded ult, title earned. No constant aura.",
                "node/capstone.png", Kind.CAPSTONE, Branch.COMMON, -1));
        nodes.sort(Comparator.comparingInt(Node::mastery)
                .thenComparingInt(n -> n.branch().ordinal()));
        return nodes;
    }

    private static Node passive(int mastery, String name, String desc, String icon) {
        return new Node(mastery, name, desc, icon, Kind.PASSIVE, Branch.COMMON, -1);
    }
}
