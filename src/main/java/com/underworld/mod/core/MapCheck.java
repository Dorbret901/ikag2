package com.underworld.mod.core;

import java.util.ArrayList;
import java.util.List;

/** Recognises the Midtown map by blocks of the original restaurant, and plans the four objects the game needs. */
public final class MapCheck {
   private MapCheck() {}

   public record Mark(int x, int y, int z, String block) {}
   public interface Blocks { String at(int x, int y, int z); }
   public record Result(boolean isMidtown, int matched, int total, List<Mark> missing, List<String> problems) {
      public boolean canPrepare() { return isMidtown && problems.isEmpty(); }
   }

   /** Share of marks that must match, so that small edits by the player are tolerated. */
   public static final double NEEDED = 0.75;

   public static final List<Mark> FINGERPRINT = List.of(
      new Mark(-492, -13, -292, "minecraft:oak_wall_sign"),
      new Mark(-494, -15, -292, "minecraft:oak_door"),
      new Mark(-494, -14, -292, "minecraft:oak_door"),
      new Mark(-494, -14, -288, "minecraft:iron_door"),
      new Mark(-502, -16, -293, "minecraft:birch_stairs"),
      new Mark(-499, -16, -295, "minecraft:birch_stairs"),
      new Mark(-499, -16, -290, "minecraft:birch_stairs"),
      new Mark(-496, -16, -290, "minecraft:birch_stairs"),
      new Mark(-495, -16, -292, "minecraft:jungle_stairs"),
      new Mark(-500, -16, -291, "minecraft:oak_fence"),
      new Mark(-497, -16, -290, "minecraft:oak_fence"),
      new Mark(-499, -15, -294, "minecraft:green_carpet"),
      new Mark(-501, -17, -297, "minecraft:jungle_planks"),
      new Mark(-499, -17, -297, "minecraft:jungle_planks"),
      new Mark(-497, -17, -297, "minecraft:jungle_planks"),
      new Mark(-495, -17, -297, "minecraft:jungle_planks"),
      new Mark(-500, -16, -289, "minecraft:black_terracotta"),
      new Mark(-494, -16, -296, "minecraft:black_terracotta"),
      new Mark(-494, -16, -287, "minecraft:black_terracotta"),
      new Mark(-498, -17, -289, "minecraft:sandstone"),
      new Mark(-498, -15, -289, "minecraft:birch_planks"),
      new Mark(-499, -13, -294, "minecraft:glowstone"),
      new Mark(-494, -14, -297, "minecraft:glass"),
      new Mark(-494, -13, -294, "minecraft:end_stone"));

   public static final List<Mark> OBJECTS = List.of(
      new Mark(-497, -16, -294, "minecraft:lectern"), new Mark(-495, -16, -296, "minecraft:smoker"),
      new Mark(-496, -16, -296, "minecraft:barrel"), new Mark(-496, -16, -293, "minecraft:crafting_table"));

   public static Result check(Blocks world) {
      int matched = 0;
      List<String> problems = new ArrayList<>();
      List<String> examples = new ArrayList<>();
      for (Mark m : FINGERPRINT) {
         String found = world.at(m.x(), m.y(), m.z());
         if (found.equals(m.block())) matched++;
         else if (examples.size() < 3)
            examples.add(at(m) + ": harusnya " + name(m.block()) + ", ada " + name(found));
      }
      boolean midtown = matched >= Math.ceil(FINGERPRINT.size() * NEEDED);
      List<Mark> missing = new ArrayList<>();
      if (!midtown) {
         problems.add("Restoran asli tidak dikenali (" + matched + "/" + FINGERPRINT.size() + " blok cocok).");
         problems.addAll(examples);
         problems.add("Pakai salinan map Midtown by BasVerhagen 3.4 (1.20.1).");
      } else {
         for (Mark o : OBJECTS) {
            String found = world.at(o.x(), o.y(), o.z());
            if (found.equals(o.block())) continue;
            if (found.equals("minecraft:air")) missing.add(o);
            else problems.add("Posisi " + name(o.block()) + " (" + at(o) + ") terisi " + name(found) + ". Kosongkan dulu.");
         }
      }
      return new Result(midtown, matched, FINGERPRINT.size(), missing, problems);
   }

   private static String at(Mark m) { return m.x() + " " + m.y() + " " + m.z(); }
   private static String name(String id) { return id.substring(id.indexOf(':') + 1); }
}
