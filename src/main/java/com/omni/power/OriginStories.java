package com.omni.power;

import java.util.Map;

/**
 * Full dramatic origin story per power (dev56), shown on
 * the K Origin page above the passive list. The short
 * originStory() on each power stays the one-line version.
 * Paragraphs separated by blank lines.
 */
public final class OriginStories {
    private OriginStories() {}

    private static final Map<String, String> STORIES = Map.of(
        "emberheart",
        "The fire took everything first - the roof, the air, "
        + "the way out. Smoke filled your lungs and the world "
        + "narrowed to one burning heartbeat that refused, "
        + "absolutely refused, to stop.\n\n"
        + "In that last moment something ancient and feathered "
        + "screamed inside the flames, and the fire bent around "
        + "you like it had recognised its own. You walked out of "
        + "the ruin carrying the blaze in your chest.\n\n"
        + "Now the Phoenix Sovereign lives in that heartbeat. "
        + "Fire cannot claim what it already failed to kill.",
        "stormborn",
        "The sky split open above you and the lightning did not "
        + "miss - it chose. A white-hot lance tore through the "
        + "rain, through your body, and out the other side of "
        + "death itself.\n\n"
        + "You should have fallen. Instead your veins lit up like "
        + "copper wire and every hair on your skin stood toward "
        + "the storm, begging for more. The thunder rolled away "
        + "almost respectfully.\n\n"
        + "The Living Tempest never left. It simply learned to "
        + "walk at your speed.",
        "voidwalker",
        "The fall was endless, or the Enderman's eyes were - "
        + "afterwards, you could never say which darkness came "
        + "first. The void reached for you with cold, patient "
        + "hands, certain that everything that falls belongs to it.\n\n"
        + "You stepped sideways. Not back, not up - sideways, "
        + "through a crack in the world that should not exist, "
        + "and the void closed its hands on empty air.\n\n"
        + "The Void Walker remembers that crack. It is always "
        + "one step away.",
        "stonefist",
        "The explosion threw the mountain at you, and the "
        + "mountain won. Stone pinned your chest, dust filled "
        + "your mouth, and the weight of the whole earth pressed "
        + "down to finish what the blast started.\n\n"
        + "Under the rubble, your fist closed. Slowly - then all "
        + "at once - the stone pushed back. The ground itself "
        + "decided you were not buried. You were planted.\n\n"
        + "The World Breaker rose out of the crater, and the "
        + "mountain has been careful around you ever since.",
        "warden",
        "In the deep dark, you made a sound. One small, stupid "
        + "sound - and something enormous turned its head. The "
        + "sculk whispered your heartbeat across the cavern like "
        + "a dinner bell.\n\n"
        + "The Warden came through the dark the way nightmares "
        + "do: slowly, certainly, listening. It stopped close "
        + "enough that you felt its breath... and then it let "
        + "you live, as if it had heard something in you worth "
        + "keeping.\n\n"
        + "Now the deep dark listens through you. The Warden of "
        + "the Deep Dark hears everything.",
        "frost",
        "The cold was gentle at first. That is how it kills - "
        + "softly, politely, slowing your heart one quiet beat "
        + "at a time while the snow tucked you in.\n\n"
        + "But somewhere under the ice, your heart made a "
        + "decision: if winter wanted it, winter would have to "
        + "live there. The frost rushed in - and found the door "
        + "already open, the throne already waiting.\n\n"
        + "The Winter Sovereign does not fear the cold. The cold "
        + "is home now.",
        "wood",
        "The poison rooted you where you stood. Vines of pain "
        + "climbed your legs, your vision bloomed with false "
        + "flowers, and the forest floor rose up to claim another "
        + "quiet body.\n\n"
        + "But the forest is older than poison, and kinder. Real "
        + "roots found you first. They drank the venom out of "
        + "your blood and replaced it with sap, sunlight and "
        + "slow green patience.\n\n"
        + "You did not escape the forest. You became part of it - "
        + "the Heart of the Forest, still growing.",
        "spectral",
        "Wither ate at your edges while soul fire burned blue "
        + "around you, and your soul - that stubborn, shining "
        + "thing - began to come apart like smoke.\n\n"
        + "So it did what souls in a forge do. It folded. It "
        + "hammered itself against the anvil of almost-dying, "
        + "again and again, until what remained was not smoke "
        + "at all. It was a blade.\n\n"
        + "The Soulforge Sovereign carries that blade still. It "
        + "remembers every strike that made it.",
        "archeart",
        "The blow that should have ended you met your armor "
        + "instead - and the armor paid the price. Plates "
        + "shattered, straps snapped, and you fell alive inside "
        + "a ruin of broken metal.\n\n"
        + "Then the pieces moved. Redstone dust in the wreckage "
        + "caught light like a heartbeat, and the broken suit "
        + "reforged itself around that burning core, plate by "
        + "plate, choosing you as its heart.\n\n"
        + "The Heart of the Storm does not wear armor. The armor "
        + "wears a promise: never again.");

    public static String forPower(Power power) {
        return STORIES.getOrDefault(power.id(),
                power.originStory());
    }
}
