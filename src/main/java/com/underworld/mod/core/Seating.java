package com.underworld.mod.core;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Keeps each person on the same chair (or work spot) until they leave. */
public final class Seating {
   private final Map<Integer, Integer> taken = new HashMap<>(); // person -> place
   private final int places;

   public Seating(int places) { this.places = places; }

   /** Frees the places of everyone who is no longer present. */
   public void keepOnly(Set<Integer> present) { taken.keySet().retainAll(present); }

   /** The person's place, a free one, or -1 when full. */
   public int claim(int person) {
      Integer mine = taken.get(person);
      if (mine != null) return mine;
      for (int i = 0; i < places; i++) {
         if (!taken.containsValue(i)) {
            taken.put(person, i);
            return i;
         }
      }
      return -1;
   }

   public void clear() { taken.clear(); }
}
