package com.theneru.knocker.client;

import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.entity.KnockerMood;
import com.theneru.knocker.util.KnockerPhase;
import net.minecraft.entity.Entity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.render.RenderTickCounter;

public final class KnockerAtmosphere {
    private static float gray = 0.0F;
    private static float red = 0.0F;
    private static float sky = 0.0F;

    private KnockerAtmosphere() {
    }

    public static void render(DrawContext ctx, RenderTickCounter counter) {
        if (KnockerConfig.atmosphere) {
            MinecraftClient mc = MinecraftClient.getInstance();
            ClientWorld world = mc.world;
            if (world != null && mc.player != null) {
                float delta = counter.getTickDelta(false);
                boolean open = world.isSkyVisible(mc.player.getBlockPos().up());
                sky = approach(sky, open ? 1.0F : 0.0F, 0.02F);
                float rain = world.getRainGradient(delta);
                float thunder = world.getThunderGradient(delta);
                float grayTarget = (rain * 0.7F + thunder * 0.3F) * sky;
                gray = approach(gray, grayTarget, 0.01F);
                float redTarget = 0.0F;
                KnockerEntity k = nearest(mc, 64.0);
                if (k != null) {
                    KnockerPhase ph = k.getPhase();
                    KnockerMood.Mood mood = k.getMoodClient();
                    if (ph == KnockerPhase.PARANOIA) {
                        redTarget = KnockerEntity.isNightTime(world) ? 0.55F : 0.35F;
                    } else if (ph == KnockerPhase.OBSESSION && KnockerEntity.isNightTime(world)) {
                        redTarget = 0.25F;
                    }

                    if (mood == KnockerMood.Mood.ANGRY) {
                        redTarget = Math.max(redTarget, 0.7F);
                    } else if (mood == KnockerMood.Mood.SULK || mood == KnockerMood.Mood.JEALOUS) {
                        redTarget = Math.max(redTarget, 0.45F);
                    }
                }

                red = approach(red, redTarget, 0.008F);
                int w = ctx.getScaledWindowWidth();
                int h = ctx.getScaledWindowHeight();
                if (gray > 0.01F) {
                    int a = (int)(gray * 60.0F);
                    ctx.fill(0, 0, w, h, argb(a, 96, 102, 114));
                    if (thunder > 0.01F) {
                        ctx.fill(0, 0, w, h, argb((int)(thunder * sky * 35.0F), 10, 14, 26));
                    }
                }

                if (red > 0.01F) {
                    int rings = 22;
                    int step = Math.max(1, Math.min(w, h) / 70);

                    for (int i = 0; i < rings; i++) {
                        float f = 1.0F - (float)i / (float)rings;
                        int a = (int)(red * 70.0F * f * f);
                        if (a > 0) {
                            int c = argb(a, 120, 0, 8);
                            int o = i * step;
                            ctx.fill(o, o, w - o, o + step, c);
                            ctx.fill(o, h - o - step, w - o, h - o, c);
                            ctx.fill(o, o + step, o + step, h - o - step, c);
                            ctx.fill(w - o - step, o + step, w - o, h - o - step, c);
                        }
                    }
                }
            }
        }
    }

    private static KnockerEntity nearest(MinecraftClient mc, double radius) {
        KnockerEntity best = null;
        double bd = radius * radius;

        for (Entity e : mc.world.getEntities()) {
            if (e instanceof KnockerEntity) {
                KnockerEntity k = (KnockerEntity)e;
                if (k.isAlive()) {
                    double d = k.squaredDistanceTo(mc.player);
                    if (d < bd) {
                        bd = d;
                        best = k;
                    }
                }
            }
        }

        return best;
    }

    private static float approach(float cur, float target, float speed) {
        return cur < target ? Math.min(target, cur + speed) : Math.max(target, cur - speed);
    }

    private static int argb(int a, int r, int g, int b) {
        a = Math.max(0, Math.min(255, a));
        return a << 24 | r << 16 | g << 8 | b;
    }
}
