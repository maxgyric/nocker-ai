package com.theneru.knocker.ai;

import java.util.List;

/**
 * Everything the speech step needs, as plain text. Built from the live game by
 * {@link ContextFactory}, or from a scenario by the evaluation harness.
 *
 * @param history     recent conversation, oldest first: {"user"|"assistant", text}
 * @param summary     what happened earlier in the conversation (rolling summary), may be empty
 * @param memoryLines facts Knocker remembers (names, likes, places, his life story)
 * @param nowLines    the world right now (positions, dimensions, activity, feelings, recent actions)
 * @param keyFacts    the few facts repeated in the final task, where a small model pays most attention
 *                    (where Knocker is relative to the player, where he has been, time of day)
 * @param topicAnswers the factual answer for questions the understanding step tagged with a topic
 */
public record PromptContext(
    int phase,
    String stage,
    String playerName,
    String genderRule,
    Lang lang,
    String character,
    String reveal,
    List<String> memoryLines,
    List<String> nowLines,
    List<String> keyFacts,
    java.util.Map<Understanding.Topic, String> topicAnswers,
    String summary,
    List<String[]> history
) {
}
