package com.theneru.knocker.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PlanRulesTest {
    private static PlanRules.Facts facts(int phase, boolean sameDim, float dist, double trust) {
        return new PlanRules.Facts(phase, sameDim, dist, false, false, trust, true, false, false);
    }

    @Test
    void phaseOneApproachesCautiously() {
        PlanRules.Decision d = PlanRules.decide(AiAction.COME, "", facts(0, true, 20, 0));
        assertEquals(PlanRules.Verdict.ACCEPT, d.verdict());
        assertEquals(AiAction.COME, d.action());
        assertTrue(d.cautious());
        assertTrue(PlanRules.describe(d, "").contains("УЖЕ делаешь"));
    }

    @Test
    void otherDimensionIsImpossibleWithReason() {
        PlanRules.Decision d = PlanRules.decide(AiAction.COME, "", facts(3, false, Float.MAX_VALUE, 50));
        assertEquals(PlanRules.Verdict.IMPOSSIBLE, d.verdict());
        assertTrue(d.reason().contains("разных измерениях"));
    }

    @Test
    void earlyPhaseRefusesTouchWithPhaseReason() {
        PlanRules.Decision d = PlanRules.decide(AiAction.HUG, "", facts(0, true, 3, 0));
        assertEquals(PlanRules.Verdict.REFUSE, d.verdict());
        assertTrue(d.reason().contains("дикий"));
    }

    @Test
    void hugFromAfarWalksOverFirst() {
        PlanRules.Decision d = PlanRules.decide(AiAction.HUG, "", facts(3, true, 30, 60));
        assertEquals(PlanRules.Verdict.ACCEPT, d.verdict());
        assertEquals(AiAction.COME, d.action());
        assertEquals(AiAction.HUG, d.requested());
    }

    @Test
    void alreadyNearJustLooks() {
        PlanRules.Decision d = PlanRules.decide(AiAction.COME, "", facts(2, true, 2, 30));
        assertEquals(AiAction.LOOK, d.action());
    }

    @Test
    void protectWithoutMonstersIsImpossible() {
        PlanRules.Decision d = PlanRules.decide(AiAction.PROTECT, "", facts(3, true, 5, 50));
        assertEquals(PlanRules.Verdict.IMPOSSIBLE, d.verdict());
    }

    @Test
    void wordsMustMatchDeeds() {
        assertFalse(ResponseValidator.consistent("Нет. Не подойду.", PlanRules.Verdict.ACCEPT));
        assertTrue(ResponseValidator.consistent("...иду. медленно.", PlanRules.Verdict.ACCEPT));
        assertFalse(ResponseValidator.consistent("Сейчас подойду!", PlanRules.Verdict.IMPOSSIBLE));
        assertTrue(ResponseValidator.consistent("Я не иду. Мы в разных мирах.", PlanRules.Verdict.IMPOSSIBLE));
        assertTrue(ResponseValidator.consistent("Не могу. Я далеко.", PlanRules.Verdict.IMPOSSIBLE));
        assertFalse(ResponseValidator.consistent("Вже йду до тебе.", PlanRules.Verdict.REFUSE));
        assertFalse(ResponseValidator.consistent("Подошёл. Не бойся.", PlanRules.Verdict.ACCEPT));
        assertTrue(ResponseValidator.consistent("Иду. Не бойся.", PlanRules.Verdict.ACCEPT));
    }

    @Test
    void understandingParsesAndFallsBack() {
        Understanding u = Understanding.parse("{\"meaning\": \"игрок просит подойти\", \"kind\": \"request\", \"action\": \"come\", \"target\": \"\"}", "подойди");
        assertTrue(u.ok());
        assertEquals(AiAction.COME, u.action());
        assertEquals(Understanding.Kind.REQUEST, u.kind());
        Understanding f = Understanding.parse("мусор", "подойди");
        assertFalse(f.ok());
        assertEquals(AiAction.NONE, f.action());
    }

    @Test
    void followWithDestinationBecomesEscort() {
        PlanRules.Decision d = PlanRules.decide(AiAction.FOLLOW, "mineshaft", facts(2, true, 6, 30));
        assertEquals(AiAction.ESCORT, d.action());
    }

    @Test
    void lookFromFarIsNoAction() {
        assertEquals(PlanRules.Verdict.NONE, PlanRules.decide(AiAction.LOOK, "", facts(2, true, 130, 30)).verdict());
    }

    @Test
    void calculatorFacts() {
        assertEquals("17 × 23 = 391", MathFacts.find("сколько будет 17 умножить на 23?").get(0));
        assertEquals("15 × 4 = 60", MathFacts.find("скільки буде 15 помножити на 4").get(0));
        assertEquals("7 + 8 = 15", MathFacts.find("7+8").get(0));
        assertEquals("10 ÷ 4 = 2,5", MathFacts.find("10 разделить на 4").get(0));
        assertTrue(MathFacts.find("привет, как дела").isEmpty());
    }
}
