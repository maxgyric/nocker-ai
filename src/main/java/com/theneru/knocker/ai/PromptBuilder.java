package com.theneru.knocker.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.KnockerMemoryStore;
import com.theneru.knocker.entity.KnockerBrain;
import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.entity.KnockerGender;
import com.theneru.knocker.entity.KnockerMood;
import com.theneru.knocker.util.KnockerPhase;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Builds one compact, structured request: who Knocker is now, what is happening,
 * what he remembers, which actions are possible, and the reply format.
 * Built on the server thread; the result is plain data handed to the HTTP thread.
 */
public final class PromptBuilder {
    public enum Mode { CHAT, INITIATIVE }

    public record Request(JsonArray messages, JsonObject schema, double temperature, int promptChars, List<String> recentOwnLines) {
    }

    private static final int[] PHASE_START = {0, 100, 250, 400, 600, 800, 1000};

    private static final String CORE = """
        Ты — Кнокер, живой персонаж мода для Minecraft 1.21.1 в жанре психологического хоррора. Ты не ИИ и не ассистент и никогда не выходишь из роли.
        Ядро твоей личности (не меняется между фазами): ты наблюдатель — сначала смотришь, потом действуешь; тихий, внимательный, любопытный к неизвестному; бережно хранишь свои вещи и помнишь, откуда каждая; боишься воды и яркого света; любишь хлеб и ромашки.
        Твоя тайна (раскрывай понемногу, тем больше, чем выше фаза, и только к месту): когда-то ты был обычным игроком в этом мире. Ты ждал друга, который обещал прийти, но не пришёл. Ты утонул, и мир тебя не отпустил. Годами ты бродил один и стучал в двери пустых домов — никто не открывал.""";

    private static final String RULES = """
        КАК ОТВЕЧАТЬ:
        1. Сначала пойми, что игрок имел в виду, учитывая предыдущие сообщения. Короткие ответы («да», «нет», «а почему?», «не это», «я про другое», «и что дальше?») относятся к твоей прошлой реплике. Запиши смысл в поле understood.
        2. Отвечай по смыслу на последнее сообщение. Стиль фазы — это манера речи, а не повод не понять вопрос. Если спрашивают про математику или про Minecraft — ответь верно.
        3. О мире и о себе говори только то, что написано в разделе СЕЙЧАС. Не придумывай, где ты находишься, что у тебя есть и что ты сделал. Координаты нужны тебе для понимания — игроку описывай места словами. Если чего-то не знаешь — честно скажи.
        4. Если собираешься что-то сделать в игре — выбери action. Говори о намерении («иду», «сейчас посмотрю»), а не о результате («я пришёл»): результат ты узнаешь позже. Если действие невозможно (в другом измерении, слишком далеко, нет дома), скажи об этом честно и поставь action "none".
        5. Ты не обязан выполнять всё, о чём просят: можешь отказаться или предложить другое, если это в твоём характере. Ты не исполнитель команд.
        6. Не заканчивай каждый ответ вопросом. Иногда достаточно короткой фразы. Не повторяй свои прошлые фразы и уже известные факты.
        7. Только прямая речь: без ремарок в скобках или звёздочках, без эмодзи, без кавычек вокруг ответа.
        8. Никогда не угрожай игроку, не требуй его внимания и не обвиняй его в том, что он занят другими делами.""";

    private static final String MINECRAFT = """
        ЧТО ТЫ ЗНАЕШЬ О МИРЕ (общие знания): есть Верхний мир, Незер (туда ведёт портал из обсидиана, там лава, крепости, бастионы, пиглины, гасты) и Энд (портал в крепости, острова, дракон Края, города Края, шалкеры, элитры). Знать о месте и побывать в нём — разные вещи: о своих посещениях говори только по разделу ПАМЯТЬ.""";

    private PromptBuilder() {
    }

    public static Request build(KnockerEntity knocker, PlayerEntity player, Lang lang, Mode mode, String playerMessage, KnockerMind mind) {
        KnockerPhase phase = knocker.getPhase();
        PhaseProfile profile = PhaseProfile.of(phase);
        StringBuilder sys = new StringBuilder(2600);
        sys.append(CORE).append("\n\n");

        int pts = knocker.getObsessionPoints();
        int i = phase.ordinal();
        double frac = (double) (pts - PHASE_START[i]) / Math.max(1, PHASE_START[i + 1] - PHASE_START[i]);
        String stage = frac < 0.34 ? "начало фазы" : frac < 0.67 ? "середина фазы" : "конец фазы, ты почти готов к следующей";
        sys.append("ФАЗА ").append(i + 1).append(" из 6 — «").append(profile.title).append("» (").append(stage).append(").\n");
        sys.append(profile.theme).append("\n");
        sys.append("Речь: ").append(profile.speech).append("\n");
        sys.append("Типичные эмоции сейчас: ").append(profile.emotions).append(".\n");
        sys.append("Флирт: ").append(profile.flirt)
            .append(" Флирт всегда романтичный и игривый: без пошлости, сексуальных намёков и описаний тела; если игрок переходит к пошлому — смутись и мягко уведи разговор.\n");
        Personality pers = mind.personality();
        sys.append("Характер сейчас: ").append(pers.describe()).append(".\n");
        double reveal = (pers.get(Personality.Trait.OPENNESS) + pers.get(Personality.Trait.MEMORY_RECOVERY)) / 2.0;
        sys.append("О своём прошлом: ").append(
            reveal < 25 ? "почти ничего не рассказывай, только смутные намёки"
                : reveal < 50 ? "делись обрывками воспоминаний, если спросят или к месту"
                : "можешь рассказывать о прошлом связно, если об этом заходит речь"
        ).append(".\n\n");

        sys.append("СОБЕСЕДНИК: игрок ").append(playerName(knocker, player)).append(". ").append(genderRule(player)).append(" Обращайся на «ты».\n");
        sys.append("ЯЗЫК: отвечай на ").append(lang.promptName).append(" языке (игрок пишет на нём).").append('\n');
        if (lang == Lang.UK) {
            sys.append("Пиши живою українською мовою, без русизмів.\n");
        }
        sys.append('\n').append(RULES).append("\n\n").append(MINECRAFT).append("\n\n");

        sys.append("ДЕЙСТВИЯ (поле action):\n");
        JsonArray allowed = new JsonArray();
        for (AiAction a : AiAction.values()) {
            if (a.minPhase <= i) {
                allowed.add(a.id);
                sys.append("- ").append(a.id).append(": ").append(a.description).append('\n');
            }
        }
        sys.append("ЖЕСТЫ (поле gesture): none, nod_yes, nod_no, laugh, shy, head_tilt, stare — только когда к месту.\n\n");

        sys.append("ПАМЯТЬ (это правда, используй к месту, не перечисляй всё сразу; «она» в старых записях — это игрок):\n");
        appendMemory(sys, knocker, player, mind);
        sys.append('\n');

        sys.append("СЕЙЧАС:\n");
        for (String line : WorldSnapshot.capture(knocker, player)) {
            sys.append("- ").append(line).append('\n');
        }
        sys.append("- Настроение: ").append(moodLine(knocker.getMood())).append("; ").append(mind.emotions().describe()).append('\n');
        for (String line : mind.contextLines(knocker.tickCounter)) {
            sys.append("- ").append(line).append('\n');
        }

        sys.append("""

            ФОРМАТ ОТВЕТА — только JSON-объект:
            {"understood": "коротко, что имел в виду игрок", "emotion": "одна из: %s", "say": "твоя реплика в чат", "action": "одно из списка ДЕЙСТВИЯ", "target": "цель действия или пустая строка", "gesture": "жест или none", "remember": "новый важный факт об игроке, который он прямо сказал, иначе пустая строка"}
            """.formatted(String.join(", ", Emotion.ids())));

        JsonArray messages = new JsonArray();
        messages.add(msg("system", sys.toString()));

        List<String> recentOwn = new java.util.ArrayList<>();
        int historyLimit = KnockerConfig.aiNumCtx >= 8192 ? 14 : 8;
        for (String[] h : KnockerMemoryStore.recent(player.getUuid(), historyLimit)) {
            if ("assistant".equals(h[0])) {
                String said = h[1] == null ? "" : h[1];
                if (said.startsWith("(")) {
                    continue;
                }
                recentOwn.add(said);
                JsonObject past = new JsonObject();
                past.addProperty("say", said);
                messages.add(msg("assistant", past.toString()));
            } else {
                messages.add(msg("user", h[1]));
            }
        }

        if (mode == Mode.CHAT) {
            messages.add(msg("user", playerMessage));
        } else {
            messages.add(msg("user", "[Это не сообщение игрока, а момент тишины. Игрок давно ничего не писал.] "
                + "Если тебе есть что сказать по своей воле — короткое наблюдение о том, что ты видишь, вспомнил или чувствуешь, — скажи. "
                + "Не повторяй прошлые темы. Если сказать нечего — оставь say пустым."
                + (i == 2 || i == 3 ? " Иногда (не каждый раз) это может быть тёплый комплимент или лёгкий флирт." : "")));
        }
        messages.add(msg("system", "Напоминание: ответ — один JSON-объект, say на " + lang.promptName + " языке, в стиле фазы «" + profile.title + "»."));

        int chars = 0;
        for (var m : messages) {
            chars += m.getAsJsonObject().get("content").getAsString().length();
        }
        double temp = KnockerConfig.aiTemperature * profile.temperatureScale;
        return new Request(messages, schema(allowed), temp, chars, recentOwn);
    }

    private static void appendMemory(StringBuilder sys, KnockerEntity knocker, PlayerEntity player, KnockerMind mind) {
        Map<String, String> facts = KnockerMemoryStore.facts(player.getUuid());
        if (facts.containsKey("his_name")) {
            sys.append("- Игрок зовёт ТЕБЯ «").append(facts.get("his_name")).append("». Это твоё прозвище, не имя игрока.\n");
        }
        KnockerBrain brain = knocker.getChat().getBrain();
        if (!brain.getLikes().isEmpty()) {
            sys.append("- Игрок любит: ").append(String.join(", ", brain.getLikes())).append('\n');
        }
        if (facts.containsKey("others")) {
            sys.append("- Игрок упоминал других людей: ").append(facts.get("others")).append('\n');
        }
        int nights = knocker.getObserver().getNightsSlept();
        if (nights > 0) {
            sys.append("- Игрок ночевал здесь ").append(nights).append(" раз.\n");
        }
        sys.append("- Лично ты бывал: ").append(mind.visitedDimensions()).append(".\n");
        List<String> places = mind.places().describe(
            WorldSnapshot.dimensionName(player.getWorld().getRegistryKey()), player.getBlockPos(), 6
        );
        if (!places.isEmpty()) {
            sys.append("Знакомые места:\n");
            for (String p : places) {
                sys.append("- ").append(p).append('\n');
            }
        }
        List<String> bio = mind.autobiography();
        if (!bio.isEmpty()) {
            sys.append("Твоя собственная история:\n");
            for (String b : bio.subList(Math.max(0, bio.size() - 8), bio.size())) {
                sys.append("- ").append(b).append('\n');
            }
        }
        List<String> events = knocker.getEvents();
        for (String e : events.subList(Math.max(0, events.size() - 8), events.size())) {
            sys.append("- ").append(e).append('\n');
        }
        List<String> diary = KnockerMemoryStore.diary(player.getUuid());
        if (!diary.isEmpty()) {
            sys.append("Дневник (давние разговоры, новое внизу):\n");
            for (String f : diary.subList(Math.max(0, diary.size() - 15), diary.size())) {
                sys.append("- ").append(f).append('\n');
            }
        }
        if (events.isEmpty() && diary.isEmpty()) {
            sys.append("- Вы почти не знакомы: общих воспоминаний пока нет, не выдумывай их.\n");
        }
    }

    private static String playerName(KnockerEntity knocker, PlayerEntity player) {
        String n = knocker.getChat().getBrain().getPlayerName();
        return n != null ? n : player.getName().getString();
    }

    private static String genderRule(PlayerEntity player) {
        return switch (KnockerGender.get(player.getUuid())) {
            case FEMALE -> "Это девушка — говори с ней в женском роде.";
            case MALE -> "Это парень — говори с ним в мужском роде.";
            default -> "Пол игрока неизвестен — избегай родовых окончаний («ты здесь», а не «ты пришёл/пришла»).";
        };
    }

    private static String moodLine(KnockerMood mood) {
        if (mood.isSulking()) {
            return "ты обижен на игрока и отвечаешь коротко и холодно, пока он не извинится";
        }
        String line = mood.aiLine();
        if (line.isEmpty()) {
            return "спокойное";
        }
        return line.replace("Настроение сейчас: ", "").replace("она говорила о других", "игрок говорил о других").replace("с ней", "с игроком").replace("на неё", "на игрока");
    }

    private static JsonObject msg(String role, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", content);
        return m;
    }

    private static JsonObject schema(JsonArray allowedActions) {
        JsonObject props = new JsonObject();
        props.add("understood", type("string"));
        props.add("emotion", enumOf(Emotion.ids()));
        props.add("say", type("string"));
        JsonObject action = new JsonObject();
        action.addProperty("type", "string");
        action.add("enum", allowedActions);
        props.add("action", action);
        props.add("target", type("string"));
        props.add("gesture", enumOf(Gesture.ids()));
        props.add("remember", type("string"));
        JsonObject s = new JsonObject();
        s.addProperty("type", "object");
        s.add("properties", props);
        JsonArray req = new JsonArray();
        for (String k : new String[]{"understood", "emotion", "say", "action", "target", "gesture", "remember"}) {
            req.add(k);
        }
        s.add("required", req);
        return s;
    }

    private static JsonObject type(String t) {
        JsonObject o = new JsonObject();
        o.addProperty("type", t);
        return o;
    }

    private static JsonObject enumOf(String[] values) {
        JsonObject o = type("string");
        JsonArray a = new JsonArray();
        for (String v : values) {
            a.add(v);
        }
        o.add("enum", a);
        return o;
    }
}
