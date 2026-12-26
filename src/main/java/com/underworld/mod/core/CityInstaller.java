package com.underworld.mod.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.stream.Stream;

/**
 * Copies the player's own copy of the city map into a new Underworld City world.
 * The map is never packaged with the mod: its author does not allow redistribution.
 */
public final class CityInstaller {
   private CityInstaller() {}

   public enum Result { INSTALLED, ALREADY, NO_TEMPLATE, NOT_EMPTY }
   public static final String MARKER = "underworld_city.txt";

   /** The folder holding region/: the place itself or up to two folders down (as extracted from a ZIP). */
   public static Path findTemplate(Path place) throws IOException {
      if (place == null || !Files.isDirectory(place)) return null;
      try (Stream<Path> folders = Files.walk(place, 2)) {
         for (Path folder : (Iterable<Path>) folders.filter(Files::isDirectory).sorted()::iterator)
            if (hasRegions(folder)) return folder;
      }
      return null;
   }

   private static boolean hasRegions(Path dir) throws IOException {
      Path region = dir.resolve("region");
      if (!Files.isDirectory(region)) return false;
      try (Stream<Path> files = Files.list(region)) {
         for (Path file : (Iterable<Path>) files::iterator)
            if (file.getFileName().toString().endsWith(".mca") && Files.size(file) > 0) return true; // also works inside a JAR
      }
      return false;
   }

   /** @param places where the map may be, in order of preference; missing ones may be null */
   public static Result install(Path world, Path... places) throws IOException {
      Path marker = world.resolve(MARKER);
      String state = Files.exists(marker) ? Files.readString(marker).trim() : "";
      if (state.equals("installed")) return Result.ALREADY;           // never copy twice over a player's changes
      if (state.isEmpty() && hasRegions(world)) return Result.NOT_EMPTY; // never overwrite an existing world
      Files.createDirectories(world);
      Files.writeString(marker, "waiting");                            // an interrupted copy is retried
      Path template = null;
      for (Path place : places) if (template == null) template = findTemplate(place);
      if (template == null) return Result.NO_TEMPLATE;
      for (String folder : List.of("region", "entities", "poi", "data")) {
         Path from = template.resolve(folder);
         if (!Files.isDirectory(from)) continue;
         Path to = Files.createDirectories(world.resolve(folder));
         try (Stream<Path> files = Files.list(from)) {
            for (Path file : (Iterable<Path>) files::iterator) {
               String name = file.getFileName().toString();
               boolean wanted = folder.equals("data") ? name.startsWith("map_") || name.equals("idcounts.dat") : name.endsWith(".mca");
               if (wanted) Files.copy(file, to.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
         }
      }
      Files.writeString(marker, "installed");
      return Result.INSTALLED;
   }
}
