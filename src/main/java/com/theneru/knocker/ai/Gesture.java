package com.theneru.knocker.ai;

import java.util.Locale;

/** Body-language cues backed by animations that already exist in the original model. */
public enum Gesture {
    NONE("none", null),
    NOD_YES("nod_yes", null),
    NOD_NO("nod_no", null),
    LAUGH("laugh", "laugh"),
    SHY("shy", "shy"),
    HEAD_TILT("head_tilt", "head_tilt"),
    STARE("stare", "stare");

    public final String id;
    /** GeckoLib animation name in knocker.animation.json, or null for nods (driven by the model). */
    public final String animation;

    Gesture(String id, String animation) {
        this.id = id;
        this.animation = animation;
    }

    public static Gesture parse(String raw) {
        if (raw == null) {
            return NONE;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (Gesture g : values()) {
            if (g.id.equals(s)) {
                return g;
            }
        }
        return NONE;
    }

    public static String[] ids() {
        Gesture[] v = values();
        String[] out = new String[v.length];
        for (int i = 0; i < v.length; i++) {
            out[i] = v[i].id;
        }
        return out;
    }
}
