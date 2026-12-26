package com.underworld.mod.client;

import com.underworld.mod.Game;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

/** Asks before anything in the world is changed. */
public class SetupScreen extends Screen {
   private final boolean ready;
   private final List<String> lines;

   public SetupScreen(boolean ready, List<String> lines) {
      super(Text.literal("Persiapan dunia Underworld"));
      this.ready = ready;
      this.lines = lines;
   }

   @Override
   protected void init() {
      if (ready) {
         addDrawableChild(ButtonWidget.builder(Text.literal("Siapkan dunia"), b -> {
            ClientPlayNetworking.send(Game.PREPARE, PacketByteBufs.create());
            close();
         }).dimensions(width / 2 - 154, height - 32, 150, 20).build());
      }
      addDrawableChild(ButtonWidget.builder(Text.literal(ready ? "Nanti saja" : "Tutup"), b -> close())
         .dimensions(ready ? width / 2 + 4 : width / 2 - 75, height - 32, 150, 20).build());
   }

   @Override
   public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
      renderBackground(ctx);
      ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 20, 0xFFFFFF);
      int y = 44;
      for (String line : lines) {
         for (OrderedText part : textRenderer.wrapLines(Text.literal(line), Math.min(320, width - 20))) {
            ctx.drawTextWithShadow(textRenderer, part, width / 2 - Math.min(160, width / 2 - 10), y, 0xDDDDDD);
            y += 12;
         }
      }
      super.render(ctx, mouseX, mouseY, delta);
   }
}
