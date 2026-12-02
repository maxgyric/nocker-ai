package com.theneru.knocker.ai;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import java.io.StringReader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns raw model output into a {@link KnockerDecision}.
 * Tolerates code fences, text around the JSON object, alternative field names,
 * nested {"action": {"type": ..., "target": ...}} and the legacy "[действие: ...]" tag.
 */
public final class DecisionParser {
    private static final Pattern THINK = Pattern.compile("(?s)<think>.*?</think>");
    private static final Pattern LEGACY_TAG = Pattern.compile("\\[\\s*(?:действие|дія|action)\\s*:\\s*([^\\]]+)\\]", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private DecisionParser() {
    }

    public static KnockerDecision parse(String raw) {
        if (raw == null) {
            return empty(false);
        }
        String text = THINK.matcher(raw).replaceAll("").trim();
        text = text.replaceAll("(?s)^```(?:json)?\\s*", "").replaceAll("(?s)\\s*```\\s*$", "").trim();

        JsonObject obj = extractObject(text);
        if (obj != null) {
            String say = firstString(obj, "say", "text", "reply", "message", "answer", "response");
            String understood = firstString(obj, "understood", "intent", "meaning");
            String emotion = firstString(obj, "emotion", "feeling", "mood");
            String gesture = firstString(obj, "gesture", "animation");
            String remember = firstString(obj, "remember", "memory", "fact");
            String target = firstString(obj, "target", "place");
            String action = null;
            JsonElement a = obj.get("action");
            if (a != null && a.isJsonObject()) {
                JsonObject ao = a.getAsJsonObject();
                action = firstString(ao, "type", "id", "name", "action");
                if (target == null) {
                    target = firstString(ao, "target", "place");
                }
            } else {
                action = firstString(obj, "action", "act");
            }
            AiAction parsedAction = AiAction.parse(action);
            if (say != null) {
                Matcher m = LEGACY_TAG.matcher(say);
                if (m.find()) {
                    if (parsedAction == AiAction.NONE) {
                        parsedAction = AiAction.parse(m.group(1));
                    }
                    say = LEGACY_TAG.matcher(say).replaceAll("").trim();
                }
            }
            return new KnockerDecision(
                nz(understood), nz(say), Emotion.parse(emotion), parsedAction, nz(target), Gesture.parse(gesture), nz(remember), true
            );
        }

        // Plain text: the model ignored the format. Salvage the speech and any legacy action tag.
        AiAction action = AiAction.NONE;
        Matcher m = LEGACY_TAG.matcher(text);
        if (m.find()) {
            action = AiAction.parse(m.group(1));
        }
        String say = LEGACY_TAG.matcher(text).replaceAll("").trim();
        if (say.startsWith("{")) {
            say = "";
        }
        return new KnockerDecision("", say, Emotion.CALM, action, "", Gesture.NONE, "", false);
    }

    /** The JSON object inside a raw model reply, or null. */
    static JsonObject object(String raw) {
        if (raw == null) {
            return null;
        }
        String text = THINK.matcher(raw).replaceAll("").trim();
        text = text.replaceAll("(?s)^```(?:json)?\\s*", "").replaceAll("(?s)\\s*```\\s*$", "").trim();
        return extractObject(text);
    }

    static String str(JsonObject o, String... keys) {
        return firstString(o, keys);
    }

    private static JsonObject extractObject(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        String candidate = text.substring(start, end + 1);
        try {
            JsonReader reader = new JsonReader(new StringReader(candidate));
            reader.setLenient(true);
            JsonElement el = JsonParser.parseReader(reader);
            return el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String firstString(JsonObject o, String... keys) {
        for (String k : keys) {
            JsonElement e = o.get(k);
            if (e != null && !e.isJsonNull()) {
                if (e.isJsonPrimitive()) {
                    return e.getAsString().trim();
                }
                if (e.isJsonArray() && e.getAsJsonArray().size() > 0 && e.getAsJsonArray().get(0).isJsonPrimitive()) {
                    return e.getAsJsonArray().get(0).getAsString().trim();
                }
            }
        }
        return null;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static KnockerDecision empty(boolean structured) {
        return new KnockerDecision("", "", Emotion.CALM, AiAction.NONE, "", Gesture.NONE, "", structured);
    }
}
