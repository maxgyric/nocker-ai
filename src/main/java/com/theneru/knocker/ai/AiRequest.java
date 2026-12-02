package com.theneru.knocker.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** A ready-to-send model request: plain data, safe to hand to the HTTP thread. */
public record AiRequest(JsonArray messages, JsonObject schema, double temperature, int maxTokens) {
    public int promptChars() {
        int chars = 0;
        for (var m : messages) {
            chars += m.getAsJsonObject().get("content").getAsString().length();
        }
        return chars;
    }

    static JsonObject msg(String role, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", content);
        return m;
    }

    static JsonObject type(String t) {
        JsonObject o = new JsonObject();
        o.addProperty("type", t);
        return o;
    }

    static JsonObject enumOf(String[] values) {
        JsonObject o = type("string");
        JsonArray a = new JsonArray();
        for (String v : values) {
            a.add(v);
        }
        o.add("enum", a);
        return o;
    }

    static JsonObject object(String[] required, Object... namesAndTypes) {
        JsonObject props = new JsonObject();
        for (int i = 0; i < namesAndTypes.length; i += 2) {
            props.add((String) namesAndTypes[i], (JsonObject) namesAndTypes[i + 1]);
        }
        JsonObject s = new JsonObject();
        s.addProperty("type", "object");
        s.add("properties", props);
        JsonArray req = new JsonArray();
        for (String r : required) {
            req.add(r);
        }
        s.add("required", req);
        return s;
    }
}
