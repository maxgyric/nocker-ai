package com.theneru.knocker.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GroupChatTest {
    private final UUID masha = UUID.randomUUID();
    private final UUID petya = UUID.randomUUID();

    @Test
    void keepsWhoSaidWhatInOrder() {
        GroupChat g = new GroupChat();
        g.add(masha, "Маша", false, "привет", 10);
        g.add(masha, "Маша", true, "Привет.", 11);
        g.add(petya, "Петя", false, "а я?", 12);
        List<String[]> w = g.window(10, 10000, 20, 1000);
        assertEquals(3, w.size());
        assertEquals("Маша: привет", w.get(0)[1]);
        assertEquals("assistant", w.get(1)[0]);
        assertEquals("Петя: а я?", w.get(2)[1]);
    }

    @Test
    void countsDistinctRecentSpeakers() {
        GroupChat g = new GroupChat();
        g.add(masha, "Маша", false, "раз", 0);
        g.add(petya, "Петя", false, "два", 5000);
        g.add(masha, "Маша", false, "три", 5100);
        assertEquals(2, g.speakers(5200, 1000).size());
        assertEquals(2, g.speakers(5200, 10000).size());
        assertTrue(g.speakers(20000, 1000).isEmpty());
    }

    @Test
    void oldLinesAndMetaEntriesStayOut() {
        GroupChat g = new GroupChat();
        g.add(masha, "Маша", false, "давно", 0);
        g.add(masha, "Маша", true, "(молча: come)", 1);
        g.add(petya, "Петя", false, "сейчас", 9000);
        List<String[]> w = g.window(10, 10000, 9100, 1000);
        assertEquals(1, w.size());
        assertEquals("Петя: сейчас", w.get(0)[1]);
    }
}
