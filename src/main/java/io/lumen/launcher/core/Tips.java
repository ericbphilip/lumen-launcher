package io.lumen.launcher.core;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Minecraft tips. One tip is picked once per launcher start. */
public final class Tips {
    private Tips() {
    }

    public static final List<String> ALL = List.of(
            "Hold Shift to crouch. You will not fall off blocks while crouching.",
            "Beds set your respawn point. Sleep in one to skip the night.",
            "Keep a bucket of water with you. It removes lava and puts out fire.",
            "Place torches around your base to stop monsters from spawning.",
            "A shield blocks most melee attacks and arrows. Hold right click to use it.",
            "Cook raw meat in a furnace. Cooked food fills your hunger bar much more.",
            "Sprint by double tapping W. It uses more hunger, so carry food.",
            "Diamonds are best found below Y level 0. Bring a good pickaxe and torches.",
            "Always bring a bed and a bed-rock anchor when you explore far away.",
            "Trade with villagers. Farmers give good food and librarians give enchantments.",
            "Put your most valuable items in an ender chest. Its contents follow you everywhere.",
            "Use F3 to see your coordinates, the biome, and the light level.",
            "Monsters cannot spawn on slabs, glass, or buttons.",
            "Breed two cows with wheat to get more leather and beef.",
            "Use a lead on a villager to move it to your base.",
            "A diamond pickaxe can mine obsidian. It drops as an item only then.",
            "Enchant at level 30 for the best chance of strong enchantments.",
            "Use a grindstone to remove enchantments and get some experience back.",
            "Bees pollinate crops. Put a flower near the hive.",
            "Use flint and steel to light a Nether portal. Obsidian blocks make the frame.",
            "Bring blocks to the Nether so you can build a path back to your portal.",
            "Gravel and sand fall. Do not dig under them without care.",
            "Keep your hunger bar full to heal faster.",
            "Use ladders or vines to climb safely instead of pillars of dirt.",
            "Blaze rods come from blazes in Nether fortresses. They are needed for brewing.",
            "Endermen drop pearls. Use them to find and fill strongholds.",
            "Eye of ender leads you to a stronghold. Throw one and follow it.",
            "Wear a pumpkin on your head so endermen do not get angry.",
            "Sprint-jump to cross gaps faster. It costs hunger.",
            "Use F5 to change from first person to third person view.",
            "Press Q to drop an item. Hold Q to drop the whole stack.",
            "Double click to collect a stack of items into your cursor quickly.",
            "Shift click moves items between your inventory and a chest fast.",
            "Rename a mob with a name tag. Named mobs do not despawn.",
            "Tamed wolves and cats protect you. Cats scare creepers away.",
            "Use a water bucket to break your fall. Place it just before you land.",
            "Place doors and trapdoors to make an air pocket under water.",
            "Redstone repeaters make redstone signals go further.",
            "Pistons push blocks in front of them. Put a solid block behind the piston so it stays in place.",
            "Smelt cobblestone into stone and stone into smooth stone for a cleaner build.",
            "Use slabs and stairs to make builds look much better.",
            "Never dig straight down. You may fall into lava.",
            "Never dig straight up either. Gravel or lava may fall on you.",
            "Check for caves behind your walls. Monsters can spawn in dark holes.",
            "Light up your base with torches, lanterns, or glowstone.",
            "Wear a turtle shell helmet to get water breathing when you swim.",
            "Use bonemeal on crops to grow them faster.",
            "Fish for food and treasure. Use a fishing rod at a pond.",
            "Use a spyglass to see far away. It needs two copper ingots and an amethyst shard.",
            "Logs from trees are the start of almost every tool and build.",
            "Save often by sleeping in a bed. Your spawn point stays safe.",
            "Keep a spare set of tools in a chest near your bed.",
            "Use fences to keep animals in one place.",
            "Bows can be enchanted with Infinity, so you never run out of arrows.",
            "Put your XP to work. Enchant or repair gear at an anvil before you risk your life.",
            "Turn on subtitles in the sound settings so you can hear nearby monsters.");

    /** One tip for this launcher session. It changes when the launcher starts again. */
    public static final String CURRENT = ALL.get(ThreadLocalRandom.current().nextInt(ALL.size()));
}
