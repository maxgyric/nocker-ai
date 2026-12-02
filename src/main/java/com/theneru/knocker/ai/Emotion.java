package com.theneru.knocker.ai;

import java.util.Locale;

/**
 * Emotions Knocker can feel. Close states from the design doc are merged (interest → curious,
 * bewilderment → confused, uncertainty → doubt) so the model can actually tell them apart.
 * Valence and arousal feed the long-term mood; half-life is how fast a feeling fades on its own.
 */
public enum Emotion {
    CALM("calm", "спокойствие", 0.3, 0.1, 600),
    CURIOUS("curious", "любопытство", 0.4, 0.5, 240),
    JOY("joy", "радость", 0.9, 0.6, 300),
    SURPRISE("surprise", "удивление", 0.1, 0.8, 30),
    SHY("shy", "смущение", 0.2, 0.5, 60),
    SAD("sad", "грусть", -0.7, 0.2, 600),
    FEAR("fear", "страх", -0.8, 0.9, 120),
    ANXIOUS("anxious", "беспокойство", -0.5, 0.6, 300),
    IRRITATED("irritated", "раздражение", -0.4, 0.5, 120),
    ANGRY("angry", "гнев", -0.8, 0.9, 180),
    CONFUSED("confused", "растерянность", -0.2, 0.5, 90),
    PROUD("proud", "гордость", 0.7, 0.4, 600),
    NOSTALGIC("nostalgic", "ностальгия", 0.1, 0.2, 600),
    GRATEFUL("grateful", "благодарность", 0.8, 0.3, 900),
    PLAYFUL("playful", "игривость", 0.7, 0.6, 180),
    TENDER("tender", "нежность", 0.8, 0.3, 600),
    DOUBT("doubt", "сомнение", -0.3, 0.3, 400),
    DETERMINED("determined", "решимость", 0.4, 0.7, 600),
    HOPE("hope", "надежда", 0.6, 0.4, 900),
    REGRET("regret", "сожаление", -0.6, 0.3, 900),
    BORED("bored", "скука", -0.2, 0.0, 300),
    TIRED("tired", "усталость", -0.2, 0.0, 900);

    public final String id;
    public final String ru;
    public final double valence;
    public final double arousal;
    public final int halfLifeSec;

    Emotion(String id, String ru, double valence, double arousal, int halfLifeSec) {
        this.id = id;
        this.ru = ru;
        this.valence = valence;
        this.arousal = arousal;
        this.halfLifeSec = halfLifeSec;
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
