package com.theneru.knocker.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DecisionParserTest {
    @Test
    void parsesFullStructuredReply() {
        KnockerDecision d = DecisionParser.parse("""
            {"understood": "игрок нашёл пещеру", "emotion": "curious", "say": "Пещера? Покажи.", "action": "come", "target": "", "gesture": "head_tilt", "remember": ""}
            """);
        assertTrue(d.structured());
        assertEquals("Пещера? Покажи.", d.say());
        assertEquals(AiAction.COME, d.action());
        assertEquals(Emotion.CURIOUS, d.emotion());
        assertEquals(Gesture.HEAD_TILT, d.gesture());
        assertEquals("игрок нашёл пещеру", d.understood());
    }

    @Test
    void toleratesCodeFenceAndChatter() {
        KnockerDecision d = DecisionParser.parse("Вот ответ:\n```json\n{\"say\": \"Иду.\", \"action\": \"follow\"}\n```");
        assertTrue(d.structured());
        assertEquals("Иду.", d.say());
        assertEquals(AiAction.FOLLOW, d.action());
    }

    @Test
    void nestedActionObject() {
        KnockerDecision d = DecisionParser.parse("{\"say\": \"Пойдём.\", \"action\": {\"type\": \"escort\", \"target\": \"village\"}}");
        assertEquals(AiAction.ESCORT, d.action());
        assertEquals("village", d.target());
    }

    @Test
    void unknownValuesFallBackSafely() {
        KnockerDecision d = DecisionParser.parse("{\"say\": \"Хм.\", \"action\": \"explode_world\", \"emotion\": \"???\", \"gesture\": \"backflip\"}");
        assertEquals(AiAction.NONE, d.action());
        assertEquals(Emotion.CALM, d.emotion());
        assertEquals(Gesture.NONE, d.gesture());
    }

    @Test
    void plainTextWithLegacyTag() {
        KnockerDecision d = DecisionParser.parse("Сейчас подойду [действие: подойти]");
        assertFalse(d.structured());
        assertEquals("Сейчас подойду", d.say());
        assertEquals(AiAction.COME, d.action());
    }

    @Test
    void legacyTagInsideSayIsStripped() {
        KnockerDecision d = DecisionParser.parse("{\"say\": \"Держи [действие: подарок]\", \"action\": \"none\"}");
        assertEquals("Держи", d.say());
        assertEquals(AiAction.GIFT_FOOD, d.action());
    }

    @Test
    void thinkBlocksRemoved() {
        KnockerDecision d = DecisionParser.parse("<think>hmm</think>{\"say\": \"Да.\"}");
        assertEquals("Да.", d.say());
    }

    @Test
    void brokenJsonIsNotSpokenAloud() {
        KnockerDecision d = DecisionParser.parse("{\"say\": \"незакрыт");
        assertEquals("", d.say());
    }

    @Test
    void lenientJsonWithSingleQuotes() {
        KnockerDecision d = DecisionParser.parse("{'say': 'Тихо тут.', 'action': 'stay'}");
        assertEquals("Тихо тут.", d.say());
        assertEquals(AiAction.STAY, d.action());
    }
}
