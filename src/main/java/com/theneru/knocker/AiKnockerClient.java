package com.theneru.knocker;

import com.theneru.knocker.client.KnockerActionScreen;
import com.theneru.knocker.client.KnockerAtmosphere;
import com.theneru.knocker.client.KnockerRenderer;
import com.theneru.knocker.client.ObsessionScreen;
import com.theneru.knocker.entity.KnockerEntity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil.Type;

public class AiKnockerClient implements ClientModInitializer {
    private static KeyBinding obsessionKey;
    private static KeyBinding actionsKey;

    public void onInitializeClient() {
        EntityRendererRegistry.register(AiKnocker.KNOCKER, KnockerRenderer::new);
        System.out.println("\ud83c\udfa8 AI Knocker зарегистрирован!");
        HudRenderCallback.EVENT.register(KnockerAtmosphere::render);
        obsessionKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aiknocker.obsession", Type.KEYSYM, 79, "category.aiknocker"));
        actionsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aiknocker.actions", Type.KEYSYM, 82, "category.aiknocker"));
        ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
            if (obsessionKey.wasPressed()) {
                this.openObsessionScreen(client);
            }

            if (actionsKey.wasPressed() && client.player != null && client.currentScreen == null) {
                client.setScreen(new KnockerActionScreen());
            }
        });
    }

    private void openObsessionScreen(MinecraftClient client) {
        if (client.player != null) {
            if (client.world != null) {
                KnockerEntity knocker = null;
                double best = Double.MAX_VALUE;

                for (Entity e : client.world.getEntities()) {
                    if (e instanceof KnockerEntity) {
                        KnockerEntity k = (KnockerEntity)e;
                        if (k.isAlive()) {
                            double d = k.squaredDistanceTo(client.player);
                            if (d < best) {
                                best = d;
                                knocker = k;
                            }
                        }
                    }
                }

                if (knocker != null) {
                    client.setScreen(new ObsessionScreen(knocker));
                } else {
                    client.player.sendMessage(Text.literal("§8...его здесь нет. Но он тебя видит."), true);
                }
            }
        }
    }
}
