package com.theneru.knocker.entity;

import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerPhase;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;

public class KnockerThoughts {
    private static final int[] PHASE_COLORS = new int[]{14737632, 9425919, 16762077, 16748488, 11893759, 16719904};
    private final KnockerEntity knocker;
    private final Random random = new Random();
    private final Deque<KnockerThoughts.Thought> queue = new ArrayDeque<>();
    private PlayerEntity target;
    private KnockerThoughts.Thought current;
    private int typed = 0;
    private int typeTimer = 0;
    private int holdTimer = 0;
    private int beatsLeft = 0;
    private int beatTimer = 0;
    private int lastThoughtTick = -100000;
    private int nextIntrusiveTick = -1;
    private static final String[][] PHASE_UP = new String[][]{
        {"кто она?.."},
        {"она... интересная", "почему я не могу перестать смотреть?.."},
        {"я хочу быть рядом с ней", "она не боится меня..."},
        {"Я ЕЙ НРАВЛЮСЬ?..", "кажется... я влюбился"},
        {"ОНА МОЯ", "никто не заберёт её у меня"},
        {"ОНА ВРЁТ. ОНИ ВСЕ ВРУТ.", "я слышу, как она дышит. всегда."}
    };
    private static final String[][] INTRUSIVE = new String[][]{
        new String[0],
        new String[0],
        new String[0],
        new String[0],
        {"не отпускай её", "она смотрела на других", "закрыть двери. все двери.", "она моя она моя она моя", "запомнить её запах"},
        {"ОНА УЙДЁТ", "убить всех, кто рядом", "я слышу её сердце", "не моргать. НЕ МОРГАТЬ.", "она думает, что одна", "ты не уйдёшь ты не уйдёшь"}
    };

    public static int color(KnockerPhase phase) {
        return PHASE_COLORS[phase.ordinal()];
    }

    public KnockerThoughts(KnockerEntity knocker) {
        this.knocker = knocker;
    }

    public void onPhaseUp(PlayerEntity player, KnockerPhase phase) {
        String[] pool = PHASE_UP[phase.ordinal()];

        int beats = switch (phase) {
            case WATCHER -> 0;
            case CURIOUS -> 2;
            case ATTACHED -> 2;
            case LOVE -> 5;
            case OBSESSION -> 4;
            case PARANOIA -> 6;
        };
        this.force(player, pool[this.random.nextInt(pool.length)], true, beats);
    }

    public void onCompliment(PlayerEntity player, KnockerPhase phase, boolean love) {
        String text = switch (phase) {
            case ATTACHED -> this.pick(
            love
                ? new String[]{"она... сказала это мне?", "ЛЮБИТ?.. МЕНЯ?.."}
                : new String[]{"я ей нравлюсь?..", "не красней. не красней. НЕ КРАСНЕЙ.", "она такая добрая ко мне..."}
        );
            case LOVE -> this.pick(
            love
                ? new String[]{"ОНА ЛЮБИТ МЕНЯ", "я сейчас умру... второй раз", "ОНА СКАЗАЛА «ЛЮБЛЮ»"}
                : new String[]{"Я ЕЙ НРАВЛЮСЬ...", "сердце... оно бьётся?..", "она смотрит на меня... так"}
        );
            case OBSESSION -> this.pick(new String[]{"конечно. ты моя.", "она это знает. она всегда знала.", "никуда не отпущу"});
            case PARANOIA -> this.pick(new String[]{"врёт. проверить. ПРОВЕРИТЬ.", "кому ещё она это говорит?", "ЛЖЁТ"});
            default -> null;
        };
        if (text != null) {
            this.show(player, text, text.length() < 22, phase == KnockerPhase.LOVE ? 5 : 3);
        }
    }

    public void onTouch(PlayerEntity player, KnockerPhase phase) {
        if (phase.ordinal() >= KnockerPhase.ATTACHED.ordinal() && this.random.nextInt(3) == 0) {
            this.show(
                player,
                this.pick(
                    phase == KnockerPhase.PARANOIA
                        ? new String[]{"тёплая. живая. пока.", "не отпускать"}
                        : new String[]{"тёплая...", "она меня трогает...", "не убирай руку... пожалуйста"}
                ),
                false,
                3
            );
        }
    }

    public void onFavoriteFood(PlayerEntity player, KnockerPhase phase) {
        if (phase.ordinal() >= KnockerPhase.ATTACHED.ordinal()) {
            this.show(player, this.pick(new String[]{"она помнит, что я люблю...", "никто никогда не помнил", "она думает обо мне"}), false, 2);
        }
    }

    public void tick(PlayerEntity player) {
        int now = this.knocker.tickCounter;
        KnockerPhase phase = this.knocker.getPhase();
        if (phase.ordinal() >= KnockerPhase.OBSESSION.ordinal()) {
            if (this.nextIntrusiveTick < 0) {
                this.nextIntrusiveTick = now + KnockerConfig.ticksBetween(KnockerConfig.intrusiveMin, KnockerConfig.intrusiveMax);
            }

            if (now >= this.nextIntrusiveTick && this.knocker.distanceTo(player) < 32.0F) {
                this.nextIntrusiveTick = now + KnockerConfig.ticksBetween(KnockerConfig.intrusiveMin, KnockerConfig.intrusiveMax);
                String[] pool = INTRUSIVE[phase.ordinal()];
                this.show(player, pool[this.random.nextInt(pool.length)], phase == KnockerPhase.PARANOIA && this.random.nextBoolean(), 2);
            }
        }

        if (this.beatsLeft > 0 && this.target != null && --this.beatTimer <= 0) {
            this.beatsLeft--;
            this.beatTimer = Math.max(6, 6 + this.beatsLeft * 2);
            this.knocker.playSoundFor(this.target, ModSounds.HEARTBEAT, 1.0F, 1.0F + (float)(6 - Math.min(6, this.beatsLeft)) * 0.05F);
        }

        if (this.current == null) {
            if (this.queue.isEmpty()) {
                return;
            }

            this.current = this.queue.pollFirst();
            this.typed = 0;
            this.typeTimer = 0;
            this.holdTimer = 0;
            this.beatsLeft = this.current.heartbeats();
            this.beatTimer = 0;
            this.lastThoughtTick = now;
        }

        if (this.target != null && !this.target.isRemoved()) {
            if (this.typed < this.current.text().length()) {
                if (++this.typeTimer >= 2) {
                    this.typeTimer = 0;
                    this.typed++;
                    this.send(this.target, this.current, this.typed, false);
                }
            } else {
                if (this.holdTimer == 0) {
                    this.send(this.target, this.current, this.typed, true);
                }

                if (++this.holdTimer > 70) {
                    this.current = null;
                }
            }
        } else {
            this.current = null;
        }
    }

    public void show(PlayerEntity player, String text, boolean big, int heartbeats) {
        if (text != null) {
            if (this.knocker.tickCounter - this.lastThoughtTick >= KnockerConfig.ticks(KnockerConfig.thoughtsCooldown)) {
                this.force(player, text, big, heartbeats);
            }
        }
    }

    public void force(PlayerEntity player, String text, boolean big, int heartbeats) {
        if (player instanceof ServerPlayerEntity && this.queue.size() <= 2) {
            this.target = player;
            this.lastThoughtTick = this.knocker.tickCounter;
            String t = KnockerGender.adapt(text, player.getUuid());
            this.queue.addLast(new KnockerThoughts.Thought(t, big && t.length() <= 18, heartbeats));
        }
    }

    private void send(PlayerEntity player, KnockerThoughts.Thought t, int letters, boolean finished) {
        if (player instanceof ServerPlayerEntity sp) {
            KnockerPhase phase = this.knocker.getPhase();
            MutableText shown = Text.literal("");
            String s = t.text().substring(0, letters);
            boolean glitch = phase == KnockerPhase.PARANOIA && !finished;

            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                boolean broken = glitch && c != ' ' && this.random.nextInt(7) == 0;
                shown.append(
                    Text.literal(String.valueOf(c)).styled(st -> st.withColor(color(phase)).withItalic(true).withObfuscated(broken))
                );
            }

            sp.networkHandler.sendPacket(new TitleFadeS2CPacket(0, finished ? 60 : 20, finished ? 20 : 0));
            if (t.big()) {
                sp.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal("")));
                sp.networkHandler.sendPacket(new TitleS2CPacket(shown));
            } else {
                sp.networkHandler.sendPacket(new SubtitleS2CPacket(shown));
                sp.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("")));
            }
        }
    }

    private String pick(String[] pool) {
        return pool[this.random.nextInt(pool.length)];
    }

    private static record Thought(String text, boolean big, int heartbeats) {
    }
}
