package com.theneru.knocker.ai;

import java.util.Locale;

/** Emotions the model can report for a reply. A compact first version of the emotion model. */
public enum Emotion {
    CALM("calm", "спокойствие"),
    CURIOUS("curious", "любопытство"),
    JOY("joy", "радость"),
    SURPRISE("surprise", "удивление"),
    SHY("shy", "смущение"),
    SAD("sad", "грусть"),
    FEAR("fear", "страх"),
    ANXIOUS("anxious", "беспокойство"),
    IRRITATED("irritated", "раздражение"),
    ANGRY("angry", "гнев"),
    CONFUSED("confused", "растерянность"),
    PROUD("proud", "гордость"),
    NOSTALGIC("nostalgic", "ностальгия"),
    GRATEFUL("grateful", "благодарность"),
    PLAYFUL("playful", "игривость"),
    DOUBT("doubt", "сомнение"),
    DETERMINED("determined", "решимость"),
    TIRED("tired", "усталость");

    public final String id;
    public final String ru;

    Emotion(String id, String ru) {
        this.id = id;
        this.ru = ru;
    }

    public static Emotion parse(String raw) {
        if (raw == null) {
            return CALM;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT);
        for (Emotion e : values()) {
            if (e.id.equals(s) || e.ru.equals(s)) {
                return e;
            }
        }
        return CALM;
    }

    public static String[] ids() {
        Emotion[] v = values();
        String[] out = new String[v.length];
        for (int i = 0; i < v.length; i++) {
            out[i] = v[i].id;
        }
        return out;
    }
}
