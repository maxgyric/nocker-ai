package com.theneru.knocker.client;

import com.theneru.knocker.net.KnockerActionPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.text.Text;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.screen.Screen;

public class KnockerActionScreen extends Screen {
    private static final String[] NAMES = new String[]{"Обнять", "Взять за руку", "Посидеть рядом", "Потанцевать", "Поцеловать в щёку"};

    public KnockerActionScreen() {
        super(Text.literal("Действия с Кнокером"));
    }

    protected void init() {
        int cx = this.width / 2;
        int cy = this.height / 2;
        int bh = 20;
        int bw = 0;

        for (String n : NAMES) {
            bw = Math.max(bw, this.textRenderer.getWidth(n) + 14);
        }

        int radius = (int)Math.ceil((double)(bw + 10) / (2.0 * Math.sin(Math.PI / (double)NAMES.length)));
        radius = Math.min(radius, Math.max(40, this.height / 2 - bh - 6));
        radius = Math.max(radius, 60);

        for (int i = 0; i < NAMES.length; i++) {
            double a = Math.toRadians(-90.0 + (double)i * 360.0 / (double)NAMES.length);
            int x = cx + (int)(Math.cos(a) * (double)radius) - bw / 2;
            int y = cy + (int)(Math.sin(a) * (double)radius) - bh / 2;
            int action = i;
            this.addDrawableChild(ButtonWidget.builder(Text.literal(NAMES[i]), b -> {
                ClientPlayNetworking.send(new KnockerActionPayload(action));
                this.close();
            }).dimensions(x, y, bw, bh).build());
        }
    }

    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        String t = "§c♥";
        context.drawText(this.textRenderer, t, (this.width - this.textRenderer.getWidth(t)) / 2, this.height / 2 - 4, 16777215, true);
    }

    public boolean shouldPause() {
        return false;
    }
}
