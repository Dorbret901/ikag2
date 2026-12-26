package com.underworld.mod;

import com.underworld.mod.core.SaveCodec;
import com.underworld.mod.core.SaveRepair;
import com.underworld.mod.core.Simulation;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import org.slf4j.LoggerFactory;

public class SimState extends PersistentState {
   public Simulation sim;
   public byte[] unreadable;
   /** Copy of the data as it was before this version first opened it. */
   public byte[] backup;
   private static final int FORMAT = 3;
   public long lastTime;
   public long ticks;

   public static SimState get(MinecraftServer server) {
      return server.getOverworld().getPersistentStateManager().getOrCreate(SimState::read, SimState::new, "underworld_manhattan");
   }

   private static SimState read(NbtCompound nbt) {
      SimState s = new SimState();
      if (nbt.contains("sim")) {
         byte[] data = nbt.getByteArray("sim");
         try {
            s.sim = SaveCodec.load(data);
            if (nbt.getInt("format") < FORMAT) s.backup = data;
            int fixes = SaveRepair.repair(s.sim);
            if (fixes > 0) {
               s.backup = data;
               LoggerFactory.getLogger("underworld").warn("Repaired {} broken entries in the city save", fixes);
            }
         } catch (RuntimeException e) {
            s.unreadable = data;
            LoggerFactory.getLogger("underworld").error("City save is unreadable; keeping it untouched", e);
         }
      }
      if (s.backup == null && nbt.contains("simBackup")) s.backup = nbt.getByteArray("simBackup");
      s.lastTime = nbt.getLong("lastTime");
      s.ticks = nbt.getLong("ticks");
      return s;
   }

   @Override
   public NbtCompound writeNbt(NbtCompound nbt) {
      if (sim != null) nbt.putByteArray("sim", SaveCodec.save(sim));
      else if (unreadable != null) nbt.putByteArray("sim", unreadable);
      if (backup != null) nbt.putByteArray("simBackup", backup);
      nbt.putInt("format", FORMAT);
      nbt.putLong("lastTime", lastTime);
      nbt.putLong("ticks", ticks);
      return nbt;
   }
}
