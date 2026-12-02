package com.theneru.knocker.ai;

import com.google.gson.JsonObject;
import java.util.Locale;

/**
 * Step 1 result: what the player meant, independent of Knocker's character.
 *
 * @param meaning  the message restated plainly (Russian), also shown in /knockerdiag
 * @param kind     message type
 * @param action   action the player asks Knocker to do, or NONE (also NONE when asked NOT to do something)
 * @param target   escort destination
 * @param ok       false when the model failed and this is a placeholder built from the raw text
 */
public record Understanding(String meaning, Kind kind, AiAction action, String target, Topic about, boolean ok) {
    /** What a question is about, when the answer must come from game facts rather than imagination. */
    public enum Topic {
        WHERE_KNOCKER("where_knocker"),
        KNOCKER_VISITED("knocker_visited"),
        TIME("time"),
        OTHER("other");

        public final String id;

        Topic(String id) {
            this.id = id;
        }

        public static Topic parse(String s) {
            if (s != null) {
                for (Topic t : values()) {
                    if (t.id.equalsIgnoreCase(s.trim())) {
                        return t;
                    }
                }
            }
            return OTHER;
        }

        public static String[] ids() {
            Topic[] v = values();
            String[] out = new String[v.length];
            for (int i = 0; i < v.length; i++) {
                out[i] = v[i].id;
            }
            return out;
        }
    }

    public enum Kind {
        QUESTION("question", "вопрос"),
        REQUEST("request", "просьба"),
        STATEMENT("statement", "рассказ или утверждение"),
        GREETING("greeting", "приветствие"),
        FAREWELL("farewell", "прощание"),
        FEELINGS("feelings", "игрок делится чувствами"),
        COMPLIMENT("compliment", "комплимент или флирт"),
        JOKE("joke", "шутка"),
        INSULT("insult", "грубость"),
        APOLOGY("apology", "извинение"),
        ANSWER("answer", "ответ на твой вопрос"),
        OTHER("other", "другое");

        public final String id;
        public final String ru;

        Kind(String id, String ru) {
            this.id = id;
            this.ru = ru;
        }

        public static Kind parse(String s) {
            if (s != null) {
                String t = s.trim().toLowerCase(Locale.ROOT);
                for (Kind k : values()) {
                    if (k.id.equals(t)) {
                        return k;
                    }
                }
            }
            return OTHER;
        }

        public static String[] ids() {
            Kind[] v = values();
            String[] out = new String[v.length];
            for (int i = 0; i < v.length; i++) {
                out[i] = v[i].id;
            }
            return out;
        }
    }

    public static Understanding fallback(String playerText) {
        return new Understanding(playerText == null ? "" : playerText, Kind.OTHER, AiAction.NONE, "", Topic.OTHER, false);
    }

    public static Understanding parse(String raw, String playerText) {
        JsonObject o = DecisionParser.object(raw);
        if (o == null) {
            return fallback(playerText);
        }
        String meaning = DecisionParser.str(o, "meaning", "understood", "intent");
        String kind = DecisionParser.str(o, "kind", "type");
        String action = DecisionParser.str(o, "action", "requested_action");
        String target = DecisionParser.str(o, "target", "place");
        String about = DecisionParser.str(o, "about", "topic");
        return new Understanding(
            meaning == null || meaning.isBlank() ? (playerText == null ? "" : playerText) : meaning,
            Kind.parse(kind), AiAction.parse(action), target == null ? "" : target, Topic.parse(about), true
        );
    }
}
