package com.theneru.knocker;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.server.MinecraftServer;

public final class KnockerAdvancements {
    private KnockerAdvancements() {
    }

    public static void grant(PlayerEntity player, String id) {
        if (player instanceof ServerPlayerEntity sp) {
            MinecraftServer server = sp.getServer();
            if (server != null) {
                for (String parent : new String[]{"root", "first_contact"}) {
                    AdvancementEntry e = server.getAdvancementLoader().get(Identifier.of("aiknocker", parent));
                    if (e != null) {
                        sp.getAdvancementTracker().grantCriterion(e, "trigger");
                    }
                }

                AdvancementEntry adv = server.getAdvancementLoader().get(Identifier.of("aiknocker", id));
                if (adv != null) {
                    sp.getAdvancementTracker().grantCriterion(adv, "trigger");
                }
            }
        }
    }

    public static void phase(PlayerEntity player, int phaseOrdinal) {
        String[] ids = new String[]{null, "chosen", "attached", "love", "obsession", "paranoia"};

        for (int i = 1; i <= phaseOrdinal && i < ids.length; i++) {
            grant(player, ids[i]);
        }
    }
}
