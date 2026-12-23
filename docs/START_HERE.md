# Omni — Start Here (simple version) 🗿

You got 2 files:
- **omni-2.2.0.jar** = the playable mod
- **omni-mod-source.zip** = the full project your AI will edit

## 1. Play it (2 minutes)

1. Install **Forge 1.20.1** in Minecraft.
2. Put `omni-2.2.0.jar` in your Minecraft `mods` folder.
3. Start the game. Make a world with **cheats ON**.
4. Type: `/omni set emberheart`
5. Press **R** = use power (bare hand). **Z/X** or **V** = change move. **K** = stats. **H** = heal. **B** = battle mode. (All keys rebindable in Controls; hints follow your bindings.)

Want all abilities unlocked for testing? Type: `/omni mastery 100`
(mastery caps at 100; abilities unlock at 0/15/35/60/85;
press K then the Passives tab to see your passives)
Then press X/Z (or V) to switch abilities and spam R at zombies. 🔥

Normal gameplay (no cheats): find a **Power Scroll** (structure chests, rare mob drops, or craft paper + Catalyst + rare items) and right-click it to learn it as your **Main Power** - one per player, permanent, choose carefully! Another scroll will not change it (and won't be consumed).

## 2. Continue building with your AI

1. Unzip `omni-mod-source.zip`.
2. Open that folder in your AI tool (Cursor / Claude Code / etc).
3. **Start every session with this exact line:**

> Read AGENTS.md first. Follow its rules and checklists. Build with ./gradlew build to verify before you say it's done.

That one line stops your AI from guessing and breaking things.

## 3. Copy-paste prompts

**Add your own power** (change the names/abilities to yours):
> Read AGENTS.md first. Add a new power using docs/POWER_TEMPLATE.md.
> Name: Limitless. Ability 1: push all nearby enemies away.
> Ability 2: teleport where I look. Ability 3: big damaging orb in front of me.
> Register it, then build to verify.

**Fix a bug:**
> Read AGENTS.md first. This is broken: [describe what happened].
> Here is the screenshot/log: [attach it]. Find the cause, fix only that, build to verify.

**Understand the code:**
> Read AGENTS.md first. Explain like I'm 5: how do Power Scrolls work in this mod? Which files do what?

## 4. If something breaks

- Game crashes on start → check you are on **Forge 1.20.1** (not Fabric, not 1.21).
- R/Z/X/V/K do nothing → Options → Controls → Omni, check the keys aren't conflicting.
- Still broken → screenshot it (or send the crash log) to me or your AI with the bug prompt above.

## Remember

- Your AI edits the **source zip folder**, then builds a new jar. You replace the old jar in `mods`.
- One power = one new file + one registration line. If your AI wants to rewrite everything, stop it — that's wrong for this project.
