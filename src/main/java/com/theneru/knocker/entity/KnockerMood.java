package com.theneru.knocker.entity;

import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerMessages;
import com.theneru.knocker.util.KnockerPhase;
import com.theneru.knocker.util.KnockerWords;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

public class KnockerMood {
    private final KnockerEntity knocker;
    private KnockerMood.Mood mood = KnockerMood.Mood.CALM;
    private int until = 0;
    private int sulkTalkTick = -1000;

    public KnockerMood(KnockerEntity knocker) {
        this.knocker = knocker;
    }

    public KnockerMood.Mood get() {
        return this.mood;
    }

    public boolean isSulking() {
        return this.mood == KnockerMood.Mood.SULK;
    }

    public void set(KnockerMood.Mood m, int seconds) {
        if (this.mood != KnockerMood.Mood.SULK || m == KnockerMood.Mood.CALM || m == KnockerMood.Mood.HAPPY) {
            boolean unstable = this.knocker.getPhase().ordinal() >= KnockerPhase.OBSESSION.ordinal();
            this.mood = m;
            this.until = this.knocker.tickCounter + seconds * 20 / (unstable && m != KnockerMood.Mood.SULK ? 2 : 1);
            this.knocker.syncMood(m.ordinal());
        }
    }

    public void onGift(PlayerEntity player) {
        this.knocker.getMind().onGiftReceived();
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.JOY, 0.5, "игрок сделал мне подарок");
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.GRATEFUL, 0.6, "игрок сделал мне подарок");
        this.knocker.getMind().personality().shift(com.theneru.knocker.ai.Personality.Trait.TRUST, 3);
        if (this.mood == KnockerMood.Mood.SULK) {
            this.makeUp(player, "...ладно. подарок принимаю. прощаю.");
        } else {
            this.set(KnockerMood.Mood.HAPPY, 180);
        }
    }

    public void onTouch(PlayerEntity player) {
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.TENDER, 0.3, "игрок был рядом и коснулся меня");
        if (this.mood == KnockerMood.Mood.SULK) {
            this.makeUp(player, "...ладно. иди сюда. прощаю.");
        } else {
            this.set(KnockerMood.Mood.HAPPY, 90);
        }
    }

    public void onCompliment() {
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.SHY, 0.4, "игрок сказал мне комплимент");
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.JOY, 0.3, "игрок сказал мне комплимент");
        this.knocker.getMind().personality().shift(com.theneru.knocker.ai.Personality.Trait.TRUST, 1);
        if (this.mood != KnockerMood.Mood.SULK) {
            this.set(KnockerMood.Mood.HAPPY, 180);
        }
    }

    public void onHurt(PlayerEntity player) {
        this.knocker.getMind().feel(this.knocker.getPhase().ordinal() <= KnockerPhase.CURIOUS.ordinal() ? com.theneru.knocker.ai.Emotion.FEAR : com.theneru.knocker.ai.Emotion.ANGRY, 0.5, "игрок ударил меня");
        this.knocker.getMind().personality().shift(com.theneru.knocker.ai.Personality.Trait.TRUST, -4);
        this.knocker.getMind().personality().shift(com.theneru.knocker.ai.Personality.Trait.STABILITY, -1);
        if (this.knocker.getPhase().ordinal() >= KnockerPhase.LOVE.ordinal()) {
            this.startSulk(player);
        } else {
            this.set(KnockerMood.Mood.ANGRY, 60);
        }
    }

    public void onInsult(PlayerEntity player) {
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.SAD, 0.4, "игрок меня обидел словами");
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.IRRITATED, 0.35, "игрок меня обидел словами");
        this.knocker.getMind().personality().shift(com.theneru.knocker.ai.Personality.Trait.TRUST, -2);
        if (this.knocker.getPhase().ordinal() >= KnockerPhase.LOVE.ordinal() && this.knocker.getRandom().nextBoolean()) {
            this.startSulk(player);
        } else {
            this.set(KnockerMood.Mood.ANGRY, 90);
        }
    }

    public void onJealous() {
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.ANXIOUS, 0.25, "игрок говорил о других, и мне стало неспокойно");
        if (this.mood != KnockerMood.Mood.SULK) {
            this.set(KnockerMood.Mood.JEALOUS, 180);
        }
    }

    public void onLonely() {
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.SAD, 0.3, "давно никто со мной не говорил");
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.BORED, 0.4, "давно никто со мной не говорил");
        if (this.mood == KnockerMood.Mood.CALM) {
            this.set(KnockerMood.Mood.SAD, 300);
        }
    }

    private void startSulk(PlayerEntity player) {
        this.mood = KnockerMood.Mood.SULK;
        this.until = this.knocker.tickCounter + 6000;
        this.knocker.syncMood(this.mood.ordinal());
        this.knocker.rememberEvent("я обиделся на неё");
        this.knocker.getKnockerMovement().clearTarget();
    }

    private void makeUp(PlayerEntity player, String line) {
        this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.HOPE, 0.4, "мы помирились");
        this.knocker.getMind().emotions().soothe(com.theneru.knocker.ai.Emotion.SAD, 0.3);
        this.set(KnockerMood.Mood.HAPPY, 120);
        this.knocker.getChat().say(player, line);
        this.knocker.playAction("shy");
        this.knocker.spawnParticles(ParticleTypes.HEART, 5);
        this.knocker.rememberEvent("мы помирились");
    }

    public String handleChat(PlayerEntity player, String norm) {
        if (this.mood != KnockerMood.Mood.SULK) {
            return null;
        } else if (KnockerMessages.containsAny(norm, KnockerWords.SORRY)
            || KnockerMessages.containsAny(norm, "прости", "извини", "прошу прощения", "мне жаль", "не обижайся", "мир")) {
            this.set(KnockerMood.Mood.HAPPY, 120);
            this.knocker.rememberEvent("она извинилась, и я простил");
            this.knocker.playAction("shy");

            return switch (this.knocker.getPhase()) {
                case OBSESSION -> "...Ладно. Прощаю. Но я запомнил.";
                case PARANOIA -> "Прощаю. В последний раз. ПОСЛЕДНИЙ.";
                default -> "...правда?.. ладно. прощаю";
            };
        } else if (this.knocker.tickCounter - this.sulkTalkTick < 200) {
            return "";
        } else {
            this.sulkTalkTick = this.knocker.tickCounter;
            return this.knocker
                .getChat()
                .getBrain()
                .pick(new String[]{"я с тобой не разговариваю.", "...", "отстань.", "ты знаешь, что сделала.", "не хочу тебя слышать."});
        }
    }

    public boolean tick(PlayerEntity player) {
        int now = this.knocker.tickCounter;
        if (this.mood != KnockerMood.Mood.CALM && now > this.until) {
            if (this.mood == KnockerMood.Mood.SULK) {
                this.knocker.getChat().say(player, "...ладно. я больше не обижаюсь.");
            }

            this.mood = KnockerMood.Mood.CALM;
            this.knocker.syncMood(this.mood.ordinal());
        }

        switch (this.mood) {
            case HAPPY:
                if (now % 200 == 0 && this.knocker.distanceTo(player) < 10.0F) {
                    this.knocker.spawnParticles(ParticleTypes.HEART, 1);
                }
                break;
            case JEALOUS:
            case ANGRY:
                if (now % 300 == 0 && this.knocker.distanceTo(player) < 10.0F) {
                    this.knocker.spawnParticles(ParticleTypes.ANGRY_VILLAGER, 1);
                }
                break;
            case SAD:
                if (now % 600 == 0 && this.knocker.distanceTo(player) < 6.0F && this.knocker.getRandom().nextInt(3) == 0) {
                    this.knocker.playSoundAtSelf(ModSounds.BREATH, 0.25F, 0.7F);
                }
                break;
            case SULK:
                this.knocker.getNavigation().stop();
                Vec3d away = this.knocker.getPos().subtract(player.getPos());
                this.knocker
                    .getLookControl()
                    .lookAt(this.knocker.getX() + away.x, this.knocker.getEyeY(), this.knocker.getZ() + away.z);
                this.knocker.setHeadYaw(this.knocker.getBodyYaw());
                return true;
        }

        return false;
    }

    public String aiLine() {
        return this.mood == KnockerMood.Mood.CALM ? "" : "Настроение сейчас: " + this.mood.ai + ".";
    }

    public static enum Mood {
        CALM("спокоен", "ты спокоен"),
        HAPPY("рад", "ты сейчас счастлив и тёплый, тебе хорошо с ней"),
        JEALOUS("ревнует", "ты сейчас ревнуешь: она говорила о других — ты колкий и подозрительный"),
        SAD("грустит", "тебе сейчас грустно и одиноко, ты тихий"),
        ANGRY("злится", "ты сейчас злишься на неё, отвечаешь резко"),
        SULK("обижен", "ты обижен и демонстративно не хочешь разговаривать: отвечай коротко и холодно, жди извинений");

        public final String title;
        public final String ai;

        private Mood(String title, String ai) {
            this.title = title;
            this.ai = ai;
        }
    }
}
