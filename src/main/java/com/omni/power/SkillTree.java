package com.omni.power;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The mastery skill tree for a power: its abilities plus passive
 * nodes, sorted by unlock mastery. Generated automatically for every
 * power (including custom ones) - abilities come from the power,
 * passives are the shared progression spine:
 *
 *   M0 ability, M10 +10% damage, M15 ability, M25 -10% stamina cost,
 *   M35 ability, M40 power passive, M55 +15% damage, M60 ability,
 *   M70 +50% stamina regen, M85 ult, M90 aura, M100 capstone.
 *
 * The actual effects live in OmniData (damage/cost/regen maths) and
 * OmniLogic/ModEvents (M40 passive, aura, capstone). This class only
 * describes the nodes for the skill-tree screen.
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
     */
    public record Node(int mastery, String name, String description,
                       String iconPath, Kind kind) {}

    public static List<Node> nodesFor(Power power) {
        List<Node> nodes = new ArrayList<>();
        List<Ability> abilities = power.abilities();
        for (int i = 0; i < abilities.size(); i++) {
            Ability a = abilities.get(i);
            String desc = a.description().isEmpty()
                    ? "Stamina cost: " + (int) a.staminaCost()
                    : a.description() + " (stamina " + (int) a.staminaCost() + ")";
            nodes.add(new Node(a.unlockMastery(), a.name(), desc,
                    "ability/" + power.id() + "_" + i + ".png", Kind.ABILITY));
        }
        nodes.add(new Node(10, "Growing Power", "+10% ability damage.",
                "node/damage.png", Kind.PASSIVE));
        nodes.add(new Node(25, "Efficient Flow", "Abilities cost 10% less stamina.",
                "node/stamina.png", Kind.PASSIVE));
        nodes.add(new Node(40, power.passiveName(), power.passiveDescription(),
                "node/passive.png", Kind.PASSIVE));
        nodes.add(new Node(55, "Master's Edge", "+15% ability damage.",
                "node/damage.png", Kind.PASSIVE));
        nodes.add(new Node(70, "Deep Reserves", "+50% stamina regeneration.",
                "node/regen.png", Kind.PASSIVE));
        nodes.add(new Node(90, "Power Aura",
                "Your power radiates around you as particles.",
                "node/aura.png", Kind.PASSIVE));
        nodes.add(new Node(100, "CAPSTONE: " + power.capstoneTitle(),
                "+20% damage, blazing aura, upgraded ult. Title earned.",
                "node/capstone.png", Kind.CAPSTONE));
        nodes.sort(Comparator.comparingInt(Node::mastery));
        return nodes;
    }
}
