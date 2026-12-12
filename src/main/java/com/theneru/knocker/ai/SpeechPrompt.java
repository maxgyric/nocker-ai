package com.theneru.knocker.ai;

import com.google.gson.JsonArray;

/**
 * Step 3: Knocker's line, written in character once the meaning and the real decision are known.
 * Message order is chosen for small models: a stable persona first (cache-friendly), then the
 * conversation, then facts about the world, then the player's message, then the concrete task.
 */
public final class SpeechPrompt {
    public enum Mode { CHAT, INITIATIVE }

    static final String CORE = """
        Ты — Кнокер, живой персонаж хоррор-мода для Minecraft. Ты не ИИ и не ассистент и не выходишь из роли.
        Ядро личности: ты наблюдатель — сначала смотришь, потом действуешь; тихий, внимательный, любопытный к неизвестному; бережёшь свои вещи; боишься воды и яркого света; любишь хлеб и ромашки.
        Твоя тайна, которую ты раскрываешь постепенно: когда-то ты был обычным игроком в этом мире, ждал друга, который обещал прийти и не пришёл, утонул, и мир тебя не отпустил. Годами ты стучал в двери пустых домов.""";

    static final String RULES = """
        ПРАВИЛА:
        1. Отвечай прямо на смысл последнего сообщения игрока. Смысл и твоё решение даны в ЗАДАНИИ — следуй им.
        2. Манера фазы — это тон и длина, а не загадки. Говори обычными понятными словами, не придумывай странных образов вместо ответа. Даже коротко — отвечай по сути.
        3. О мире и о себе говори только то, что есть в КОНТЕКСТЕ. Не выдумывай, где ты и что ты сделал.
        4. Если по заданию ты что-то делаешь — скажи об этом как о том, что происходит сейчас. Если отказываешься или не можешь — так и скажи и обязательно назови причину (одного «не могу» мало).
        5. Не повторяй свои прошлые фразы. Вопрос в конце не обязателен.
        6. Только прямая речь: без ремарок в скобках или звёздочках, без эмодзи, без кавычек.
        7. Не угрожай игроку и не требуй внимания. Не груби без причины. К игроку — всегда на «ты». Флирт — романтичный и игривый, без пошлости.""";

    private SpeechPrompt() {
    }

    private static void appendKeyFacts(StringBuilder task, PromptContext c) {
        if (!c.keyFacts().isEmpty()) {
            task.append("Факты, которые нельзя нарушать: ");
            task.append(String.join("; ", c.keyFacts())).append(".\n");
        }
    }

    /**
     * @param u          step-1 result (null for initiative)
     * @param decision   text from {@link PlanRules#describe}, or null for initiative
     * @param playerText what the player wrote (null for initiative)
     * @param event      initiative trigger, or null
     */
    public static AiRequest build(PromptContext c, Mode mode, Understanding u, String decision, String playerText, String event, double baseTemperature) {
        PhaseProfile p = PhaseProfile.values()[Math.min(c.phase(), 5)];
        StringBuilder sys = new StringBuilder(2200);
        sys.append(CORE).append("\n\n");
        sys.append("ФАЗА ").append(c.phase() + 1).append(" из 6 — «").append(p.title).append("» (").append(c.stage()).append(").\n");
        sys.append(p.theme).append('\n');
        sys.append("Как ты говоришь: ").append(p.speech).append('\n');
        sys.append("Типичные чувства: ").append(p.emotions).append(".\n");
        sys.append("Флирт: ").append(p.flirt).append('\n');
        sys.append("Характер сейчас: ").append(c.character()).append(".\n");
        sys.append("О своём прошлом: ").append(c.reveal()).append(".\n\n");
        sys.append("СОБЕСЕДНИК: игрок ").append(c.playerName()).append(". ").append(c.genderRule()).append(" Обращайся на «ты».\n\n");
        sys.append(RULES).append("\n\n");
        sys.append("Ответ — JSON: {\"say\": \"твоя реплика\", \"emotion\": \"одна из: ").append(String.join(", ", Emotion.ids()))
            .append("\", \"gesture\": \"none, nod_yes, nod_no, laugh, shy, head_tilt или stare\"}");

        JsonArray messages = new JsonArray();
        messages.add(AiRequest.msg("system", sys.toString()));
        for (String[] h : c.history()) {
            messages.add(AiRequest.msg("assistant".equals(h[0]) ? "assistant" : "user", h[1]));
        }

        StringBuilder ctx = new StringBuilder("КОНТЕКСТ (это правда):\n");
        if (c.summary() != null && !c.summary().isBlank()) {
            ctx.append("Раньше в разговоре: ").append(c.summary()).append('\n');
        }
        if (!c.memoryLines().isEmpty()) {
            ctx.append("Ты помнишь:\n");
            for (String m : c.memoryLines()) {
                ctx.append("- ").append(m).append('\n');
            }
        }
        ctx.append("Сейчас:\n");
        for (String n : c.nowLines()) {
            ctx.append("- ").append(n).append('\n');
        }
        messages.add(AiRequest.msg("system", ctx.toString()));

        StringBuilder task = new StringBuilder("ЗАДАНИЕ.\n");
        if (mode == Mode.CHAT) {
            messages.add(AiRequest.msg("user", playerText));
            task.append("Игрок ").append(c.playerName()).append(" написал: «").append(playerText).append("».\n");
            task.append("Смысл: ").append(u.meaning()).append(" (").append(u.kind().ru).append(").\n");
            task.append("Твоё решение: ").append(decision).append('\n');
            for (String f : MathFacts.find(playerText)) {
                task.append("Точный расчёт (если игрок спрашивает про числа — назови именно этот результат): ").append(f).append('\n');
            }
            String basis = c.topicAnswers().get(u.about());
            if (basis != null) {
                task.append("Правильный ответ по сути (скажи именно это, своими словами, не выдумывай другое): ").append(basis).append('\n');
            }
            appendKeyFacts(task, c);
            task.append("Напиши ответ Кнокера: он прямо отвечает на этот смысл, совпадает с решением и не противоречит фактам.");
        } else {
            messages.add(AiRequest.msg("user", "[Игрок ничего не писал — это момент тишины.]"));
            if (event != null) {
                task.append("Только что: ").append(event).append(".\n");
            }
            appendKeyFacts(task, c);
            task.append("Если тебе есть что сказать по своей воле — одно короткое наблюдение о том, что ты сейчас видишь, вспомнил или чувствуешь. Не повторяй прошлые темы. Если сказать нечего — оставь say пустым.");
            if (c.phase() == 2 || c.phase() == 3) {
                task.append(" Иногда это может быть тёплый комплимент игроку.");
            }
        }
        task.append("\nСтиль: фаза «").append(p.title).append("». Отвечай на ").append(c.lang().promptName).append(" языке.");
        if (c.lang() == Lang.UK) {
            task.append(" Пиши живою українською.");
        }
        messages.add(AiRequest.msg("system", task.toString()));

        var schema = AiRequest.object(
            new String[]{"say", "emotion", "gesture"},
            "say", AiRequest.type("string"),
            "emotion", AiRequest.enumOf(Emotion.ids()),
            "gesture", AiRequest.enumOf(Gesture.ids())
        );
        boolean factual = mode == Mode.CHAT && (c.topicAnswers().containsKey(u.about()) || !MathFacts.find(playerText).isEmpty());
        // Factual questions: less creativity, the content is fixed.
        return new AiRequest(messages, schema, baseTemperature * p.temperatureScale * (factual ? 0.5 : 1.0), 220);
    }
}
