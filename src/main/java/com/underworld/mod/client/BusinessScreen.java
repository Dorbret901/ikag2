package com.underworld.mod.client;

import com.underworld.mod.Game;
import com.underworld.mod.core.Types;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

public class BusinessScreen extends Screen {
   private String message = "", report = "";
   private record Order(int id, String label, String state, int progress) {}
   private record Worker(int id, String label, String role) {}
   private final List<Order> orders = new ArrayList<>();
   private final List<Worker> staff = new ArrayList<>();
   private final List<String> reviews = new ArrayList<>();
   private boolean peopleTab;
   private int age;
   private int cash, clean, decoration;
   private final int[] stock = new int[4], price = new int[4];
   private final boolean[] on = new boolean[4];

   public BusinessScreen() { super(Text.literal("Uncle Paul's Pizza")); }

   public void update(PacketByteBuf b) {
      String news = b.readString();
      if (!news.isEmpty()) message = news;
      cash = b.readInt();
      clean = b.readInt();
      decoration = b.readInt();
      for (int i = 0; i < 4; i++) {
         stock[i] = b.readInt();
         price[i] = b.readInt();
         on[i] = b.readBoolean();
      }
      report = b.readString();
      orders.clear();
      for (int i = b.readVarInt(); i > 0; i--) orders.add(new Order(b.readVarInt(), b.readString(), b.readString(), b.readVarInt()));
      staff.clear();
      for (int i = b.readVarInt(); i > 0; i--) staff.add(new Worker(b.readVarInt(), b.readString(), b.readString()));
      reviews.clear();
      for (int i = b.readVarInt(); i > 0; i--) reviews.add(b.readString());
      if (client != null) clearAndInit();
   }

   public static void send(String action) {
      PacketByteBuf b = PacketByteBufs.create();
      b.writeString(action);
      ClientPlayNetworking.send(Game.ACTION, b);
   }

   private void button(String label, String action, int x, int y, int w) {
      addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> send(action)).dimensions(x, y, w, 18).build());
   }

   @Override
   protected void init() {
      int x = width / 2 - 150;
      addDrawableChild(ButtonWidget.builder(Text.literal(peopleTab ? "Back to shop" : "Orders and staff"), b -> {
         peopleTab = !peopleTab;
         clearAndInit();
      }).dimensions(x + 190, 26, 110, 18).build());
      if (peopleTab) {
         for (int i = 0; i < Math.min(5, orders.size()); i++) {
            Order o = orders.get(i);
            if (o.state().equals("ARRIVED")) button("Take", "take:" + o.id(), x + 240, 50 + i * 20, 60);
            if (o.state().equals("WAITING") && i == firstWaiting()) button("Cook", "cook", x + 240, 50 + i * 20, 60);
            if (o.state().equals("READY")) button("Serve", "serve:" + o.id(), x + 240, 50 + i * 20, 60);
         }
         for (int i = 0; i < staff.size(); i++) {
            Worker w = staff.get(i);
            button(w.role(), "role:" + w.id(), x + 140, 154 + i * 20, 80);
            button("Raise", "raise:" + w.id(), x + 222, 154 + i * 20, 40);
            button("Fire", "fire:" + w.id(), x + 264, 154 + i * 20, 36);
         }
         return;
      }
      for (Types.Pizza p : Types.Pizza.values()) {
         int y = 52 + p.ordinal() * 22;
         button("Buy 5 ($" + p.cost * 5 + ")", "restock:" + p, x + 110, y, 80);
         button("-", "down:" + p, x + 194, y, 20);
         button("+", "up:" + p, x + 216, y, 20);
         button(on[p.ordinal()] ? "On menu" : "Off", "toggle:" + p, x + 240, y, 60);
      }
      String[][] actions = {{"Cook", "cook"}, {"Clean", "clean"}, {"Upgrade", "upgrade"}, {"Take job", "job"}, {"Deliver", "deliver"}};
      for (int i = 0; i < actions.length; i++) button(actions[i][0], actions[i][1], x + i * 61, 146, 57);
   }

   private int firstWaiting() {
      for (int i = 0; i < orders.size(); i++) if (orders.get(i).state().equals("WAITING")) return i;
      return -1;
   }

   /** Orders change while the screen is open. */
   @Override
   public void tick() {
      if (++age % 40 == 0) send("refresh");
   }

   @Override
   public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
      renderBackground(ctx);
      int x = width / 2 - 150;
      ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xFFFFFF);
      ctx.drawTextWithShadow(textRenderer, "Cash $" + cash + "  Clean " + clean + "%  Decor " + decoration + "/3", x, 31, 0xFFE070);
      if (peopleTab) {
         if (orders.isEmpty()) ctx.drawTextWithShadow(textRenderer, "No customers right now.", x, 55, 0xAAAAAA);
         for (int i = 0; i < Math.min(5, orders.size()); i++) {
            Order o = orders.get(i);
            String state = o.state().equals("WAITING") ? "cooking " + Math.min(100, o.progress()) + "%" : o.state().toLowerCase();
            ctx.drawTextWithShadow(textRenderer, o.label() + " - " + state, x, 55 + i * 20, 0xEEEEEE);
         }
         ctx.drawTextWithShadow(textRenderer, staff.isEmpty() ? "No staff. Ask a resident: Want a job?" : "Staff", x, 143, 0xCCCCCC);
         for (int i = 0; i < staff.size(); i++)
            ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(staff.get(i).label(), 136), x, 159 + i * 20, 0xEEEEEE);
      } else {
         for (Types.Pizza p : Types.Pizza.values()) {
            int i = p.ordinal();
            ctx.drawTextWithShadow(textRenderer, p.name().toLowerCase() + " x" + stock[i] + " $" + price[i], x, 57 + i * 22, 0xEEEEEE);
         }
         ctx.drawTextWithShadow(textRenderer, report, x, 170, 0xAAAAAA);
         for (int i = 0; i < reviews.size(); i++)
            ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(reviews.get(i), 300), x, 186 + i * 11, 0xCCCCCC);
      }
      ctx.drawTextWithShadow(textRenderer, message, x, height - 14, 0x88FF88);
      super.render(ctx, mouseX, mouseY, delta);
   }

   @Override
   public boolean shouldPause() { return false; }
}
