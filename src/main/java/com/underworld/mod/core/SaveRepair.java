package com.underworld.mod.core;

import java.util.HashSet;
import java.util.Set;

/** Fixes references in a loaded save that would otherwise crash the game or leave orders hanging. */
public final class SaveRepair {
   private SaveRepair() {}

   public static int repair(Simulation s) {
      int fixes = 0;
      int nodes = s.city.nodes.size(), lots = s.city.lots.size();
      for (Npc n : s.npcs) {
         if (n.home < 0 || n.home >= lots) { n.home = 0; fixes++; }
         if (n.work < 0 || n.work >= lots) { n.work = n.home; fixes++; }
         if (n.node < 0 || n.node >= nodes || n.destination < 0 || n.destination >= nodes
               || n.path.stream().anyMatch(p -> p < 0 || p >= nodes)) {
            n.node = n.destination = s.door(n.home);
            n.path.clear();
            n.edgeProgress = 0;
            fixes++;
         }
      }
      Set<Integer> seen = new HashSet<>();
      int before = s.shop.orders.size();
      s.shop.orders.removeIf(o -> o.customer < 1 || o.customer > s.npcs.size() || !seen.add(o.customer));
      fixes += before - s.shop.orders.size();
      Set<Integer> staff = new HashSet<>();
      before = s.shop.staff.size();
      s.shop.staff.removeIf(t -> t.npc < 1 || t.npc > s.npcs.size() || !staff.add(t.npc));
      return fixes + before - s.shop.staff.size();
   }
}
