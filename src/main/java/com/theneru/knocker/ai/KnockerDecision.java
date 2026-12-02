package com.theneru.knocker.ai;

/**
 * One structured decision from the language model.
 *
 * @param understood short paraphrase of what the player meant (debug reason, never shown in chat)
 * @param say        the line to send in chat; may be empty when Knocker chooses silence
 * @param structured whether the model answered in the JSON format (false = plain text salvage)
 */
public record KnockerDecision(
    String understood,
    String say,
    Emotion emotion,
    AiAction action,
    String target,
    Gesture gesture,
    String remember,
    boolean structured
) {
    public KnockerDecision withSay(String newSay) {
        return new KnockerDecision(understood, newSay, emotion, action, target, gesture, remember, structured);
    }
}
