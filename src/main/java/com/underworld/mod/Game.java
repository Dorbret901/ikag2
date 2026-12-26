package com.underworld.mod;

import com.underworld.mod.core.*;
import com.underworld.mod.core.AnimationController.Gesture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.state.property.Properties;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.dimension.DimensionOptions;
import org.slf4j.LoggerFactory;

/** Server side: simulation clock, NPC bodies, dialogue and business actions. */
public final class Game {
   private Game() {}

   public static final Identifier DIALOGUE = UnderworldMod.id("dialogue"), CHOOSE = UnderworldMod.id("choose"),
      HUD = UnderworldMod.id("hud"), SETUP = UnderworldMod.id("setup"), PREPARE = UnderworldMod.id("prepare"), BUSINESS = UnderworldMod.id("business"), ACTION = UnderworldMod.id("action");
   private static final int MAX_BODIES = 30;
   private static final Map<Integer, NpcEntity> bodies = new HashMap<>();
   private static final Map<Integer, Integer> talkingTo = new HashMap<>(); // entity id -> resident id
   private static boolean checked, active;
   private static int joinTicks;
   private static int cleanCooldown;
   private static final Seating seats = new Seating(MapData.SEATS.length);
   private static final Seating spots = new Seating(MapData.WORK_SPOTS.length);

   /** Non-null only in an Underworld City world. */
   private static CityInstaller.Result city;
   private static String cityError;

   private static Path cityFolder() {
      return FabricLoader.getInstance().getConfigDir().resolve("underworld").resolve("city");
   }

   /** Runs before any chunk is loaded, so the map files can be put in place. */
   static void starting(MinecraftServer server) {
      DimensionOptions overworld = server.getRegistryManager().get(RegistryKeys.DIMENSION).get(DimensionOptions.OVERWORLD);
      if (overworld == null || overworld.chunkGenerator().getBiomeSource().getBiomes().stream()
            .noneMatch(biome -> biome.matchesId(UnderworldMod.id("city")))) return;
      try {
         Files.createDirectories(cityFolder());
         Path bundled = FabricLoader.getInstance().getModContainer("underworld")
            .flatMap(mod -> mod.findPath("underworld_city")).orElse(null); // present in a locally packed JAR
         city = CityInstaller.install(server.getSavePath(WorldSavePath.ROOT), cityFolder(), bundled);
      } catch (IOException e) {
         city = CityInstaller.Result.NO_TEMPLATE;
         cityError = e.toString();
         LoggerFactory.getLogger("underworld").error("Could not copy the city map", e);
      }
   }

   /** Keeps the player out of the void and says where the map belongs. */
   private static void waitForMap(MinecraftServer server, ServerPlayerEntity player) {
      ServerWorld w = server.getOverworld();
      int[] p = MapData.SPAWN;
      for (int x = -2; x <= 2; x++)
         for (int z = -2; z <= 2; z++) {
            BlockPos floor = new BlockPos(p[0] + x, p[1] - 1, p[2] + z);
            if (w.getBlockState(floor).isAir()) w.setBlockState(floor, Blocks.BARRIER.getDefaultState());
         }
      player.teleport(w, p[0] + 0.5, p[1], p[2] + 0.5, -90f, 10f);
      player.fallDistance = 0;
      player.setSpawnPoint(World.OVERWORLD, pos(p), -90f, true, false);
      player.sendMessage(Text.literal("Underworld City: peta kota belum ada. Salin folder map Midtown ke " + cityFolder()
         + " lalu keluar dan buka dunia ini lagi." + (cityError == null ? "" : " (" + cityError + ")")), false);
   }

   static void reset() {
      city = null;
      cityError = null;
      bodies.clear();
      talkingTo.clear();
      checked = active = false;
      joinTicks = 0;
      cleanCooldown = 0;
      seats.clear();
      spots.clear();
   }

   private static BlockPos pos(int[] p) { return new BlockPos(p[0], p[1], p[2]); }

   private static String blockId(ServerWorld w, int x, int y, int z) {
      BlockPos p = new BlockPos(x, y, z);
      w.getChunk(x >> 4, z >> 4); // loads the chunk, so an unloaded chunk is never mistaken for a wrong map
      return Registries.BLOCK.getId(w.getBlockState(p).getBlock()).toString();
   }

   private static MapCheck.Result inspect(ServerWorld w) {
      return MapCheck.check((x, y, z) -> blockId(w, x, y, z));
   }

   /** Resumes a saved city, or shows the setup screen for a world that has none. */
   private static void startUp(MinecraftServer server, ServerPlayerEntity player) {
      checked = true;
      SimState state = SimState.get(server);
      if (state.unreadable != null) {
         player.sendMessage(Text.literal("Underworld: data kota tidak bisa dibaca. Tidak ada yang diubah; cek logs/latest.log."), false);
         return;
      }
      if (state.sim != null) {
         active = true; // saved progress is never blocked by later block changes
         return;
      }
      if (player.getServerWorld() != server.getOverworld()) {
         player.sendMessage(Text.literal("Underworld: kembali ke Overworld, lalu tekan B untuk menyiapkan dunia."), false);
         return;
      }
      if (city == CityInstaller.Result.NO_TEMPLATE) {
         waitForMap(server, player);
         return;
      }
      MapCheck.Result r = inspect(server.getOverworld());
      if (city != null && r.canPrepare()) {
         prepare(server, player); // a new city world needs no confirmation
         return;
      }
      List<String> lines = new ArrayList<>();
      if (r.canPrepare()) {
         lines.add("Map Midtown dikenali (" + r.matched() + "/" + r.total() + " blok cocok).");
         lines.add(r.missing().isEmpty() ? "Semua fasilitas sudah ada." : "Akan dipasang di ruang kosong Uncle Paul's:");
         for (MapCheck.Mark m : r.missing()) lines.add("- " + m.block().substring(10) + " di " + m.x() + " " + m.y() + " " + m.z());
         lines.add("Spawn dunia dan posisi Anda dipindah ke dalam restoran.");
      } else {
         lines.addAll(r.problems());
         lines.add("Tidak ada yang diubah. Tekan B untuk memeriksa lagi.");
      }
      PacketByteBuf b = PacketByteBufs.create();
      b.writeBoolean(r.canPrepare());
      b.writeVarInt(lines.size());
      for (String line : lines) b.writeString(line);
      ServerPlayNetworking.send(player, SETUP, b);
   }

   /** Called only after the player confirms; checks again before touching anything. */
   private static void prepare(MinecraftServer server, ServerPlayerEntity player) {
      SimState state = SimState.get(server);
      ServerWorld w = server.getOverworld();
      if (state.sim != null || state.unreadable != null || player.getServerWorld() != w) return;
      MapCheck.Result r = inspect(w);
      if (!r.canPrepare()) {
         startUp(server, player);
         return;
      }
      for (MapCheck.Mark m : r.missing()) {
         BlockState block = switch (m.block()) {
            case "minecraft:lectern" -> Blocks.LECTERN.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.WEST);
            case "minecraft:smoker" -> Blocks.SMOKER.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.WEST);
            case "minecraft:barrel" -> Blocks.BARREL.getDefaultState().with(Properties.FACING, Direction.WEST);
            default -> Blocks.CRAFTING_TABLE.getDefaultState();
         };
         w.setBlockState(new BlockPos(m.x(), m.y(), m.z()), block);
      }
      int[] p = MapData.SPAWN;
      w.setSpawnPos(pos(p), -90f);
      player.setSpawnPoint(World.OVERWORLD, pos(p), -90f, true, false); // exact respawn inside the shop
      state.sim = Simulation.create(w.getSeed(), 30);
      w.setTimeOfDay(0L);
      state.lastTime = 0L;
      state.markDirty();
      active = true;
      player.teleport(w, p[0] + 0.5, p[1], p[2] + 0.5, -90f, 10f);
      player.fallDistance = 0;
      player.sendMessage(Text.literal("Map Midtown Manhattan karya basverhagen."), false);
      player.sendMessage(Text.literal("Selamat datang di Uncle Paul's. Klik kanan warga untuk bicara. Tekan B untuk bisnis."), false);
   }

   static void tick(MinecraftServer server) {
      List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();
      if (players.isEmpty()) return;
      ServerPlayerEntity player = players.get(0);
      if (!checked && ++joinTicks > (city == null ? 40 : 1)) startUp(server, player);
      if (!active) return;
      SimState state = SimState.get(server);
      ServerWorld world = server.getOverworld();
      long now = world.getTimeOfDay();
      long delta = now - state.lastTime;
      if (delta < 0) delta = Math.floorMod(delta, 24000L);
      state.lastTime = now;
      int[] door = MapData.SPAWN;
      state.sim.playerAtShop = player.getServerWorld() == world && player.squaredDistanceTo(door[0] + 0.5, door[1], door[2] + 0.5) < 256;
      state.ticks += Math.min(delta, 24000L) * 60L;
      for (int i = 0; i < 100 && state.ticks >= 1000L; i++) {
         state.ticks -= 1000L;
         state.sim.step();
         state.markDirty();
      }
      if (cleanCooldown > 0) cleanCooldown--;
      if (server.getTicks() % 10 == 0) {
         if (player.getServerWorld() == world) updateBodies(world, state.sim, player);
         sendHud(player, state.sim);
      }
   }

   private static void updateBodies(ServerWorld world, Simulation sim, ServerPlayerEntity player) {
      int shopNode = sim.door(sim.city.first(CityPlan.Kind.PIZZA).id());
      Set<Integer> diners = new HashSet<>(), workers = new HashSet<>();
      for (Npc n : sim.npcs) {
         if (n.node != n.destination || n.node != shopNode) continue;
         if (n.activity == Types.Activity.DINING) diners.add(n.id);
         else if (n.activity == Types.Activity.WORK && sim.shop.staffFor(n.id) != null) workers.add(n.id);
      }
      seats.keepOnly(diners);
      spots.keepOnly(workers);
      Map<Integer, NpcEntity> standing = new HashMap<>(); // node -> first person there, for chats
      for (Npc n : sim.npcs) {
         boolean arrived = n.node == n.destination;
         boolean staff = sim.shop.staffFor(n.id) != null;
         boolean atShop = arrived && n.node == sim.door(sim.city.first(CityPlan.Kind.PIZZA).id());
         CityPlan.Node a = sim.city.nodes.get(n.node);
         double x = a.x() + 0.5, y = a.y(), z = a.z() + 0.5;
         if (!n.path.isEmpty()) {
            CityPlan.Node b = sim.city.nodes.get(n.path.get(0));
            double f = Math.min(1, n.edgeProgress / Math.max(1, sim.city.distance(n.node, b.id())));
            x += (b.x() - a.x()) * f;
            z += (b.z() - a.z()) * f;
            if (f > 0.5) y = b.y();
         }
         boolean sit = false;
         int place = workers.contains(n.id) ? spots.claim(n.id) : diners.contains(n.id) ? seats.claim(n.id) : -1;
         if (workers.contains(n.id) && place >= 0) {
            int[] s = MapData.WORK_SPOTS[place];
            x = s[0] + 0.5; y = s[1]; z = s[2] + 0.5;
         } else if (diners.contains(n.id) && place >= 0) {
            int[] s = MapData.SEATS[place];
            x = s[0] + 0.5; y = s[1] + 0.5; z = s[2] + 0.5;
            sit = true;
         } else if (arrived && !atShop) {
            x += (n.id % 3 - 1) * 0.8;
            z += (n.id / 3 % 3 - 1) * 0.8;
         }
         // asleep, at home or working indoors: no body outside (police patrol, the contact waits at night)
         boolean indoors = arrived && !atShop && (n.activity == Types.Activity.SLEEP || n.activity == Types.Activity.HOME
            || n.activity == Types.Activity.WORK && n.job != Types.Job.POLICE);
         if (n.id == sim.underground.contact && sim.underground.contactAvailable(sim)) {
            CityPlan.Node h = sim.city.nodes.get(sim.door(sim.city.first(CityPlan.Kind.HIDEOUT).id()));
            x = h.x() + 0.5; y = h.y(); z = h.z() + 0.5; indoors = false; sit = false;
         } else if (arrived && n.job == Types.Job.POLICE && n.activity == Types.Activity.WORK) {
            long leg = world.getTime() / 300 + n.id;
            CityPlan.Node p = sim.city.nodes.get((int) Math.floorMod(leg * 31, (long) sim.city.nodes.size()));
            x = p.x() + 0.5; y = p.y(); z = p.z() + 0.5;
         }
         NpcEntity body = bodies.get(n.id);
         if (body != null && body.isRemoved()) {
            bodies.remove(n.id);
            body = null;
         }
         boolean visible = body != null && body.talker != null || !indoors && player.squaredDistanceTo(x, y, z) < 64 * 64
            && world.isChunkLoaded((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
         if (!visible) {
            if (body != null) {
               body.discard();
               bodies.remove(n.id);
            }
            continue;
         }
         if (body == null) {
            if (bodies.size() >= MAX_BODIES) continue;
            body = new NpcEntity(UnderworldMod.NPC, world);
            body.npcId = n.id;
            body.setCustomName(Text.literal(n.name));
            body.refreshPositionAndAngles(x, y, z, 0, 0);
            if (!world.spawnEntity(body)) continue;
            bodies.put(n.id, body);
         }
         body.skin(Appearance.skin(sim, n.id));
         Shop.Order order = atShop ? sim.order(n.id) : null;
         String tag = order == null ? "" : switch (order.state) {
            case ARRIVED -> " - wants to order";
            case WAITING -> " - waiting for " + order.pizza.name().toLowerCase();
            case READY -> " - food ready, serve me";
            case EATING -> " - eating";
         };
         body.setCustomName(Text.literal(n.name + tag));
         body.setCustomNameVisible(order != null);
         if (body.talker != null) continue;
         body.sit(sit);
         if (sit) {
            body.getNavigation().stop();
            body.refreshPositionAndAngles(x, y, z, body.getYaw(), 0);
            Shop.Order o = sim.order(n.id);
            if (o != null && o.state == Shop.State.EATING && world.random.nextInt(5) == 0) body.play(Gesture.EAT);
         } else if (body.squaredDistanceTo(x, y, z) > 24 * 24) {
            body.refreshPositionAndAngles(x, y, z, body.getYaw(), 0);
         } else if (body.squaredDistanceTo(x, y, z) > 1) {
            if (body.stuckGoing(Math.sqrt(body.squaredDistanceTo(x, y, z)))) body.refreshPositionAndAngles(x, y, z, body.getYaw(), 0);
            else body.getNavigation().startMovingTo(x, y, z, 0.8);
         } else if (arrived) {
            NpcEntity friend = standing.putIfAbsent(n.node, body);
            if (friend != null && world.random.nextInt(8) == 0) {
               body.getLookControl().lookAt(friend, 30f, 30f);
               friend.getLookControl().lookAt(body, 30f, 30f);
               body.play(world.random.nextBoolean() ? Gesture.TALK : Gesture.NOD);
            }
         }
         // reactions to the player walking past
         if (body.greetCooldown == 0 && body.squaredDistanceTo(player) < 16) {
            Relationship.Level lv = sim.relation(0, n.id).level();
            if (lv != Relationship.Level.STRANGER) {
               body.getLookControl().lookAt(player, 30f, 30f);
               body.play(lv == Relationship.Level.RIVAL ? Gesture.SHAKE : Gesture.GREET);
               body.greetCooldown = 600;
            }
         }
      }
   }

   /** Right-click: take or serve a waiting customer, otherwise talk. Sneak to talk anyway. */
   static void interact(ServerPlayerEntity player, NpcEntity npc) {
      if (!active) return;
      SimState state = SimState.get(player.getServer());
      Shop.Order o = state.sim.order(npc.npcId);
      if (!player.isSneaking() && o != null && (o.state == Shop.State.ARRIVED || o.state == Shop.State.READY)) {
         boolean taking = o.state == Shop.State.ARRIVED;
         if (taking) state.sim.takeOrder(npc.npcId); else state.sim.serveOrder(npc.npcId);
         npc.play(taking ? Gesture.NOD : Gesture.HAPPY);
         player.sendMessage(Text.literal(taking ? "Order taken: " + o.pizza.name().toLowerCase() + ". Cook it at the smoker." : "Served."), true);
         state.markDirty();
         return;
      }
      openDialogue(player, npc);
   }

   static void openDialogue(ServerPlayerEntity player, NpcEntity npc) {
      if (!active) return;
      SimState state = SimState.get(player.getServer());
      npc.talker = player;
      talkingTo.put(npc.getId(), npc.npcId);
      sendTurn(player, npc, state.sim, Conversation.open(state.sim, npc.npcId));
      state.markDirty();
   }

   private static void sendTurn(ServerPlayerEntity player, NpcEntity npc, Simulation sim, Conversation.Turn t) {
      npc.play(t.gesture());
      PacketByteBuf b = PacketByteBufs.create();
      b.writeVarInt(npc.getId());
      b.writeString(sim.npc(npc.npcId).name);
      b.writeString(t.line());
      b.writeString(t.emotion().name());
      b.writeString(t.about());
      b.writeBoolean(t.end());
      b.writeVarInt(t.choices().size());
      for (Conversation.Choice c : t.choices()) {
         b.writeString(c.id());
         b.writeString(c.label());
      }
      ServerPlayNetworking.send(player, DIALOGUE, b);
   }

   static void registerNetworking() {
      ServerPlayNetworking.registerGlobalReceiver(CHOOSE, (server, player, handler, buf, sender) -> {
         int entity = buf.readVarInt();
         String choice = buf.readString(32);
         server.execute(() -> {
            if (!active || !(player.getServerWorld().getEntityById(entity) instanceof NpcEntity npc)
                  || !talkingTo.containsKey(entity)) return;
            if (choice.equals("close")) {
               npc.talker = null;
               talkingTo.remove(entity);
               return;
            }
            SimState state = SimState.get(server);
            sendTurn(player, npc, state.sim, Conversation.choose(state.sim, npc.npcId, choice));
            state.markDirty();
         });
      });
      ServerPlayNetworking.registerGlobalReceiver(PREPARE, (server, player, handler, buf, sender) ->
         server.execute(() -> prepare(server, player)));
      ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, sender) -> {
         String action = buf.readString(64);
         server.execute(() -> {
            if (!active) {
               if (action.equals("open")) startUp(server, player);
               return;
            }
            SimState state = SimState.get(server);
            String message = act(player, state.sim, action);
            state.markDirty();
            sendBusiness(player, state.sim, message, !action.equals("refresh"));
            sendHud(player, state.sim);
         });
      });
   }

   /** Which city lot the player is standing at, or -1. */
   private static int lotAt(PlayerEntity p, Simulation sim) {
      for (CityPlan.Lot l : sim.city.lots) {
         CityPlan.Node d = sim.city.nodes.get(l.door());
         if (p.squaredDistanceTo(d.x() + 0.5, d.y(), d.z() + 0.5) < 64) return l.id();
      }
      return -1;
   }

   private static String act(ServerPlayerEntity player, Simulation sim, String action) {
      String[] a = action.split(":");
      if (a[0].equals("open") || a[0].equals("refresh")) return "";
      int lot = lotAt(player, sim);
      boolean inShop = lot == sim.city.first(CityPlan.Kind.PIZZA).id();
      switch (a[0]) {
         case "restock", "up", "down", "toggle" -> {
            Types.Pizza p;
            try {
               p = Types.Pizza.valueOf(a[1]);
            } catch (RuntimeException e) {
               return "Unknown pizza.";
            }
            if (a[0].equals("restock")) return sim.shop.restock(p, 5) ? "Bought 5 sets of ingredients." : "Not enough cash.";
            if (a[0].equals("toggle")) {
               if (!sim.shop.enabled.remove(p)) sim.shop.enabled.add(p);
               return "Menu updated.";
            }
            sim.shop.price.put(p, Math.max(1, Math.min(100, sim.shop.price.get(p) + (a[0].equals("up") ? 1 : -1))));
            return "Price updated.";
         }
         case "cook" -> {
            if (!inShop) return "You need to be at the pizza shop.";
            if (sim.shop.orders.stream().noneMatch(o -> o.state == Shop.State.WAITING)) return "No orders waiting.";
            sim.cook(2.0, 50);
            return "You worked on the oldest order.";
         }
         case "take", "serve" -> {
            if (!inShop) return "You need to be at the pizza shop.";
            int id = number(a);
            boolean done = a[0].equals("take") ? sim.takeOrder(id) : sim.serveOrder(id);
            return done ? (a[0].equals("take") ? "Order taken." : "Served.") : "That order has moved on.";
         }
         case "role" -> { return sim.nextRole(number(a)) ? "Role changed." : "Not on your staff."; }
         case "fire" -> { return sim.fire(number(a)) ? "Let go." : "Not on your staff."; }
         case "raise" -> { return sim.giveRaise(number(a)) ? "Raise given." : "Not on your staff."; }
         case "clean" -> {
            if (!inShop) return "You need to be at the pizza shop.";
            if (cleanCooldown > 0) return "You just cleaned.";
            sim.clean(10);
            cleanCooldown = 200;
            return "You tidied up.";
         }
         case "upgrade" -> { return sim.shop.upgradeDecoration() ? "Redecorated." : "Not enough cash, or fully upgraded."; }
         case "job" -> { return sim.underground.accept(sim, lot); }
         case "deliver" -> { return sim.underground.deliver(sim, lot); }
         default -> { return ""; }
      }
   }

   private static int number(String[] action) {
      try {
         return Integer.parseInt(action[1]);
      } catch (RuntimeException e) {
         return -1;
      }
   }

   private static void sendHud(ServerPlayerEntity player, Simulation sim) {
      PacketByteBuf b = PacketByteBufs.create();
      b.writeLong(sim.minute);
      b.writeInt(sim.shop.cash);
      b.writeInt((int) sim.shop.reputation);
      b.writeInt((int) sim.shop.orders.stream().filter(o -> o.state != Shop.State.EATING).count());
      b.writeInt(sim.shop.cleanliness);
      b.writeInt((int) sim.underground.suspicion);
      String mission = "";
      if (sim.underground.active) {
         Underground.Mission m = Underground.STORY.get(sim.underground.stage);
         mission = m.title() + ": deliver to " + sim.city.first(m.destination()).name();
      }
      b.writeString(mission);
      ServerPlayNetworking.send(player, HUD, b);
   }

   private static void sendBusiness(ServerPlayerEntity player, Simulation sim, String message, boolean open) {
      PacketByteBuf b = PacketByteBufs.create();
      b.writeBoolean(open); // a background refresh must not reopen a closed screen
      b.writeString(message);
      b.writeInt(sim.shop.cash);
      b.writeInt(sim.shop.cleanliness);
      b.writeInt(sim.shop.decoration);
      for (Types.Pizza p : Types.Pizza.values()) {
         b.writeInt(sim.shop.stock.get(p));
         b.writeInt(sim.shop.price.get(p));
         b.writeBoolean(sim.shop.enabled.contains(p));
      }
      String report = "No business day has closed yet.";
      if (!sim.shop.reports.isEmpty()) {
         Shop.Report r = sim.shop.reports.get(sim.shop.reports.size() - 1);
         report = "Last day: " + r.served() + " served, sales $" + r.sales() + ", wages $" + r.wages() + ", profit $" + r.profit();
      }
      b.writeString(report);
      b.writeVarInt(sim.shop.orders.size());
      for (Shop.Order o : sim.shop.orders) {
         b.writeVarInt(o.customer);
         b.writeString(sim.npc(o.customer).name + ": " + o.pizza.name().toLowerCase());
         b.writeString(o.state.name());
         b.writeVarInt(o.cookProgress);
      }
      b.writeVarInt(sim.shop.staff.size());
      for (Shop.Staff s : sim.shop.staff) {
         b.writeVarInt(s.npc);
         b.writeString(sim.npc(s.npc).name + " $" + s.wage + (s.raiseRequested ? " (wants raise)" : ""));
         b.writeString(s.role.name().toLowerCase());
      }
      List<String> reviews = sim.shop.reviews.subList(Math.max(0, sim.shop.reviews.size() - 3), sim.shop.reviews.size());
      b.writeVarInt(reviews.size());
      for (String review : reviews) b.writeString(review);
      ServerPlayNetworking.send(player, BUSINESS, b);
   }

   static ActionResult useBlock(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
      if (!active || hand != Hand.MAIN_HAND || player.isSneaking()) return ActionResult.PASS;
      BlockPos p = hit.getBlockPos();
      boolean oven = p.equals(pos(MapData.OVEN));
      if (!oven && !p.equals(pos(MapData.CASHIER)) && !p.equals(pos(MapData.STORAGE))) return ActionResult.PASS;
      if (player instanceof ServerPlayerEntity sp) {
         SimState state = SimState.get(sp.getServer());
         String message = oven ? act(sp, state.sim, "cook") : "";
         state.markDirty();
         sendBusiness(sp, state.sim, message, true);
      }
      return ActionResult.success(world.isClient);
   }
}
