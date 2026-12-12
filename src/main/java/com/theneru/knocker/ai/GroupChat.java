package com.theneru.knocker.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The conversation around Knocker when several players talk to him: who said what, in order.
 * Each player's long-term memory stays separate (KnockerMemoryStore, per UUID); this log is what
 * lets the model follow a group conversation and answer the right person.
 */
public final class GroupChat {
    public record Line(UUID who, String name, boolean knocker, String text, long time) {
    }

    private static final int LIMIT = 60;
    private final Deque<Line> lines = new ArrayDeque<>();

    public void add(UUID who, String name, boolean knocker, String text, long time) {
        if (text == null || text.isBlank() || text.startsWith("(")) {
            return;
        }
        lines.addLast(new Line(who, name, knocker, text, time));
        while (lines.size() > LIMIT) {
            lines.removeFirst();
        }
    }

    /** Distinct players who spoke within the window. */
    public Set<String> speakers(long now, long window) {
        Set<String> names = new LinkedHashSet<>();
        for (Line l : lines) {
            if (!l.knocker() && now - l.time() <= window) {
                names.add(l.name());
            }
        }
        return names;
    }

    /**
     * Recent group conversation for the model, oldest first. Player lines carry the speaker's
     * name ("Маша: …"), Knocker's lines say whom he answered ("(Маше) …" is avoided: plain text).
     */
    public List<String[]> window(int maxMessages, int maxChars, long now, long window) {
        List<String[]> out = new ArrayList<>();
        int chars = 0;
        Iterator<Line> it = lines.descendingIterator();
        while (it.hasNext() && out.size() < maxMessages) {
            Line l = it.next();
            if (now - l.time() > window) {
                break;
            }
            String content = l.knocker() ? l.text() : l.name() + ": " + l.text();
            chars += content.length();
            if (chars > maxChars && !out.isEmpty()) {
                break;
            }
            out.add(0, new String[]{l.knocker() ? "assistant" : "user", content});
        }
        return out;
    }

    public void clear() {
        lines.clear();
    }
}
