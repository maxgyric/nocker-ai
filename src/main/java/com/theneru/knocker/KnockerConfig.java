package com.theneru.knocker;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Random;
import net.fabricmc.loader.api.FabricLoader;

public final class KnockerConfig {
    public static String apiKey = "";
    public static String apiUrl = "http://127.0.0.1:11434/v1/chat/completions";
    public static String model = "gemma3:4b";
    public static String aiMode = "auto";
    public static String playerGender = "auto";
    public static String chatStyle = "human";
    public static String aiSetup = "ask";
    public static boolean debug = false;
    public static boolean atmosphere = true;
    public static String welcome = "";
    public static String aiDevice = "gpu";
    public static double randomPhraseMin = 3.0;
    public static double randomPhraseMax = 6.0;
    public static double thoughtsCooldown = 3.0;
    public static double intrusiveMin = 8.0;
    public static double intrusiveMax = 15.0;
    public static double bedDelay = 2.0;
    public static double foodPresent = 10.0;
    public static double diamondMin = 30.0;
    public static double diamondMax = 60.0;
    public static double tripMin = 10.0;
    public static double tripMax = 30.0;
    public static double steal = 5.0;
    public static double doorKnock = 5.0;
    public static double paranoiaSilence = 2.0;
    public static double endingRetry = 60.0;
    public static double peekMin = 5.0;
    public static double peekMax = 10.0;
    public static double torch = 1.5;
    public static double fakeMin = 10.0;
    public static double fakeMax = 20.0;
    public static double windowKnock = 8.0;
    public static double questionMin = 4.0;
    public static double questionMax = 8.0;
    public static boolean voiceEnabled = true;
    public static int voiceRadius = 32;
    public static String aiProvider = "auto";
    public static int aiNumCtx = 8192;
    public static int aiMaxTokens = 320;
    public static double aiTemperature = 0.7;
    public static int aiTimeoutSec = 45;
    public static String replyLanguage = "auto";
    public static boolean aiInitiative = true;
    public static boolean aiExternalConsent = false;
    public static boolean aiLog = true;
    public static boolean behaviorGather = true;
    /** all = Knocker talks to every player near him; chosen = 1.0.0 behaviour, one chosen player, others are strangers. */
    public static String multiplayerMode = "all";
    private static final String AI_V2_TEMPLATE = "\n# ===== ИИ 2.0 =====\n# Модель меняется строкой model= выше (любая модель из `ollama list`, например gemma3:4b или qwen2.5:7b).\n# ai_provider: auto = определить по адресу, ollama = родной API Ollama, openai = OpenAI-совместимый API\nai_provider=auto\n# размер контекста в токенах (больше = лучше память разговора, но больше видеопамяти)\nai_num_ctx=8192\n# максимум токенов в ответе модели (ответ в JSON, поэтому с запасом)\nai_max_tokens=320\n# 0.0 = предсказуемо, 1.0 = разнообразно\nai_temperature=0.7\n# сколько секунд ждать ответа\nai_timeout=45\n# язык ответов: auto = как пишет игрок, ru, uk\nreply_language=auto\n# true = в тишине Кнокер сам иногда что-то говорит, и эти реплики тоже пишет нейросеть\nai_initiative=true\n# Внешний API (не localhost): история чата уйдёт на чужой сервер только при ai_external_consent=true\nai_external_consent=false\n";
    public static boolean voiceShowText = true;
    private static final String VOICE_TEMPLATE = "#\n# ===== ГОЛОС (нужен мод Simple Voice Chat) =====\n# распознавание речи: модель Vosk распакуй в папку config/aiknocker_vosk\nvoice_enabled=true\n# с какого расстояния он слышит тебя (блоков)\nvoice_radius=32\n# показывать в чате серым, что он расслышал\nvoice_show_text=true\n";
    private static final String FILE_NAME = "aiknocker.properties";
    private static final String TEMPLATE = "# AI Knocker — настройки\n# Мод от команды VesperLorn · новости и баги: https://t.me/vesperlorngame\n#\n# ===== ИИ =====\n# ИИ ставится САМ: при первом входе в мир мод спросит «Установить ИИ?» — жми кнопку.\n# Всё скачается в .minecraft/aiknocker (в систему ничего не ставится). Удалить — удалить эту папку.\n# Если Ollama у тебя уже стоит — мод найдёт её сам.\n# ai_setup: ask = спросить, done = готово, declined = без ИИ (вернуть: /knockerai install)\nai_setup=ask\n# ai_mode: offline = Кнокер отвечает только своими фразами, auto = ИИ, если он есть\nai_mode=auto\n# (для продвинутых: любой OpenAI-совместимый ИИ, например DeepSeek или OpenRouter)\napi_key=\napi_url=http://127.0.0.1:11434/v1/chat/completions\nmodel=gemma3:4b\n# ai_device: gpu = ИИ на видеокарте (отвечает быстро, но пока думает — игра может лагать)\n#            cpu = ИИ на процессоре (думает дольше, зато игра не лагает)\nai_device=gpu\n# chat_style: human = пишет как живой игрок, classic = [Кнокер] красным\nchat_style=human\n# player_gender: auto = Кнокер поймёт сам (спросит «ты парень или девушка?»), female, male\nplayer_gender=auto\n# true = показывать ошибки ИИ в чате\ndebug=false\n#\n# ===== АТМОСФЕРА =====\n# atmosphere: в дождь экран сереет, когда он злится или на паранойе — красная виньетка\natmosphere=true\n# auto_shader: если стоит Iris и в shaderpacks лежит Insanity — мод сам включит и настроит его\nauto_shader=true\n# shader_setup: done = уже настроено (поставь ask, чтобы настроить заново)\nshader_setup=ask\n#\n# ===== КУЛДАУНЫ (минуты реального времени, можно дробные: 0.5 = 30 сек) =====\n# как часто сам что-то говорит\nrandom_phrase_min=3\nrandom_phrase_max=6\n# «мысли» на экране: не чаще чем раз в N минут\nthoughts_cooldown=3\n# навязчивые мысли на одержимости/паранойе\nintrusive_min=8\nintrusive_max=15\n# через сколько минут на «Одержимости» он поставит кровать рядом с твоей\nbed_delay=2\n# подгон еды, когда ты голодная\nfood_present=10\n# алмаз в подарок\ndiamond_min=30\ndiamond_max=60\n# паранойя: «уходит» и возвращается с находкой\ntrip_min=10\ntrip_max=30\n# кражи из сундуков\nsteal=5\n# стук в одну и ту же дверь\ndoor_knock=5\n# паранойя: сколько можно молчать, пока он не появится перед лицом\nparanoia_silence=2\n# концовка: если ты сбежала из подвала, через сколько спросит снова\nending_retry=60\n# ранние фазы: выглядывает из-за деревьев во время игры\npeek_min=5\npeek_max=10\n# одержимость/паранойя ночью: гасит факел у дома\ntorch=1.5\n# паранойя: фейковые системные сообщения\nfake_min=10\nfake_max=20\n# ночью стучит в окно, когда ты дома\nwindow_knock=8\n# он расспрашивает тебя (имя, любимый цвет, страхи...)\nquestion_min=4\nquestion_max=8\n";
    private static final String COOLDOWNS_TEMPLATE = "#\n# ===== КУЛДАУНЫ (минуты реального времени, можно дробные: 0.5 = 30 сек) =====\n# как часто сам что-то говорит\nrandom_phrase_min=3\nrandom_phrase_max=6\n# «мысли» на экране: не чаще чем раз в N минут\nthoughts_cooldown=3\n# навязчивые мысли на одержимости/паранойе\nintrusive_min=8\nintrusive_max=15\n# через сколько минут на «Одержимости» он поставит кровать рядом с твоей\nbed_delay=2\n# подгон еды, когда ты голодная\nfood_present=10\n# алмаз в подарок\ndiamond_min=30\ndiamond_max=60\n# паранойя: «уходит» и возвращается с находкой\ntrip_min=10\ntrip_max=30\n# кражи из сундуков\nsteal=5\n# стук в одну и ту же дверь\ndoor_knock=5\n# паранойя: сколько можно молчать, пока он не появится перед лицом\nparanoia_silence=2\n# концовка: если ты сбежала из подвала, через сколько спросит снова\nending_retry=60\n# ранние фазы: выглядывает из-за деревьев во время игры\npeek_min=5\npeek_max=10\n# одержимость/паранойя ночью: гасит факел у дома\ntorch=1.5\n# паранойя: фейковые системные сообщения\nfake_min=10\nfake_max=20\n# ночью стучит в окно, когда ты дома\nwindow_knock=8\n# он расспрашивает тебя (имя, любимый цвет, страхи...)\nquestion_min=4\nquestion_max=8\n";

    public static int ticks(double minutes) {
        return (int)Math.max(1L, Math.round(minutes * 1200.0));
    }

    public static int ticksBetween(double min, double max) {
        int a = ticks(min);
        int b = ticks(Math.max(min, max));
        return a + (b > a ? new Random().nextInt(b - a) : 0);
    }

    private KnockerConfig() {
    }

    public static synchronized void save(String key, String value) {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("aiknocker.properties");

        try {
            List<String> lines = Files.exists(path) ? new ArrayList<>(Files.readAllLines(path, StandardCharsets.UTF_8)) : new ArrayList<>();
            boolean found = false;

            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i).trim();
                if (l.startsWith(key + "=") || l.startsWith("# " + key + "=") || l.startsWith("#" + key + "=")) {
                    if (!found) {
                        lines.set(i, key + "=" + value);
                    } else {
                        lines.set(i, "# " + l);
                    }

                    found = true;
                }
            }

            if (!found) {
                lines.add(key + "=" + value);
            }

            Files.createDirectories(path.getParent());
            Files.write(path, lines, StandardCharsets.UTF_8);
        } catch (IOException var7) {
            AiKnocker.LOGGER.error("Не удалось сохранить {} в {}", new Object[]{key, path, var7});
        }

        switch (key) {
            case "api_key":
                apiKey = value;
                break;
            case "api_url":
                apiUrl = value;
                break;
            case "model":
                model = value;
                break;
            case "ai_setup":
                aiSetup = value;
        }
    }

    private static double num(Properties p, String key, double def) {
        try {
            return Double.parseDouble(p.getProperty(key, String.valueOf(def)).trim().replace(',', '.'));
        } catch (NumberFormatException var5) {
            return def;
        }
    }

    public static boolean useExternalAI() {
        String var0 = aiMode;

        return switch (var0) {
            case "offline" -> false;
            case "api" -> true;
            default -> !apiKey.isBlank() || com.theneru.knocker.ai.AiClient.isLocal();
        };
    }

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("aiknocker.properties");

        try {
            if (Files.notExists(path)) {
                Files.createDirectories(path.getParent());
                Files.writeString(
                    path,
                    "# AI Knocker — настройки\n# Мод от команды VesperLorn · новости и баги: https://t.me/vesperlorngame\n#\n# ===== ИИ =====\n# ИИ ставится САМ: при первом входе в мир мод спросит «Установить ИИ?» — жми кнопку.\n# Всё скачается в .minecraft/aiknocker (в систему ничего не ставится). Удалить — удалить эту папку.\n# Если Ollama у тебя уже стоит — мод найдёт её сам.\n# ai_setup: ask = спросить, done = готово, declined = без ИИ (вернуть: /knockerai install)\nai_setup=ask\n# ai_mode: offline = Кнокер отвечает только своими фразами, auto = ИИ, если он есть\nai_mode=auto\n# (для продвинутых: любой OpenAI-совместимый ИИ, например DeepSeek или OpenRouter)\napi_key=\napi_url=http://127.0.0.1:11434/v1/chat/completions\nmodel=gemma3:4b\n# ai_device: gpu = ИИ на видеокарте (отвечает быстро, но пока думает — игра может лагать)\n#            cpu = ИИ на процессоре (думает дольше, зато игра не лагает)\nai_device=gpu\n# chat_style: human = пишет как живой игрок, classic = [Кнокер] красным\nchat_style=human\n# player_gender: auto = Кнокер поймёт сам (спросит «ты парень или девушка?»), female, male\nplayer_gender=auto\n# true = показывать ошибки ИИ в чате\ndebug=false\n#\n# ===== АТМОСФЕРА =====\n# atmosphere: в дождь экран сереет, когда он злится или на паранойе — красная виньетка\natmosphere=true\n# auto_shader: если стоит Iris и в shaderpacks лежит Insanity — мод сам включит и настроит его\nauto_shader=true\n# shader_setup: done = уже настроено (поставь ask, чтобы настроить заново)\nshader_setup=ask\n#\n# ===== КУЛДАУНЫ (минуты реального времени, можно дробные: 0.5 = 30 сек) =====\n# как часто сам что-то говорит\nrandom_phrase_min=3\nrandom_phrase_max=6\n# «мысли» на экране: не чаще чем раз в N минут\nthoughts_cooldown=3\n# навязчивые мысли на одержимости/паранойе\nintrusive_min=8\nintrusive_max=15\n# через сколько минут на «Одержимости» он поставит кровать рядом с твоей\nbed_delay=2\n# подгон еды, когда ты голодная\nfood_present=10\n# алмаз в подарок\ndiamond_min=30\ndiamond_max=60\n# паранойя: «уходит» и возвращается с находкой\ntrip_min=10\ntrip_max=30\n# кражи из сундуков\nsteal=5\n# стук в одну и ту же дверь\ndoor_knock=5\n# паранойя: сколько можно молчать, пока он не появится перед лицом\nparanoia_silence=2\n# концовка: если ты сбежала из подвала, через сколько спросит снова\nending_retry=60\n# ранние фазы: выглядывает из-за деревьев во время игры\npeek_min=5\npeek_max=10\n# одержимость/паранойя ночью: гасит факел у дома\ntorch=1.5\n# паранойя: фейковые системные сообщения\nfake_min=10\nfake_max=20\n# ночью стучит в окно, когда ты дома\nwindow_knock=8\n# он расспрашивает тебя (имя, любимый цвет, страхи...)\nquestion_min=4\nquestion_max=8\n",
                    StandardCharsets.UTF_8
                );
                AiKnocker.LOGGER.info("Создан {} — впиши туда api_key", path);
            }

            Properties p = new Properties();

            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                p.load(reader);
            }

            apiKey = p.getProperty("api_key", "").trim();
            apiUrl = p.getProperty("api_url", apiUrl).trim();
            model = p.getProperty("model", model).trim();
            debug = Boolean.parseBoolean(p.getProperty("debug", "false").trim());
            welcome = p.getProperty("welcome", "").trim();
            aiDevice = p.getProperty("ai_device", "gpu").trim().toLowerCase();
            atmosphere = !"false".equalsIgnoreCase(p.getProperty("atmosphere", "true").trim());
            aiMode = p.getProperty("ai_mode", "auto").trim().toLowerCase();
            chatStyle = p.getProperty("chat_style", "human").trim().toLowerCase();
            aiSetup = p.getProperty("ai_setup", "ask").trim().toLowerCase();
            playerGender = p.getProperty("player_gender", "auto").trim().toLowerCase();
            randomPhraseMin = num(p, "random_phrase_min", 3.0);
            randomPhraseMax = num(p, "random_phrase_max", 6.0);
            thoughtsCooldown = num(p, "thoughts_cooldown", 3.0);
            intrusiveMin = num(p, "intrusive_min", 8.0);
            intrusiveMax = num(p, "intrusive_max", 15.0);
            bedDelay = num(p, "bed_delay", 2.0);
            foodPresent = num(p, "food_present", 10.0);
            diamondMin = num(p, "diamond_min", 30.0);
            diamondMax = num(p, "diamond_max", 60.0);
            tripMin = num(p, "trip_min", 10.0);
            tripMax = num(p, "trip_max", 30.0);
            steal = num(p, "steal", 5.0);
            doorKnock = num(p, "door_knock", 5.0);
            paranoiaSilence = num(p, "paranoia_silence", 2.0);
            endingRetry = num(p, "ending_retry", 60.0);
            peekMin = num(p, "peek_min", 5.0);
            peekMax = num(p, "peek_max", 10.0);
            torch = num(p, "torch", 1.5);
            fakeMin = num(p, "fake_min", 10.0);
            fakeMax = num(p, "fake_max", 20.0);
            windowKnock = num(p, "window_knock", 8.0);
            questionMin = num(p, "question_min", 4.0);
            questionMax = num(p, "question_max", 8.0);
            voiceEnabled = Boolean.parseBoolean(p.getProperty("voice_enabled", "true").trim());
            voiceRadius = (int)num(p, "voice_radius", 32.0);
            voiceShowText = Boolean.parseBoolean(p.getProperty("voice_show_text", "true").trim());
            aiProvider = p.getProperty("ai_provider", "auto").trim().toLowerCase();
            aiNumCtx = (int)Math.max(2048.0, num(p, "ai_num_ctx", 8192.0));
            aiMaxTokens = (int)Math.max(64.0, num(p, "ai_max_tokens", 320.0));
            aiTemperature = Math.max(0.0, Math.min(1.5, num(p, "ai_temperature", 0.7)));
            aiTimeoutSec = (int)Math.max(5.0, num(p, "ai_timeout", 45.0));
            replyLanguage = p.getProperty("reply_language", "auto").trim().toLowerCase();
            aiInitiative = !"false".equalsIgnoreCase(p.getProperty("ai_initiative", "true").trim());
            aiExternalConsent = "true".equalsIgnoreCase(p.getProperty("ai_external_consent", "false").trim());
            aiLog = !"false".equalsIgnoreCase(p.getProperty("ai_log", "true").trim());
            behaviorGather = !"false".equalsIgnoreCase(p.getProperty("behavior_gather", "true").trim());
            multiplayerMode = "chosen".equalsIgnoreCase(p.getProperty("multiplayer_mode", "all").trim()) ? "chosen" : "all";
            if (!p.containsKey("multiplayer_mode")) {
                Files.writeString(path, "\n# Мультиплеер: all = Кнокер разговаривает со всеми игроками рядом и помнит каждого отдельно;\n# chosen = как в 1.0.0: только с одним выбранным игроком, остальных гонит как чужих\nmultiplayer_mode=all\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            }
            if (!p.containsKey("behavior_gather")) {
                Files.writeString(path, "\n# Кнокер сам срывает цветы и спелые ягоды для своей коллекции и запасов (не ближе 24 блоков к дому игрока)\nbehavior_gather=true\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            }
            if (!p.containsKey("ai_log")) {
                Files.writeString(path, "\n# лог каждого обмена с нейросетью: .minecraft/aiknocker/logs (сырые JSON — пригодится для отчёта о странных ответах)\nai_log=true\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            }
            if (!p.containsKey("ai_num_ctx")) {
                Files.writeString(path, AI_V2_TEMPLATE, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            }
            if (!p.containsKey("random_phrase_min")) {
                Files.writeString(
                    path,
                    "#\n# ===== КУЛДАУНЫ (минуты реального времени, можно дробные: 0.5 = 30 сек) =====\n# как часто сам что-то говорит\nrandom_phrase_min=3\nrandom_phrase_max=6\n# «мысли» на экране: не чаще чем раз в N минут\nthoughts_cooldown=3\n# навязчивые мысли на одержимости/паранойе\nintrusive_min=8\nintrusive_max=15\n# через сколько минут на «Одержимости» он поставит кровать рядом с твоей\nbed_delay=2\n# подгон еды, когда ты голодная\nfood_present=10\n# алмаз в подарок\ndiamond_min=30\ndiamond_max=60\n# паранойя: «уходит» и возвращается с находкой\ntrip_min=10\ntrip_max=30\n# кражи из сундуков\nsteal=5\n# стук в одну и ту же дверь\ndoor_knock=5\n# паранойя: сколько можно молчать, пока он не появится перед лицом\nparanoia_silence=2\n# концовка: если ты сбежала из подвала, через сколько спросит снова\nending_retry=60\n# ранние фазы: выглядывает из-за деревьев во время игры\npeek_min=5\npeek_max=10\n# одержимость/паранойя ночью: гасит факел у дома\ntorch=1.5\n# паранойя: фейковые системные сообщения\nfake_min=10\nfake_max=20\n# ночью стучит в окно, когда ты дома\nwindow_knock=8\n# он расспрашивает тебя (имя, любимый цвет, страхи...)\nquestion_min=4\nquestion_max=8\n",
                    StandardCharsets.UTF_8,
                    StandardOpenOption.APPEND
                );
            } else if (!p.containsKey("question_min")) {
                Files.writeString(path, "\nquestion_min=4\nquestion_max=8\nplayer_gender=auto\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            }

            if (!p.containsKey("peek_min") && p.containsKey("random_phrase_min")) {
                String extra = "#\n# ===== КУЛДАУНЫ (минуты реального времени, можно дробные: 0.5 = 30 сек) =====\n# как часто сам что-то говорит\nrandom_phrase_min=3\nrandom_phrase_max=6\n# «мысли» на экране: не чаще чем раз в N минут\nthoughts_cooldown=3\n# навязчивые мысли на одержимости/паранойе\nintrusive_min=8\nintrusive_max=15\n# через сколько минут на «Одержимости» он поставит кровать рядом с твоей\nbed_delay=2\n# подгон еды, когда ты голодная\nfood_present=10\n# алмаз в подарок\ndiamond_min=30\ndiamond_max=60\n# паранойя: «уходит» и возвращается с находкой\ntrip_min=10\ntrip_max=30\n# кражи из сундуков\nsteal=5\n# стук в одну и ту же дверь\ndoor_knock=5\n# паранойя: сколько можно молчать, пока он не появится перед лицом\nparanoia_silence=2\n# концовка: если ты сбежала из подвала, через сколько спросит снова\nending_retry=60\n# ранние фазы: выглядывает из-за деревьев во время игры\npeek_min=5\npeek_max=10\n# одержимость/паранойя ночью: гасит факел у дома\ntorch=1.5\n# паранойя: фейковые системные сообщения\nfake_min=10\nfake_max=20\n# ночью стучит в окно, когда ты дома\nwindow_knock=8\n# он расспрашивает тебя (имя, любимый цвет, страхи...)\nquestion_min=4\nquestion_max=8\n"
                    .substring(
                        "#\n# ===== КУЛДАУНЫ (минуты реального времени, можно дробные: 0.5 = 30 сек) =====\n# как часто сам что-то говорит\nrandom_phrase_min=3\nrandom_phrase_max=6\n# «мысли» на экране: не чаще чем раз в N минут\nthoughts_cooldown=3\n# навязчивые мысли на одержимости/паранойе\nintrusive_min=8\nintrusive_max=15\n# через сколько минут на «Одержимости» он поставит кровать рядом с твоей\nbed_delay=2\n# подгон еды, когда ты голодная\nfood_present=10\n# алмаз в подарок\ndiamond_min=30\ndiamond_max=60\n# паранойя: «уходит» и возвращается с находкой\ntrip_min=10\ntrip_max=30\n# кражи из сундуков\nsteal=5\n# стук в одну и ту же дверь\ndoor_knock=5\n# паранойя: сколько можно молчать, пока он не появится перед лицом\nparanoia_silence=2\n# концовка: если ты сбежала из подвала, через сколько спросит снова\nending_retry=60\n# ранние фазы: выглядывает из-за деревьев во время игры\npeek_min=5\npeek_max=10\n# одержимость/паранойя ночью: гасит факел у дома\ntorch=1.5\n# паранойя: фейковые системные сообщения\nfake_min=10\nfake_max=20\n# ночью стучит в окно, когда ты дома\nwindow_knock=8\n# он расспрашивает тебя (имя, любимый цвет, страхи...)\nquestion_min=4\nquestion_max=8\n"
                            .indexOf("# ранние фазы: выглядывает")
                    );
                Files.writeString(path, extra, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            }

            if (!p.containsKey("ai_device")) {
                Files.writeString(
                    path,
                    "\n# ai_device: gpu = ИИ на видеокарте (быстро, но пока думает — игра может лагать), cpu = на процессоре (дольше, без лагов)\nai_device=gpu\n",
                    StandardCharsets.UTF_8,
                    StandardOpenOption.APPEND
                );
            }

            if (!p.containsKey("atmosphere")) {
                String add = "\n# ===== АТМОСФЕРА =====\n# atmosphere: в дождь экран сереет, когда он злится или на паранойе — красная виньетка\natmosphere=true\n# auto_shader: если стоит Iris и в shaderpacks лежит Insanity — мод сам включит и настроит его\nauto_shader=true\n"
                    + (p.containsKey("shader_setup") ? "" : "# shader_setup: done = уже настроено (ask — настроить заново)\nshader_setup=ask\n");
                Files.writeString(path, add, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            }
        } catch (IOException var7) {
            AiKnocker.LOGGER.error("Не удалось прочитать {}", path, var7);
        }
    }
}
