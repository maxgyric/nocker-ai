package com.theneru.knocker.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.util.KnockerPhase;
import java.util.Random;
import net.minecraft.text.Text;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.screen.Screen;

public class ObsessionScreen extends Screen {
    private final KnockerEntity knocker;
    private final Random random = new Random(1337L);

    public ObsessionScreen(KnockerEntity knocker) {
        super(Text.literal("Одержимость Кнокера"));
        this.knocker = knocker;
    }

    protected void init() {
        int windowWidth = 320;
        int windowHeight = 180;
        int x = (this.width - windowWidth) / 2;
        int y = (this.height - windowHeight) / 2;
        this.addDrawableChild(
            ButtonWidget.builder(Text.literal("✕"), button -> this.close())
                .dimensions(x + windowWidth - 22, y + 2, 18, 18)
                .build()
        );
    }

    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int windowWidth = 320;
        int windowHeight = 180;
        int x = (this.width - windowWidth) / 2;
        int y = (this.height - windowHeight) / 2;
        context.fill(0, 0, this.width, this.height, -2013265920);
        context.fill(x, y, x + windowWidth, y + windowHeight, -15466496);
        context.fill(x + 2, y + 2, x + windowWidth - 2, y + windowHeight - 2, -16121856);
        context.drawBorder(x, y, windowWidth, windowHeight, -65536);
        context.fill(x - 1, y - 1, x + windowWidth + 1, y + 1, 872349696);
        context.fill(x - 1, y + windowHeight - 1, x + windowWidth + 1, y + windowHeight + 1, 872349696);
        context.fill(x - 1, y, x + 1, y + windowHeight, 872349696);
        context.fill(x + windowWidth - 1, y, x + windowWidth + 1, y + windowHeight, 872349696);

        for (int i = 0; i < 50; i++) {
            int px = x + 5 + this.random.nextInt(windowWidth - 10);
            int py = y + 5 + this.random.nextInt(windowHeight - 10);
            int size = 1 + i % 3;
            int alpha = 120 + i % 80;
            int color = alpha << 24 | 0xFF0000;
            context.fill(px, py, px + size, py + size, color);
        }

        RenderSystem.disableBlend();
        if (this.knocker == null) {
            context.drawText(this.textRenderer, "§cКнокер не найден!", x + 20, y + 40, 16777215, false);
            RenderSystem.enableBlend();
            super.render(context, mouseX, mouseY, delta);
        } else {
            int points = this.knocker.getObsessionPoints();
            KnockerPhase phase = this.knocker.getPhase();
            String phaseName = this.getPhaseName(phase);
            context.drawText(this.textRenderer, "§c☠ ОДЕРЖИМОСТЬ КНОКЕРА ☠", x + 20, y + 16, 16729156, false);
            context.drawText(this.textRenderer, "§eОчки: §f" + points + " / 1000", x + 20, y + 40, 16777215, false);
            context.drawText(this.textRenderer, "§eФаза: §c" + (phase.ordinal() + 1) + "/6 - " + phaseName, x + 20, y + 56, 16777215, false);
            context.drawText(this.textRenderer, "§eНастроение: §f" + this.knocker.getMoodClient().title, x + 180, y + 40, 16777215, false);
            int barX = x + 20;
            int barY = y + 75;
            int barWidth = 280;
            int barHeight = 14;
            int fill = (int)((double)points / 1000.0 * (double)barWidth);
            context.fill(barX, barY, barX + barWidth, barY + barHeight, -14548992);
            context.fill(barX, barY, barX + fill, barY + barHeight, -3407872);
            context.drawBorder(barX, barY, barWidth, barHeight, -52429);
            context.drawText(this.textRenderer, "§7Прогресс одержимости", x + 20, barY + 18, 8947848, false);
            String big = "☠ " + phaseName + " ☠";
            int tx = x + (windowWidth - this.textRenderer.getWidth(big)) / 2;
            context.drawText(this.textRenderer, "§c" + big, tx, y + 145, 16777215, false);
            RenderSystem.enableBlend();
            super.render(context, mouseX, mouseY, delta);
        }
    }

    private String getPhaseName(KnockerPhase phase) {
        return switch (phase) {
            case WATCHER -> "Наблюдатель";
            case CURIOUS -> "Любопытный";
            case ATTACHED -> "Привязанный";
            case LOVE -> "Симпатия";
            case OBSESSION -> "Одержимость";
            case PARANOIA -> "Паранойя";
        };
    }

    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    public boolean shouldPause() {
        return false;
    }
}
