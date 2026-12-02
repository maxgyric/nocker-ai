package com.theneru.knocker.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EmotionAndPersonalityTest {
    @Test
    void repeatedTriggersHaveDiminishingReturns() {
        EmotionState s = new EmotionState();
        s.feel(Emotion.JOY, 0.5, "подарок", 0);
        double first = s.intensity(Emotion.JOY);
        s.feel(Emotion.JOY, 0.5, "подарок", 1);
        double second = s.intensity(Emotion.JOY) - first;
        assertEquals(0.5, first, 1e-9);
        assertTrue(second < 0.5);
        assertTrue(s.intensity(Emotion.JOY) < 1.0);
    }

    @Test
    void emotionsFadeByHalfLifeAndDisappear() {
        EmotionState s = new EmotionState();
        s.feel(Emotion.SURPRISE, 0.8, "гроза", 0);
        s.tick(Emotion.SURPRISE.halfLifeSec);
        assertEquals(0.4, s.intensity(Emotion.SURPRISE), 1e-6);
        for (int i = 0; i < 10; i++) {
            s.tick(Emotion.SURPRISE.halfLifeSec);
        }
        assertEquals(0.0, s.intensity(Emotion.SURPRISE));
    }

    @Test
    void severalEmotionsCoexistAndTopIsOrdered() {
        EmotionState s = new EmotionState();
        s.feel(Emotion.CURIOUS, 0.3, "пещера", 0);
        s.feel(Emotion.FEAR, 0.6, "темно", 0);
        s.feel(Emotion.HOPE, 0.2, "факел", 0);
        assertEquals(3, s.top(5).size());
        assertEquals(Emotion.FEAR, s.top(1).get(0).type);
        assertTrue(s.describe().contains("пещера"));
    }

    @Test
    void moodDriftsSlowlyTowardsFeelings() {
        EmotionState s = new EmotionState();
        s.feel(Emotion.JOY, 1.0, "праздник", 0);
        s.tick(1);
        assertFalse(s.mood() == EmotionState.Mood.UPBEAT || s.mood() == EmotionState.Mood.INSPIRED, "one second is not enough to change the mood");
        for (int i = 0; i < 30; i++) {
            s.feel(Emotion.JOY, 0.3, "праздник", i * 60L);
            s.tick(60);
        }
        assertTrue(s.mood() == EmotionState.Mood.UPBEAT || s.mood() == EmotionState.Mood.INSPIRED);
    }

    @Test
    void strongChangesGoToTheJournal() {
        EmotionState s = new EmotionState();
        s.feel(Emotion.SAD, 0.1, "мелочь", 0);
        assertTrue(s.journal().isEmpty());
        s.feel(Emotion.FEAR, 0.6, "игрок погиб", 0);
        assertEquals(1, s.journal().size());
    }

    @Test
    void traitsAreClampedAndDescribed() {
        Personality p = new Personality();
        p.shift(Personality.Trait.TRUST, 500);
        assertEquals(100.0, p.get(Personality.Trait.TRUST));
        p.shift(Personality.Trait.TRUST, -500);
        assertEquals(0.0, p.get(Personality.Trait.TRUST));
        p.atLeast(Personality.Trait.TRUST, 25);
        assertEquals(25.0, p.get(Personality.Trait.TRUST));
        assertEquals("ты насторожен и держишь дистанцию", p.phrase(Personality.Trait.TRUST));
        assertTrue(p.describe().length() > 20);
    }
}
