package com.theneru.knocker.ai;

import com.google.gson.JsonArray;
import java.util.List;

/**
 * Step 1: a neutral "language understanding" request with no character and no style.
 * The small model only has to say what the player meant and whether he asks for an action.
 * Low temperature, short output. Its result is never shown to the player.
 */
public final class UnderstandPrompt {
    static final String SYSTEM = """
        Ты — модуль понимания речи для персонажа Minecraft по имени Кнокер. Ты НЕ отвечаешь игроку. Ты только определяешь, что игрок имел в виду.
        Игрок пишет по-русски или по-украински, бывает с опечатками, сленгом, без знаков препинания.
        Учитывай последние реплики: короткие сообщения («да», «нет», «давай», «а почему?», «не это», «я про другое», «ага») относятся к последней реплике Кнокера.

        Поля ответа:
        meaning — что хочет игрок, одной простой фразой на русском, от третьего лица («игрок просит…», «игрок спрашивает…», «игрок рассказывает…»).
        kind — тип сообщения: question, request, statement, greeting, farewell, feelings, compliment, joke, insult, apology, answer, other.
        action — действие в игре, которое игрок ПРОСИТ Кнокера сделать сейчас. Если игрок ни о чём не просит (спрашивает, рассказывает, шутит, здоровается) — none. Если просит НЕ делать что-то («не подходи», «не ходи за мной») — give_space или stop.
        target — только для escort: village, mineshaft, portal, ship или home. Иначе пустая строка.
        about — о чём вопрос: where_knocker (где Кнокер, близко ли он, видит ли игрока), knocker_visited (бывал ли Кнокер где-то: Незер, Энд, деревня…), time (время суток, день или ночь), other (всё остальное).
        Если игрок соглашается на предложение Кнокера куда-то его отвести или проводить — action escort и target этого места.
        Вопросы «где ты?», «ты рядом?», «ты меня видишь?» — это вопросы, action none.
        look — только если игрок просит посмотреть НА НЕГО самого. «Смотри, какой закат» — это рассказ, action none.
        Слова из Minecraft: Незер (адское измерение, не «озеро»), Энд (Край), Верхний мир, портал, крипер, эндермен, зомби, скелет, алмазы, шахта, деревня.

        Действия:
        come — подойти к игроку
        follow — идти следом за игроком
        stay — остаться на месте и ждать
        stop — прекратить то, что Кнокер сейчас делает
        give_space — отойти, оставить игрока в покое
        look — посмотреть на игрока
        go_home — пойти в дом игрока
        escort — проводить игрока к месту
        protect — защитить игрока от монстра
        gift_food — дать игроку еды
        hug — обнять
        hold_hand — взять за руку
        sit — сесть рядом
        dance — потанцевать
        none — ничего не делать

        Примеры (сообщение → ответ):
        «иди сюда быстрее» → {"meaning": "игрок просит Кнокера подойти к нему", "kind": "request", "action": "come", "target": "", "about": "other"}
        «йди до мене» → {"meaning": "игрок просит Кнокера подойти", "kind": "request", "action": "come", "target": "", "about": "other"}
        «а ты где вообще?» → {"meaning": "игрок спрашивает, где сейчас Кнокер", "kind": "question", "action": "none", "target": "", "about": "where_knocker"}
        Кнокер: «Хочешь, отведу тебя к деревне?» Игрок: «давай» → {"meaning": "игрок соглашается, чтобы Кнокер проводил его до деревни", "kind": "answer", "action": "escort", "target": "village", "about": "other"}
        «не подходи ко мне» → {"meaning": "игрок просит Кнокера не приближаться", "kind": "request", "action": "give_space", "target": "", "about": "other"}
        «сколько будет 12 плюс 5» → {"meaning": "игрок спрашивает, сколько будет 12 + 5", "kind": "question", "action": "none", "target": "", "about": "other"}
        «я нашла пещеру» → {"meaning": "игрок рассказывает, что нашёл пещеру", "kind": "statement", "action": "none", "target": "", "about": "other"}
        «ты рядом?» → {"meaning": "игрок спрашивает, близко ли Кнокер", "kind": "question", "action": "none", "target": "", "about": "where_knocker"}
        «ты был в Энде?» → {"meaning": "игрок спрашивает, бывал ли Кнокер в Энде", "kind": "question", "action": "none", "target": "", "about": "knocker_visited"}
        «уже ночь?» → {"meaning": "игрок спрашивает, наступила ли ночь", "kind": "question", "action": "none", "target": "", "about": "time"}
        """;

    private UnderstandPrompt() {
    }

    /**
     * @param recent last turns, oldest first: {"user"|"assistant", text}
     */
    public static AiRequest build(List<String[]> recent, String playerText) {
        StringBuilder u = new StringBuilder();
        if (!recent.isEmpty()) {
            u.append("Последние реплики:\n");
            for (String[] t : recent) {
                u.append("user".equals(t[0]) ? "Игрок: " : "Кнокер: ").append(t[1]).append('\n');
            }
            u.append('\n');
        }
        u.append("Сообщение игрока: «").append(playerText).append("»\n\nВерни JSON.");
        JsonArray messages = new JsonArray();
        messages.add(AiRequest.msg("system", SYSTEM));
        messages.add(AiRequest.msg("user", u.toString()));
        var schema = AiRequest.object(
            new String[]{"meaning", "kind", "action", "target", "about"},
            "meaning", AiRequest.type("string"),
            "kind", AiRequest.enumOf(Understanding.Kind.ids()),
            "action", AiRequest.enumOf(AiAction.ids()),
            "target", AiRequest.type("string"),
            "about", AiRequest.enumOf(Understanding.Topic.ids())
        );
        return new AiRequest(messages, schema, 0.1, 140);
    }
}
