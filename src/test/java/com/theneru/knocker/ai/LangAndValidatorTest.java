package com.theneru.knocker.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LangAndValidatorTest {
    @Test
    void detectsUkrainian() {
        assertEquals(Lang.UK, Lang.detect("привіт, що ти робиш?", Lang.RU));
        assertEquals(Lang.UK, Lang.detect("йди сюди", Lang.RU));
        assertEquals(Lang.UK, Lang.detect("де ти зараз", Lang.RU));
    }

    @Test
    void detectsRussian() {
        assertEquals(Lang.RU, Lang.detect("привет, что ты делаешь?", Lang.UK));
        assertEquals(Lang.RU, Lang.detect("подойди сюда, тут ёлка", Lang.UK));
    }

    @Test
    void ambiguousShortReplyKeepsConversationLanguage() {
        assertEquals(Lang.UK, Lang.detect("да", Lang.UK));
        assertEquals(Lang.RU, Lang.detect("ок", Lang.RU));
    }

    @Test
    void configOverridesDetection() {
        assertEquals(Lang.UK, Lang.fromConfig("uk", Lang.RU));
        assertEquals(null, Lang.fromConfig("auto", null));
    }

    @Test
    void cleanStripsStageDirections() {
        assertEquals("Я здесь.", ResponseValidator.clean("*смотрит из-за дерева* Я здесь. 🙂"));
        assertEquals("Тихо.", ResponseValidator.clean("— «Тихо.»"));
    }

    @Test
    void cleanCutsLongLinesAtSentenceEnd() {
        String longText = "Это первое предложение. ".repeat(30);
        String c = ResponseValidator.clean(longText);
        assertTrue(c.length() <= ResponseValidator.MAX_CHARS + 1);
        assertTrue(c.endsWith("."));
    }

    @Test
    void acceptsNormalLines() {
        assertEquals(ResponseValidator.Problem.NONE,
            ResponseValidator.check("Да. Я видел её вчера.", "ты видел пещеру?", List.of("Привет."), false));
        assertEquals(ResponseValidator.Problem.NONE,
            ResponseValidator.check("Так, бачив.", "ти бачив печеру?", List.of(), false));
    }

    @Test
    void shortAnswersAreAllowed() {
        // 1.0.0 rejected anything under three words and replaced it with a template.
        assertEquals(ResponseValidator.Problem.NONE, ResponseValidator.check("Нет.", "ты боишься?", List.of(), false));
    }

    @Test
    void rejectsRepeatAndForeignScript() {
        assertEquals(ResponseValidator.Problem.REPEAT,
            ResponseValidator.check("Я здесь, рядом.", "где ты", List.of("я здесь рядом"), false));
        assertEquals(ResponseValidator.Problem.FOREIGN_SCRIPT,
            ResponseValidator.check("I am watching you from the trees", "где ты", List.of(), false));
        assertEquals(ResponseValidator.Problem.FOREIGN_SCRIPT,
            ResponseValidator.check("我在这里", "где ты", List.of(), false));
    }

    @Test
    void latinItemNamesInsideCyrillicAreFine() {
        assertFalse(ResponseValidator.hasForeignScript("У тебя diamond_pickaxe? Хорошая вещь."));
    }

    @Test
    void emptyOnlyAllowedForInitiative() {
        assertEquals(ResponseValidator.Problem.EMPTY, ResponseValidator.check("", "привет", List.of(), false));
        assertEquals(ResponseValidator.Problem.NONE, ResponseValidator.check("", null, List.of(), true));
    }

    @Test
    void rejectsParrot() {
        assertEquals(ResponseValidator.Problem.PARROT, ResponseValidator.check("красивый закат", "смотри какой красивый закат", List.of(), false));
    }

    @Test
    void actionAliases() {
        assertEquals(AiAction.COME, AiAction.parse("подойти"));
        assertEquals(AiAction.GIVE_SPACE, AiAction.parse("go-away"));
        assertEquals(AiAction.HOLD_HAND, AiAction.parse("hold hand"));
        assertEquals(AiAction.NONE, AiAction.parse(""));
        assertEquals(AiAction.NONE, AiAction.parse("teleport"));
    }
}
