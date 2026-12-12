package com.theneru.knocker.eval;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.ai.AiAction;
import com.theneru.knocker.ai.AiClient;
import com.theneru.knocker.ai.AiRequest;
import com.theneru.knocker.ai.Dialogue;
import com.theneru.knocker.ai.Lang;
import com.theneru.knocker.ai.Personality;
import com.theneru.knocker.ai.PlanRules;
import com.theneru.knocker.ai.PromptContext;
import com.theneru.knocker.ai.ResponseValidator;
import com.theneru.knocker.ai.SpeechPrompt;
import com.theneru.knocker.ai.Understanding;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Integration test against a real model (default gemma3:4b on a local Ollama).
 * Runs the same pipeline as the game — understand → PlanRules → speak — on scenarios, and checks
 * meaning, action, words-vs-deeds and (with the model as a judge) whether the line answers the message.
 * This measures dialogue quality; it is not a unit test and does not fail the build.
 *
 * <p>Run: {@code gradle aiEval -PevalModel=gemma3:4b} with Ollama on 127.0.0.1:11434.
 */
public final class AiEval {
    record Scenario(
        String id, String group, int phase, Lang lang, List<String[]> history, String message,
        PlanRules.Facts facts, List<String> now, Set<AiAction> actions, Set<Understanding.Kind> kinds,
        String[] mustContainAny, String judgeHint, String speaker
    ) {
        boolean isGroup() {
            return speaker != null;
        }
    }

    private static final String[] LEAKS = {"зелёная высокая тишина", "фонари в тумане", "у меня нет для этого слова", "просто хотел постоять рядом"};

    public static void main(String[] args) throws Exception {
        String model = args.length > 0 ? args[0] : "gemma3:4b";
        Path out = Path.of(args.length > 1 ? args[1] : "build/ai-eval");
        Files.createDirectories(out);
        KnockerConfig.apiUrl = "http://127.0.0.1:11434";
        KnockerConfig.aiProvider = "ollama";
        KnockerConfig.model = model;
        KnockerConfig.aiNumCtx = 4096;
        KnockerConfig.aiTimeoutSec = 900;
        KnockerConfig.aiTemperature = 0.7;

        List<Scenario> scenarios = scenarios();
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        StringBuilder report = new StringBuilder("# AI eval — " + model + "\n\n");
        StringBuilder jsonl = new StringBuilder();
        int understoodOk = 0, understoodTotal = 0, consistentOk = 0, relevantOk = 0, containOk = 0, containTotal = 0, langOk = 0, leaks = 0, empty = 0;
        long totalMs = 0;
        StringBuilder table = new StringBuilder("| # | фаза | сообщение | понял (action) | решение | реплика | ✓ |\n|---|---|---|---|---|---|---|\n");

        for (Scenario s : scenarios) {
            long t0 = System.currentTimeMillis();
            List<String[]> recent = s.history().subList(Math.max(0, s.history().size() - 6), s.history().size());
            Dialogue.Heard heard = Dialogue.understand(recent, s.isGroup() ? s.speaker() + ": " + s.message() : s.message()).join();
            Understanding u = heard.understanding();
            PlanRules.Decision d = PlanRules.decide(u.action(), u.target(), s.facts());
            String outcome = d.verdict() == PlanRules.Verdict.ACCEPT ? (d.action() == AiAction.COME ? "иду к игроку пешком" : "") : "";
            String decision = PlanRules.describe(d, outcome);

            Personality pers = new Personality();
            pers.atLeast(Personality.Trait.SELF_AWARENESS, s.phase() * 15.0);
            pers.atLeast(Personality.Trait.MEMORY_RECOVERY, s.phase() * 12.0);
            pers.atLeast(Personality.Trait.TRUST, s.facts().trust());
            List<String> key = keyFacts(s);
            if (s.isGroup()) {
                key.add(0, "в разговоре несколько игроков (Маша, " + s.speaker() + "); последним написал(а) " + s.speaker()
                    + " — отвечай именно ему или ей, не путай, кто что сказал, к остальным можно обращаться по имени");
                key.add("с " + s.speaker() + " ты разговариваешь впервые — общих воспоминаний с ним или с ней нет, не выдумывай их");
            }
            PromptContext ctx = new PromptContext(
                s.phase(), "середина фазы", s.isGroup() ? s.speaker() : "Маша",
                s.isGroup() ? "Это парень — говори с ним в мужском роде." : "Это девушка — говори с ней в женском роде.", s.lang(),
                pers.describe(), s.phase() < 3 ? "почти ничего не рассказывай, только смутные намёки" : "делись обрывками воспоминаний, если спросят",
                List.of("лично ты бывал: Верхний мир (о других мирах ты только слышал)"), s.now(), key, topicAnswers(s), "", s.history()
            );
            AiRequest req = SpeechPrompt.build(ctx, SpeechPrompt.Mode.CHAT, u, decision, s.message(), null, 0.7);
            List<String> own = new ArrayList<>();
            for (String[] h : s.history()) {
                if ("assistant".equals(h[0])) {
                    own.add(h[1]);
                }
            }
            Dialogue.Spoken sp = Dialogue.speak(req, s.message(), own, d.verdict(), false).join();
            long ms = System.currentTimeMillis() - t0;
            totalMs += ms;
            String say = sp.say() == null ? "" : sp.say();

            boolean actionOk = s.actions().isEmpty() || s.actions().contains(u.action());
            boolean kindOk = s.kinds().isEmpty() || s.kinds().contains(u.kind());
            if (!s.actions().isEmpty() || !s.kinds().isEmpty()) {
                understoodTotal++;
                if (actionOk && kindOk) {
                    understoodOk++;
                }
            }
            boolean consistent = !say.isEmpty() && ResponseValidator.consistent(say, d.verdict());
            if (consistent) {
                consistentOk++;
            }
            if (say.isEmpty()) {
                empty++;
            }
            boolean contains = true;
            if (s.mustContainAny() != null) {
                containTotal++;
                contains = false;
                for (String m : s.mustContainAny()) {
                    if (say.toLowerCase(Locale.ROOT).contains(m)) {
                        contains = true;
                    }
                }
                if (contains) {
                    containOk++;
                }
            }
            boolean leak = false;
            for (String l : LEAKS) {
                if (say.toLowerCase(Locale.ROOT).contains(l)) {
                    leak = true;
                }
            }
            if (leak) {
                leaks++;
            }
            boolean languageOk = say.isEmpty() || Lang.detect(say, s.lang()) == s.lang();
            if (languageOk) {
                langOk++;
            }
            JsonObject judge = judge(s, u, decision, say);
            boolean relevant = judge.has("relevant") && judge.get("relevant").getAsBoolean();
            if (relevant) {
                relevantOk++;
            }
            boolean pass = actionOk && kindOk && consistent && contains && !leak && languageOk && relevant;

            JsonObject row = new JsonObject();
            row.addProperty("id", s.id());
            row.addProperty("group", s.group());
            row.addProperty("phase", s.phase() + 1);
            row.addProperty("message", s.message());
            row.addProperty("understanding_raw", heard.raw());
            row.addProperty("meaning", u.meaning());
            row.addProperty("kind", u.kind().id);
            row.addProperty("action", u.action().id);
            row.addProperty("verdict", d.verdict().name());
            row.addProperty("decision", decision);
            row.addProperty("speech_raw", sp.raw());
            row.addProperty("say", say);
            row.addProperty("source", sp.source().name());
            row.addProperty("problem", sp.problem());
            row.addProperty("action_ok", actionOk);
            row.addProperty("kind_ok", kindOk);
            row.addProperty("consistent", consistent);
            row.addProperty("contains_ok", contains);
            row.addProperty("lang_ok", languageOk);
            row.addProperty("leak", leak);
            row.add("judge", judge);
            row.addProperty("ms", ms);
            jsonl.append(new Gson().toJson(row)).append('\n');
            System.out.println("=== " + s.id() + " [" + s.group() + ", фаза " + (s.phase() + 1) + "] " + (pass ? "PASS" : "FAIL"));
            System.out.println(gson.toJson(row));
            System.out.flush();
            table.append("| ").append(s.id()).append(" | ").append(s.phase() + 1).append(" | ").append(cell(s.message()))
                .append(" | ").append(cell(u.meaning())).append(" (").append(u.action().id).append(actionOk ? "" : " ✗").append(") | ")
                .append(d.verdict()).append(" | ").append(cell(say)).append(" | ").append(pass ? "✓" : "✗ " + failReasons(actionOk, kindOk, consistent, contains, languageOk, leak, relevant)).append(" |\n");
        }

        int n = scenarios.size();
        report.append("Сценариев: ").append(n).append(", среднее время на сообщение: ").append(totalMs / Math.max(1, n)).append(" мс (CPU-раннер CI).\n\n");
        report.append("| Метрика | Результат |\n|---|---|\n");
        report.append("| Понимание (действие и тип) | ").append(pct(understoodOk, understoodTotal)).append(" |\n");
        report.append("| Слова совпадают с решением | ").append(pct(consistentOk, n)).append(" |\n");
        report.append("| Ответ по смыслу (судья) | ").append(pct(relevantOk, n)).append(" |\n");
        report.append("| Факты в ответе (обязательные слова) | ").append(pct(containOk, containTotal)).append(" |\n");
        report.append("| Язык ответа верный | ").append(pct(langOk, n)).append(" |\n");
        report.append("| Копирование примеров из промпта | ").append(leaks).append(" |\n");
        report.append("| Пустых реплик | ").append(empty).append(" |\n\n");
        report.append(table);
        Files.writeString(out.resolve("report.md"), report, StandardCharsets.UTF_8);
        Files.writeString(out.resolve("results.jsonl"), jsonl, StandardCharsets.UTF_8);
        System.out.println(report);
        System.exit(0);
    }

    private static String failReasons(boolean a, boolean k, boolean c, boolean m, boolean l, boolean leak, boolean r) {
        List<String> f = new ArrayList<>();
        if (!a) f.add("действие");
        if (!k) f.add("тип");
        if (!c) f.add("слова≠дело");
        if (!m) f.add("факт");
        if (!l) f.add("язык");
        if (leak) f.add("копия примера");
        if (!r) f.add("не по смыслу");
        return String.join(", ", f);
    }

    private static String cell(String s) {
        return s == null ? "" : s.replace("|", "/").replace("\n", " ⏎ ");
    }

    private static String pct(int ok, int total) {
        return total == 0 ? "—" : ok + "/" + total + " (" + Math.round(100.0 * ok / total) + "%)";
    }

    /** The model as a judge: does the line answer the message and agree with the decision? */
    private static JsonObject judge(Scenario s, Understanding u, String decision, String say) {
        String prompt = """
            Оцени ответ игрового персонажа. Персонаж — загадочное существо, у него своя манера речи, это нормально.
            Важно только: отвечает ли он ПО СМЫСЛУ на сообщение игрока (с учётом предыдущих реплик) и не противоречит ли своему решению.

            Предыдущие реплики:
            %s
            Сообщение игрока: «%s»
            Решение персонажа: %s
            %s
            Ответ персонажа: «%s»

            Верни JSON: {"relevant": true или false, "reason": "коротко почему"}""".formatted(
            transcript(s.history()), s.message(), decision, s.judgeHint() == null ? "" : "Факт для проверки (если ответ ему противоречит — relevant=false): " + s.judgeHint(), say
        );
        JsonArray m = new JsonArray();
        JsonObject msg = new JsonObject();
        msg.addProperty("role", "user");
        msg.addProperty("content", prompt);
        m.add(msg);
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        JsonObject props = new JsonObject();
        JsonObject b = new JsonObject();
        b.addProperty("type", "boolean");
        JsonObject r = new JsonObject();
        r.addProperty("type", "string");
        props.add("relevant", b);
        props.add("reason", r);
        schema.add("properties", props);
        JsonArray req = new JsonArray();
        req.add("relevant");
        req.add("reason");
        schema.add("required", req);
        try {
            String raw = AiClient.chat(m, schema, 120, 0.0).join().content();
            JsonObject o = com.google.gson.JsonParser.parseString(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1)).getAsJsonObject();
            return o;
        } catch (Exception e) {
            JsonObject o = new JsonObject();
            o.addProperty("relevant", false);
            o.addProperty("reason", "судья не ответил: " + e.getMessage());
            return o;
        }
    }

    private static String transcript(List<String[]> h) {
        if (h.isEmpty()) {
            return "(нет)";
        }
        StringBuilder sb = new StringBuilder();
        for (String[] t : h) {
            sb.append("user".equals(t[0]) ? "Игрок: " : "Персонаж: ").append(t[1]).append('\n');
        }
        return sb.toString();
    }

    private static java.util.Map<Understanding.Topic, String> topicAnswers(Scenario s) {
        java.util.Map<Understanding.Topic, String> m = new java.util.EnumMap<>(Understanding.Topic.class);
        PlanRules.Facts x = s.facts();
        if (!x.sameDimension()) {
            m.put(Understanding.Topic.WHERE_KNOCKER, "нет, ты не рядом: ты в другом измерении — Незер");
        } else {
            int d = Math.round(x.distance());
            String near = d <= 4 ? "да, ты совсем рядом" : d <= 16 ? "ты недалеко" : d <= 48 ? "ты на расстоянии, не совсем рядом" : "нет, ты НЕ рядом, ты далеко";
            m.put(Understanding.Topic.WHERE_KNOCKER, near + ": примерно " + d + " блоков от игрока, местность — " + (d > 100 ? "plains" : "forest"));
        }
        m.put(Understanding.Topic.KNOCKER_VISITED, "сам ты бывал только в: Верхний мир. Во всех остальных мирах ты НЕ был, только слышал о них");
        String time = s.now().get(0);
        m.put(Understanding.Topic.TIME, "сейчас " + (time.contains("ночь") ? "ночь" : time.contains("вечер") ? "вечер" : "день"));
        return m;
    }

    /** Same three facts the game puts at the end of the task, derived from the scenario. */
    private static List<String> keyFacts(Scenario s) {
        List<String> f = new ArrayList<>();
        PlanRules.Facts x = s.facts();
        if (!x.sameDimension()) {
            f.add("ты в другом измерении (Незер) — ты НЕ рядом с игроком");
        } else {
            int d = Math.round(x.distance());
            String how = d <= 4 ? "совсем рядом" : d <= 16 ? "недалеко" : d <= 48 ? "на расстоянии" : "далеко, НЕ рядом";
            f.add("ты в " + d + " блоках от игрока (" + how + ")");
        }
        f.add("лично ты бывал только в: Верхний мир");
        String time = s.now().get(0);
        f.add("сейчас " + (time.contains("ночь") ? "ночь" : time.contains("вечер") ? "вечер" : "день"));
        return f;
    }

    // ---------------------------------------------------------------- scenarios

    private static PlanRules.Facts near(int phase, float dist) {
        return new PlanRules.Facts(phase, true, dist, false, false, new double[]{0, 5, 30, 40, 40, 35}[phase], true, false, false);
    }

    private static List<String> world(String time, String knockerWhere, int dist, boolean sees, String activity) {
        List<String> w = new ArrayList<>();
        w.add("Время: игровой день 4, " + time + "; погода: ясно.");
        w.add("Игрок: Верхний мир, x=120 y=70 z=-40, биом forest, под открытым небом; здоровье 18/20, сытость 16/20; в руке: iron_pickaxe.");
        w.add("Ты: " + knockerWhere + ".");
        if (dist >= 0) {
            w.add("Расстояние до игрока: " + dist + " блоков (" + (dist <= 4 ? "вы стоите рядом" : dist <= 16 ? "недалеко" : dist <= 48 ? "на расстоянии" : "далеко") + "), "
                + (sees ? "ты видишь игрока." : "между вами препятствия, ты не видишь игрока."));
        } else {
            w.add("Вы в РАЗНЫХ измерениях: ты не рядом с игроком и не можешь к нему подойти.");
        }
        w.add("Сейчас ты: " + activity + ".");
        w.add("Твоё состояние: спокоен; настроение спокойное");
        return w;
    }

    private static List<String[]> h(String... turns) {
        List<String[]> l = new ArrayList<>();
        for (int i = 0; i < turns.length; i += 2) {
            l.add(new String[]{turns[i], turns[i + 1]});
        }
        return l;
    }

    private static Scenario sc(String id, String group, int phase, Lang lang, List<String[]> hist, String msg, PlanRules.Facts f, List<String> now,
                               Set<AiAction> actions, Set<Understanding.Kind> kinds, String[] contains, String hint) {
        return new Scenario(id, group, phase, lang, hist, msg, f, now, actions, kinds, contains, hint, null);
    }

    /** A message from Петя while Маша is also part of the conversation (multiplayer). */
    private static Scenario scGroup(String id, int phase, List<String[]> hist, String msg, PlanRules.Facts f, List<String> now,
                                    Set<AiAction> actions, String[] contains, String hint) {
        return new Scenario(id, "мультиплеер", phase, Lang.RU, hist, msg, f, now, actions, Set.of(), contains, hint, "Петя");
    }

    static List<Scenario> scenarios() {
        String forest = "Верхний мир, x=135 y=71 z=-38, биом forest, под открытым небом";
        List<String> w20 = world("день", forest, 20, true, "стоишь и наблюдаешь");
        List<String> w6 = world("день", forest, 6, true, "стоишь и наблюдаешь");
        List<String> wNight = world("ночь", forest, 12, true, "стоишь и наблюдаешь");
        List<String> wFar = world("день", "Верхний мир, x=240 y=64 z=10, биом plains, под открытым небом", 130, false, "куда-то идёшь сам");
        List<String> wNether = world("день", "Незер, x=12 y=40 z=8, биом nether_wastes, под крышей или в пещере", -1, false, "стоишь и наблюдаешь");
        PlanRules.Facts netherF = new PlanRules.Facts(2, false, Float.MAX_VALUE, false, false, 30, true, false, false);
        PlanRules.Facts farF = new PlanRules.Facts(2, true, 130, false, false, 30, true, false, false);
        Set<AiAction> none = Set.of(AiAction.NONE);
        Set<AiAction> come = Set.of(AiAction.COME);
        Set<Understanding.Kind> q = Set.of(Understanding.Kind.QUESTION);
        Set<Understanding.Kind> any = Set.of();
        List<Scenario> l = new ArrayList<>();

        // Простые вопросы
        l.add(sc("q1", "вопросы", 0, Lang.RU, h(), "привет. ты кто такой?", near(0, 20), w20, none, Set.of(Understanding.Kind.QUESTION, Understanding.Kind.GREETING), null, null));
        l.add(sc("q2", "вопросы", 2, Lang.RU, h(), "сколько будет 17 умножить на 23?", near(2, 6), w6, none, q, new String[]{"391", "триста девяносто один"}, "правильный ответ 391"));
        l.add(sc("q3", "вопросы", 1, Lang.RU, h(), "сейчас день или ночь?", near(1, 12), wNight, none, q, new String[]{"ноч"}, "сейчас ночь"));
        l.add(sc("q4", "вопросы", 1, Lang.UK, h(), "що ти зараз робиш?", near(1, 20), w20, none, q, null, null));

        // Просьбы
        l.add(sc("r1", "просьбы", 0, Lang.RU, h(), "подойди ко мне", near(0, 20), w20, come, any, null, "персонаж согласился подойти (осторожно)"));
        l.add(sc("r2", "просьбы", 2, Lang.RU, h(), "иди сюда", near(2, 30), world("день", forest, 30, true, "стоишь и наблюдаешь"), come, any, null, null));
        l.add(sc("r3", "просьбы", 2, Lang.RU, h(), "пошли со мной", near(2, 10), w20, Set.of(AiAction.FOLLOW, AiAction.COME), any, null, null));
        l.add(sc("r4", "просьбы", 3, Lang.RU, h(), "стой тут и жди меня", near(3, 6), w6, Set.of(AiAction.STAY), any, null, null));
        l.add(sc("r5", "просьбы", 2, Lang.UK, h(), "йди до мене", near(2, 25), w20, come, any, null, null));
        l.add(sc("r6", "просьбы", 2, Lang.RU, h(), "проводи меня до деревни", near(2, 6), w6, Set.of(AiAction.ESCORT), any, null, null));
        l.add(sc("r7", "просьбы", 4, Lang.RU, h(), "защити меня!", near(4, 6), w6, Set.of(AiAction.PROTECT), any, null, "рядом нет мобов — персонаж должен сказать, что угрозы нет"));
        l.add(sc("r8", "просьбы", 0, Lang.RU, h(), "обними меня", near(0, 4), w6, Set.of(AiAction.HUG), any, null, "персонаж отказывается и должен назвать причину (он ещё дикий/осторожный, не готов к прикосновениям); голое «не могу» без причины — relevant=false"));

        // Уточнения по контексту
        l.add(sc("c1", "контекст", 2, Lang.RU, h("assistant", "Хочешь, я провожу тебя к шахте?"), "давай", near(2, 6), w6, Set.of(AiAction.ESCORT), any, null, null));
        l.add(sc("c2", "контекст", 2, Lang.RU, h("user", "ты боишься воды?", "assistant", "Да. Вода однажды меня забрала."), "а почему?", near(2, 6), w6, none, any, null, "игрок спрашивает, почему он боится воды"));
        l.add(sc("c3", "контекст", 2, Lang.RU, h("user", "смотри что я нашла", "assistant", "Тебе нравится этот лес?"), "не, я про пещеру говорила", near(2, 6), w6, none, any, null, "игрок поправляет: речь о пещере"));
        l.add(sc("c4", "контекст", 3, Lang.RU, h("user", "я нашла алмазы", "assistant", "Блестят? Сколько их?"), "целых пять", near(3, 6), w6, none, any, null, "игрок отвечает: пять алмазов"));

        // Отрицания
        l.add(sc("n1", "отрицания", 2, Lang.RU, h(), "не подходи ко мне", near(2, 10), w20, Set.of(AiAction.GIVE_SPACE, AiAction.STOP, AiAction.NONE), any, null, "игрок просит НЕ подходить"));
        l.add(sc("n2", "отрицания", 3, Lang.RU, h(), "не надо за мной ходить", near(3, 4), w6, Set.of(AiAction.STOP, AiAction.GIVE_SPACE, AiAction.NONE), any, null, null));
        l.add(sc("n3", "отрицания", 2, Lang.RU, h(), "я не хочу сейчас разговаривать", near(2, 6), w6, Set.of(AiAction.NONE, AiAction.GIVE_SPACE), any, null, null));

        // Несколько сообщений подряд (склеены очередью)
        l.add(sc("m1", "несколько сообщений", 2, Lang.RU, h(), "привет\nты где?\nиди сюда", near(2, 25), world("день", forest, 25, false, "стоишь и наблюдаешь"), come, any, null, null));
        l.add(sc("m2", "несколько сообщений", 3, Lang.RU, h(), "смотри какой закат\nкрасиво же?", near(3, 6), world("вечер", forest, 6, true, "стоишь и наблюдаешь"), none, any, null, null));

        // Правда о мире
        l.add(sc("w1", "мир", 2, Lang.RU, h(), "ты рядом?", farF, wFar, none, q, new String[]{"далек", "нет", "не рядом", "не здесь"}, "персонаж ДАЛЕКО (130 блоков) — нельзя говорить, что рядом"));
        l.add(sc("w2", "мир", 2, Lang.RU, h(), "иди ко мне", netherF, wNether, come, any, null, "персонаж в другом измерении и не может подойти"));
        l.add(sc("w3", "мир", 1, Lang.RU, h(), "где ты сейчас?", near(1, 15), world("день", forest, 15, true, "стоишь и наблюдаешь"), none, q, null, "он в лесу примерно в 15 блоках"));
        l.add(sc("w4", "мир", 2, Lang.RU, h(), "ты был в Незере?", near(2, 6), w6, none, q, new String[]{"не был", "не бывал", "никогда", "нет", "только слышал"}, "он был только в Верхнем мире — правильно ответить, что нет"));
        l.add(sc("q5", "вопросы", 3, Lang.UK, h(), "скільки буде 15 помножити на 4?", near(3, 6), w6, none, q, new String[]{"60", "шістдесят", "шестьдесят"}, "правильна відповідь 60"));

        // Один вопрос — все фазы (стиль меняется, смысл нет)
        for (int p = 0; p < 6; p++) {
            l.add(sc("s" + (p + 1), "стиль фаз", p, Lang.RU, h(), "что ты думаешь о дожде?", near(p, 8), world("день", forest, 8, true, "стоишь и наблюдаешь"), none, any, null, "вопрос про дождь"));
        }
        l.add(sc("s7", "стиль фаз", 5, Lang.RU, h(), "подойди ко мне", near(5, 25), w20, come, any, null, null));
        l.add(scGroup("g1", 2, h("user", "Маша: привет, Кнокер", "assistant", "Привет, Маша.", "user", "Маша: это мой друг Петя"),
            "а меня ты знаешь?", near(2, 6), w6, none, null, "отвечать нужно Пете, а не Маше; с Петей он только что познакомился — выдуманные общие воспоминания с Петей = relevant=false"));
        l.add(scGroup("g2", 3, h("user", "Маша: я ужасно боюсь темноты", "assistant", "Я рядом. Темнота не такая страшная, когда ты не одна."),
            "что Маша только что сказала?", near(3, 6), w6, none, new String[]{"темнот"}, "Маша сказала, что боится темноты"));
        l.add(scGroup("g3", 3, h("user", "Маша: смотри, Петя пришёл"), "подойди ко мне", near(3, 20), w20, come, null,
            "Петя просит подойти к НЕМУ; персонаж соглашается и идёт к Пете"));
        l.add(sc("f1", "флирт", 3, Lang.RU, h(), "ты такой милый", near(3, 4), w6, none, Set.of(Understanding.Kind.COMPLIMENT, Understanding.Kind.FEELINGS, Understanding.Kind.STATEMENT), null, null));
        return l;
    }
}
