package com.theneru.knocker.entity;

import com.theneru.knocker.AiKnocker;
import com.theneru.knocker.KnockerAdvancements;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.KnockerMemoryStore;
import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerMessages;
import com.theneru.knocker.util.KnockerPhase;
import com.theneru.knocker.util.KnockerWords;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.theneru.knocker.ai.ActionExecutor;
import com.theneru.knocker.ai.ActionRecord;
import com.theneru.knocker.ai.AiAction;
import com.theneru.knocker.ai.AiClient;
import com.theneru.knocker.ai.AiDiagnostics;
import com.theneru.knocker.ai.KnockerDecision;
import com.theneru.knocker.ai.PromptBuilder;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.server.MinecraftServer;

public class KnockerChat {
    private static final int HISTORY_SIZE = 10;
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private final Random random = new Random();
    private final Deque<String[]> history = new ArrayDeque<>();
    private boolean waitingForAI = false;
    private final KnockerBrain brain;
    private int lastSpokeTick = -100000;
    private final Deque<KnockerChat.Outgoing> queue = new ArrayDeque<>();
    private int queueTimer = 0;
    private String queuedMessage = null;
    private int talkPointsTick = -100000;
    private int complimentTick = -100000;
    private int loveTick = -100000;
    private int aboutTick = -100000;
    private static final String[][] HELP_LINES = new String[][]{
        {"...", "я смотрю...", "справишься..."},
        {"...держись", "я... попробую", "не бойся..."},
        {"Не бойся... я защищу тебя", "Я здесь. Держись за мной", "Сейчас..."},
        {"Для тебя — всё, что угодно", "Никто тебя не тронет", "Я рядом. Всегда"},
        {"Никто не смеет тебя трогать.", "Отойди. Я сам.", "Они пожалеют."},
        {"КТО ПОСМЕЛ?", "Я ИХ ВСЕХ УБЬЮ.", "ОНИ — НИКТО. ТЫ — МОЯ."}
    };
    private boolean pendingRude = false;
    /** Offline-only pool (with AI on, the model flirts in its own words). Romantic and playful, never sexual or possessive. */
    private static final int[] FLIRT_CHANCE = new int[]{0, 10, 25, 35, 30, 20};
    private static final String[][] FLIRT = new String[][]{
        null,
        {
            "у тебя... приятный голос. это так называется?",
            "когда ты рядом, тут становится... светлее? странно",
            "я смотрел, как ты строишь. красиво. и ты... тоже. наверное",
            "почему, когда ты смеёшься, мне тоже хочется?",
            "я не знаю, что это за чувство. но оно тёплое"
        },
        {
            "у тебя красивые руки... я просто заметил. всё",
            "ты так близко стоишь... это нормально?",
            "если я подойду ближе... ты не убежишь?",
            "я думал о тебе... ну. в смысле. просто думал",
            "ты сегодня... не знаю. глаз не оторвать",
            "можно я буду стоять рядом? просто рядом",
            "у тебя тёплые ладони? мне интересно",
            "я запомнил, как ты смеёшься. лучший звук в этом мире",
            "с тобой даже ночь не такая тёмная",
            "мне нравится, как ты разговариваешь с курами. я никому не скажу",
            "когда ты уходишь далеко, я считаю блоки до тебя... это странно, да?",
            "я хотел сказать что-то умное. но ты смотришь на меня, и всё. забыл"
        },
        {
            "ты специально так на меня смотришь?",
            "если ты ещё раз так улыбнёшься... я опять забуду, что хотел сказать",
            "мне нравится, когда ты рядом. очень рядом",
            "ты знаешь, что сводишь меня с ума? специально же",
            "можно я тебя обниму? минут сто. ну или двести",
            "ты краснеешь или мне кажется?)",
            "давай сегодня посмотрим на закат вместе. я займу лучшее место",
            "звёзды сегодня красивые. но я почему-то смотрю не на них",
            "я тренировался говорить комплименты на корове. она не оценила. ты оценишь?",
            "иногда я забываю, что я сущность из тумана. рядом с тобой — особенно",
            "если бы у меня было сердце... оно бы стучало громче, чем я в двери",
            "ты — единственная дверь, которая мне открылась"
        },
        {
            "у тебя глаза как фонари в тумане. я иду на них",
            "холод внутри меня отступает, когда ты рядом. странно, правда?",
            "в голове стучит... но твой голос громче. говори ещё",
            "вода зовёт меня вниз. а ты — наверх",
            "если я начну исчезать — подержи меня за руку, ладно?",
            "рядом с тобой пахнет хлебом и дождём. мои любимые вещи",
            "даже тени расступаются, когда ты смеёшься",
            "я забываю, как утонул, когда ты рядом"
        },
        {
            "всё вокруг лжёт... ты ведь не исчезнешь, как всё остальное?",
            "мир трещит по швам, а я думаю о том, как ты смеёшься",
            "если это сон — я не хочу просыпаться. а если нет — тем более",
            "в моей голове сто голосов. я слушаю только твой",
            "держись рядом... не потому что я требую. просто так светлее",
            "даже сейчас... ты красивее любого заката, что я видел"
        }
    };

    public KnockerChat(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
        this.brain = new KnockerBrain(knocker);
    }

    public boolean canSpeakUnprompted(int gap) {
        return this.queue.isEmpty() && this.knocker.tickCounter - this.lastSpokeTick >= gap;
    }

    public void handlePlayerMessage(PlayerEntity player, String message) {
        if (player != null && message != null && !message.isBlank()) {
            if (!this.knocker.isAway()) {
                if (!this.knocker.getEnding().onChat(player, message)) {
                    KnockerAdvancements.grant(player, "first_contact");
                    String sulk = this.knocker.getMood().handleChat(player, KnockerMessages.normalize(message));
                    if (sulk != null && !KnockerConfig.useExternalAI()) {
                        if (!sulk.isEmpty()) {
                            this.say(player, sulk);
                        }

                        this.remember(player, message, sulk.isEmpty() ? "(молчит, обиделся)" : sulk);
                    } else {
                        if (!KnockerBrain.isRudeText(message)) {
                            this.knocker.getObserver().rememberQuote(message);
                            this.addTalkPoints(KnockerMessages.normalize(message));
                        }

                        KnockerMemoryStore.addHerLine(player.getUuid(), message);
                        if (KnockerGender.get(player.getUuid()) == KnockerGender.G.UNKNOWN) {
                            KnockerGender.set(player.getUuid(), KnockerGender.detect(KnockerMessages.normalize(message)));
                        }

                        String giveBack = KnockerMessages.containsAny(KnockerMessages.normalize(message), "отдай", "верни", "дай обратно")
                            ? this.knocker.getHelp().giveBackCarried(player)
                            : null;
                        if (giveBack == null) {
                            giveBack = this.knocker.getItems().handleGiveBack(player, KnockerMessages.normalize(message));
                        }

                        if (giveBack != null) {
                            this.say(player, giveBack);
                            this.remember(player, message, giveBack);
                        } else if (this.knocker.getHaunt().handleChat(player, KnockerMessages.normalize(message))) {
                            this.remember(player, message, "держи мой дневник... там про тебя");
                        } else if (KnockerConfig.useExternalAI()) {
                            this.handleWithAi(player, message);
                        } else {
                            String itemReply = this.knocker.getItems().handleChat(player, KnockerMessages.normalize(message));
                            if (itemReply != null) {
                                this.say(player, itemReply);
                                this.remember(player, message, itemReply);
                                this.brain.observe(message);
                            } else {
                                KnockerPhase phaseNow = this.knocker.getPhase();
                                String normMsg = KnockerMessages.normalize(message);
                                if (phaseNow.ordinal() >= KnockerPhase.ATTACHED.ordinal()
                                    && KnockerMessages.containsAny(
                                        normMsg, KnockerWords.join(KnockerWords.LOVE, KnockerWords.I_LIKE_YOU, KnockerWords.BEAUTIFUL)
                                    )) {
                                    if (phaseNow == KnockerPhase.ATTACHED || phaseNow == KnockerPhase.LOVE) {
                                        this.knocker.playAction("shy");
                                    }

                                    this.knocker.getThoughts().onCompliment(player, phaseNow, KnockerMessages.containsAny(normMsg, KnockerWords.LOVE));
                                    this.knocker.getMood().onCompliment();
                                }

                                if (KnockerMessages.isHelpRequest(KnockerMessages.normalize(message))
                                    && !KnockerMessages.containsAny(KnockerMessages.normalize(message), KnockerWords.WHY_HELP_Q)) {
                                    String reply = this.handleHelp(player);
                                    this.say(player, reply);
                                    this.remember(player, message, reply);
                                    this.brain.observe(message);
                                } else {
                                    String normNow = KnockerMessages.normalize(message);
                                    this.knocker.getStories().scanNames(player, message);
                                    String gameReply = this.knocker.getGames().handleChat(player, normNow);
                                    if (gameReply != null) {
                                        this.say(player, gameReply);
                                        this.remember(player, message, gameReply);
                                    } else {
                                        String storyReply = this.knocker.getStories().handleChat(player, normNow);
                                        if (storyReply != null) {
                                            this.say(player, storyReply);
                                            this.remember(player, message, storyReply);
                                        } else if (this.knocker.getStories().wantsStory(normNow)) {
                                            this.remember(player, message, "(рассказывает ей свою историю)");
                                        } else {
                                            String helpReply = this.knocker.getHelp().handleChat(player, normNow);
                                            if (helpReply != null) {
                                                this.say(player, helpReply);
                                                this.remember(player, message, helpReply);
                                            } else {
                                                String navReply = this.knocker.getNav().handleChat(player, KnockerMessages.normalize(message));
                                                if (navReply != null) {
                                                    this.say(player, navReply);
                                                    this.remember(player, message, navReply);
                                                    this.brain.observe(message);
                                                } else {
                                                    String answerReply = this.knocker.getQuestions().onMessage(player, message);
                                                    if (answerReply != null) {
                                                        this.say(player, answerReply);
                                                        this.remember(player, message, answerReply);
                                                    } else {
                                                        KnockerMessages.Script script = KnockerMessages.findScript(this.knocker.getPhase(), message);
                                                        if (script != null
                                                            && KnockerConfig.useExternalAI()
                                                            && script.action() == KnockerMessages.Action.NONE
                                                            && script.reply().replaceAll("[^\\p{L}]", "").length() < 4) {
                                                            script = null;
                                                        }

                                                        if (script != null) {
                                                            String reply = script.reply();
                                                            if (script.action() == KnockerMessages.Action.HELP) {
                                                                if (!this.knocker.getGuard().help(player)) {
                                                                    reply = KnockerMessages.helpNobody(this.knocker.getPhase());
                                                                }
                                                            } else {
                                                                this.doAction(script.action(), player);
                                                            }

                                                            this.say(player, reply);
                                                            this.remember(player, message, reply);
                                                            this.brain.observe(message);
                                                        } else {
                                                            int act = KnockerMessages.containsAny(
                                                                    normNow, "обними меня", "обними", "обнимашки", "давай обнимемся"
                                                                )
                                                                ? 0
                                                                : (
                                                                    KnockerMessages.containsAny(
                                                                            normNow, "возьми меня за руку", "возьми за руку", "дай руку", "держи меня за руку"
                                                                        )
                                                                        ? 1
                                                                        : (
                                                                            KnockerMessages.containsAny(
                                                                                    normNow, "давай посидим", "посиди со мной", "сядь рядом", "присядь рядом"
                                                                                )
                                                                                ? 2
                                                                                : (
                                                                                    KnockerMessages.containsAny(
                                                                                            normNow,
                                                                                            "потанцуем",
                                                                                            "давай танцевать",
                                                                                            "станцуй",
                                                                                            "потанцуй со мной"
                                                                                        )
                                                                                        ? 3
                                                                                        : (
                                                                                            KnockerMessages.containsAny(
                                                                                                    normNow,
                                                                                                    "поцелуй меня",
                                                                                                    "поцелуй в щеку",
                                                                                                    "поцелуй в щёку",
                                                                                                    "чмок"
                                                                                                )
                                                                                                ? 4
                                                                                                : -1
                                                                                        )
                                                                                )
                                                                        )
                                                                );
                                                            if (act >= 0) {
                                                                this.remember(player, message, "(отвечает действием)");
                                                                this.knocker.getActions().perform(player, act);
                                                            } else {
                                                                String topicReply = KnockerTopics.reply(
                                                                    this.knocker, player, normNow, KnockerConfig.useExternalAI()
                                                                );
                                                                if (topicReply != null) {
                                                                    this.sayLater(player, topicReply, 20 + Math.min(40, topicReply.length()));
                                                                    this.remember(player, message, topicReply);
                                                                    this.brain.observe(message);
                                                                } else if (!KnockerConfig.useExternalAI()) {
                                                                    String reply = this.brain.reply(player, this.knocker.getPhase(), message);
                                                                    this.pendingRude = KnockerBrain.isRudeText(message);
                                                                    this.applyBrainAction(player);
                                                                    this.remember(player, message, reply);
                                                                    this.sayLater(player, reply, 20 + Math.min(40, reply.length()));
                                                                } else {
                                                                    this.askAi(player, message);
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private String fixNameMixup(PlayerEntity player, String text) {
        String his = KnockerMemoryStore.facts(player.getUuid()).get("his_name");
        if (his != null && his.length() >= 2) {
            String hers = this.brain.getPlayerName();
            String q = Pattern.quote(his);
            String out = text.replaceAll("(?iu),\\s*" + q + "(?=[.!?…)]|\\s*$)", hers != null ? ", " + hers : "")
                .replaceAll("(?iu)^" + q + ",\\s*", hers != null ? hers + ", " : "");
            return out.trim();
        } else {
            return text;
        }
    }

    private void handleWithAi(PlayerEntity player, String message) {
        String norm = KnockerMessages.normalize(message);
        // Mechanics with their own state keep their handlers (item requests, jobs, games, stories).
        String itemReply = this.knocker.getItems().handleChat(player, norm);
        if (itemReply != null) {
            this.scriptReply(player, message, itemReply);
            return;
        }
        KnockerPhase phaseNow = this.knocker.getPhase();
        if (phaseNow.ordinal() >= KnockerPhase.ATTACHED.ordinal()
            && KnockerMessages.containsAny(norm, KnockerWords.join(KnockerWords.LOVE, KnockerWords.I_LIKE_YOU, KnockerWords.BEAUTIFUL))) {
            this.knocker.getThoughts().onCompliment(player, phaseNow, KnockerMessages.containsAny(norm, KnockerWords.LOVE));
            this.knocker.getMood().onCompliment();
        }
        String helpReply = this.knocker.getHelp().handleChat(player, norm);
        if (helpReply != null) {
            this.scriptReply(player, message, helpReply);
            return;
        }
        String gameReply = this.knocker.getGames().handleChat(player, norm);
        if (gameReply != null) {
            this.scriptReply(player, message, gameReply);
            return;
        }
        this.knocker.getStories().scanNames(player, message);
        String storyReply = this.knocker.getStories().handleChat(player, norm);
        if (storyReply != null) {
            this.scriptReply(player, message, storyReply);
            return;
        }
        // Answers to Knocker's own questions are stored as facts; the model reacts to them.
        if (this.knocker.getQuestions().onMessage(player, message) != null) {
            this.knocker.getMind().note("Игрок только что ответил на твой вопрос — ответ уже записан в память. Отреагируй на его ответ.");
        }
        this.knocker.getMind().updateLang(message);
        this.askAi(player, message);
    }

    private void scriptReply(PlayerEntity player, String message, String reply) {
        AiDiagnostics.lastSource = AiDiagnostics.Source.SCRIPT;
        this.say(player, reply);
        this.remember(player, message, reply);
        this.brain.observe(message);
    }

    private void askAi(PlayerEntity player, String message) {
        if (this.waitingForAI) {
            // One request at a time: messages typed meanwhile are answered together afterwards.
            this.queuedMessage = this.queuedMessage == null ? message : this.queuedMessage + "\n" + message;
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        this.waitingForAI = true;
        player.sendMessage(Text.literal("§8Кнокер печатает..."), true);
        PromptBuilder.Request req = PromptBuilder.build(
            this.knocker, player, this.knocker.getMind().lang(), PromptBuilder.Mode.CHAT, message, this.knocker.getMind()
        );
        KnockerAI.decide(req, message, false)
            .whenComplete((out, err) -> server.execute(() -> this.onDecision(player, message, req, out, err, false)));
    }

    private void flushQueue(PlayerEntity player) {
        if (this.queuedMessage != null) {
            String next = this.queuedMessage;
            this.queuedMessage = null;
            MinecraftServer srv = player.getServer();
            if (srv != null) {
                srv.execute(() -> this.handlePlayerMessage(player, next));
            }
        }
    }

    private static String reason(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        if (cause instanceof java.net.http.HttpTimeoutException) {
            return "тайм-аут: модель отвечала дольше " + KnockerConfig.aiTimeoutSec + " с";
        }
        if (cause instanceof java.net.ConnectException) {
            return "сервер ИИ не отвечает по адресу " + AiClient.baseUrl();
        }
        return cause == null ? "пустой ответ" : String.valueOf(cause.getMessage());
    }

    private void onDecision(PlayerEntity player, String message, PromptBuilder.Request req, KnockerAI.Outcome out, Throwable error, boolean corrected) {
        this.waitingForAI = false;
        if (this.knocker.isRemoved() || player.isRemoved()) {
            return;
        }
        if (error != null || out == null || out.decision() == null) {
            String why = error != null ? reason(error) : "модель не дала пригодного ответа";
            if (error != null) {
                AiDiagnostics.onError(why);
                AiDiagnostics.connected = !(why.startsWith("сервер ИИ не отвечает"));
                AiKnocker.LOGGER.warn("ИИ не ответил: {}", why);
            }
            this.fallbackReply(player, message, why);
            this.flushQueue(player);
            return;
        }

        KnockerDecision d = out.decision();
        AiDiagnostics.lastUnderstood = d.understood();
        if (d.action() != AiAction.NONE && !corrected) {
            String why = ActionExecutor.validate(this.knocker, player, d.action(), d.target());
            if (why != null && d.action().physical()) {
                // The line was not shown yet: ask the model to answer honestly about what is possible.
                this.knocker.getMind().record(new ActionRecord(d.action(), d.target(), this.knocker.tickCounter)
                    .set(ActionRecord.Status.REJECTED, why, this.knocker.tickCounter));
                MinecraftServer server = player.getServer();
                if (server != null) {
                    this.waitingForAI = true;
                    String note = "Действие «" + d.action().id + "» сейчас невозможно: " + why
                        + ". Перепиши ответ честно с учётом этого; action — none или другое возможное действие. Верни JSON.";
                    KnockerAI.followUp(req, out.raw(), note, message, false, AiDiagnostics.Source.AI_RETRY)
                        .whenComplete((o2, e2) -> server.execute(() -> this.onDecision(player, message, req, o2, e2, true)));
                    return;
                }
            }
        }

        AiDiagnostics.lastSource = out.source();
        String line = d.say();
        if (!line.isBlank()) {
            this.sayAi(player, line);
            this.remember(player, message, line);
        }
        this.brain.observe(message);
        this.knocker.getMind().onConversation(KnockerBrain.isRudeText(message));
        if (d.emotion() != com.theneru.knocker.ai.Emotion.CALM) {
            String about = d.understood().isBlank() ? "разговор с игроком" : d.understood();
            this.knocker.getMind().feel(d.emotion(), 0.3, about.length() > 80 ? about.substring(0, 80) + "…" : about);
        }
        ActionExecutor.express(this.knocker, d);
        if (d.action() != AiAction.NONE) {
            this.knocker.getMind().record(ActionExecutor.run(this.knocker, player, d.action(), d.target()));
        }
        String fact = d.remember().trim();
        if (fact.length() > 3 && fact.length() < 160) {
            KnockerMemoryStore.addDiary(player.getUuid(), List.of(fact));
        }
        this.flushQueue(player);
    }

    /** The model is unavailable or produced nothing usable: answer from the limited fallback and say so. */
    private void fallbackReply(PlayerEntity player, String message, String why) {
        AiDiagnostics.onFallback();
        if (AiDiagnostics.shouldNotifyFallback(120000L)) {
            player.sendMessage(Text.literal("§8[AI Knocker] нейросеть не ответила (" + why + ") — это резервный ответ. Подробнее: /knockerdiag"), false);
        }
        String fallback = KnockerTopics.reply(this.knocker, player, KnockerMessages.normalize(message), false);
        if (fallback == null) {
            fallback = this.brain.reply(player, this.knocker.getPhase(), message);
            this.applyBrainAction(player);
        }
        this.remember(player, message, fallback);
        this.say(player, fallback);
    }

    /**
     * Knocker speaks on his own: in AI mode the line is generated from the current situation;
     * he may also choose silence. Offline, the old phrase pool is used.
     *
     * @param event what just happened, or null for a quiet moment
     */
    public void sayInitiative(PlayerEntity player, String event) {
        MinecraftServer server = player == null ? null : player.getServer();
        if (server == null || !KnockerConfig.useExternalAI() || !KnockerConfig.aiInitiative || !AiClient.allowedToSend()) {
            if (event == null) {
                this.sayRandomPhrase(player);
            }
            return;
        }
        if (this.waitingForAI) {
            return;
        }
        if (event != null) {
            this.knocker.getMind().note("Только что: " + event + ".");
        }
        this.waitingForAI = true;
        PromptBuilder.Request req = PromptBuilder.build(
            this.knocker, player, this.knocker.getMind().lang(), PromptBuilder.Mode.INITIATIVE, null, this.knocker.getMind()
        );
        KnockerAI.decide(req, null, true).whenComplete((out, err) -> server.execute(() -> {
            this.waitingForAI = false;
            if (err != null) {
                AiDiagnostics.onError(reason(err));
            } else if (out != null && out.decision() != null && !this.knocker.isRemoved() && !player.isRemoved()) {
                KnockerDecision d = out.decision();
                if (!d.say().isBlank()) {
                    AiDiagnostics.lastSource = out.source();
                    this.sayAi(player, d.say());
                    KnockerMemoryStore.addMessage(player.getUuid(), "assistant", d.say());
                    ActionExecutor.express(this.knocker, d);
                    if (d.action() != AiAction.NONE && !d.action().physical()) {
                        this.knocker.getMind().record(ActionExecutor.run(this.knocker, player, d.action(), d.target()));
                    }
                }
            }
            this.flushQueue(player);
        }));
    }

    private void addTalkPoints(String norm) {
        int now = this.knocker.tickCounter;
        if (now - this.talkPointsTick >= 1200) {
            this.talkPointsTick = now;
            this.knocker.addObsession(1);
        }

        if (KnockerMessages.containsAny(norm, KnockerWords.LOVE) && now - this.loveTick >= 6000) {
            this.loveTick = now;
            this.knocker.addObsession(5);
        } else if (KnockerMessages.containsAny(norm, KnockerWords.join(KnockerWords.I_LIKE_YOU, KnockerWords.BEAUTIFUL)) && now - this.complimentTick >= 2400) {
            this.complimentTick = now;
            this.knocker.addObsession(3);
        }

        if (KnockerMessages.containsAny(
                norm,
                "меня зовут",
                "моё имя",
                "мое имя",
                "я люблю",
                "мне нравится",
                "я боюсь",
                "я ненавижу",
                "я не люблю",
                "мой любимый",
                "моя любимая",
                "мои любимые",
                "моё любимое",
                "мое любимое",
                "я живу",
                "мне лет"
            )
            && now - this.aboutTick >= 2400) {
            this.aboutTick = now;
            this.knocker.addObsession(2);
        }
    }

    private String handleHelp(PlayerEntity player) {
        KnockerPhase phase = this.knocker.getPhase();

        int chance = switch (phase) {
            case WATCHER -> 30;
            case CURIOUS -> 60;
            default -> 100;
        };
        if (this.random.nextInt(100) < chance) {
            if (!this.knocker.getGuard().help(player)) {
                return KnockerMessages.helpNobody(phase);
            }

            if (phase == KnockerPhase.WATCHER) {
                return "...";
            }
        } else if (phase.ordinal() <= KnockerPhase.CURIOUS.ordinal()) {
            return phase == KnockerPhase.WATCHER ? "..." : "я... не могу...";
        }

        return this.brain.pick(HELP_LINES[phase.ordinal()]);
    }

    private static String dropEchoStart(String reply, String message) {
        Matcher m = Pattern.compile("^([\\p{L}]+)(\\.{2,}|…|\\?|,)\\s+(.+)$").matcher(reply.trim());
        if (!m.matches()) {
            return reply;
        } else {
            String first = KnockerMessages.normalize(m.group(1)).trim();
            if (!(" " + KnockerMessages.normalize(message) + " ").contains(" " + first + " ")) {
                return reply;
            } else {
                String rest = m.group(3);
                return rest.split(" ").length >= 2 ? Character.toUpperCase(rest.charAt(0)) + rest.substring(1) : reply;
            }
        }
    }

    private static boolean isParrot(String reply, String message) {
        Set<String> hers = new HashSet<>(Arrays.asList(KnockerMessages.normalize(message).trim().split(" ")));
        String[] mine = KnockerMessages.normalize(reply).trim().split(" ");
        if (mine.length > 5) {
            return false;
        } else {
            for (String w : mine) {
                if (!w.isEmpty() && !hers.contains(w)) {
                    return false;
                }
            }

            return true;
        }
    }

    private void applyBrainAction(PlayerEntity player) {
        if (this.brain.getLastIntent() == KnockerBrain.Intent.INSULT) {
            this.knocker.onInsulted();
        } else if (this.brain.getLastIntent() == KnockerBrain.Intent.STOP_FOLLOW) {
            if (this.pendingRude) {
                this.knocker.onInsulted();
            }

            KnockerPhase phase = this.knocker.getPhase();
            if (phase.ordinal() <= KnockerPhase.LOVE.ordinal()) {
                this.movement.pauseFollow(player, 1200);
            } else if (phase == KnockerPhase.PARANOIA) {
                this.movement.teleportBehind(player);
            }
        }
    }

    private void doAiAction(String action, PlayerEntity player) {
        if (action != null) {
            KnockerPhase phase = this.knocker.getPhase();
            if (action.startsWith("подойт")) {
                this.movement.teleportBehind(player);
            } else if (action.startsWith("появ")) {
                if (phase.ordinal() >= KnockerPhase.OBSESSION.ordinal()) {
                    this.movement.appearInFront(player);
                } else {
                    this.movement.teleportBehind(player);
                }
            } else if (action.startsWith("отой")) {
                this.movement.pauseFollow(player, 1200);
            } else if (action.startsWith("подар")) {
                this.knocker.getItems().aiGift(player);
            } else if (action.startsWith("защит")) {
                this.knocker.getGuard().help(player);
            } else if (action.startsWith("смех")) {
                this.knocker.playAction("laugh");
            } else if (action.startsWith("смущ")) {
                this.knocker.playAction("shy");
            }
        }
    }

    private void doAction(KnockerMessages.Action action, PlayerEntity player) {
        switch (action) {
            case TELEPORT_BEHIND:
                this.movement.teleportBehind(player);
                break;
            case FLASH_BEHIND:
                this.movement.flashBehind(player, 30);
                break;
            case APPEAR_IN_FRONT:
                this.movement.appearInFront(player);
                break;
            case BREATH:
                this.knocker.playSoundFor(player, ModSounds.BREATH, 0.8F, 1.0F);
            case NONE:
        }
    }

    private void remember(PlayerEntity player, String playerMessage, String reply) {
        UUID id = player.getUuid();
        KnockerMemoryStore.addMessage(id, "user", playerMessage);
        KnockerMemoryStore.addMessage(id, "assistant", reply);
        List<String[]> old = KnockerMemoryStore.takeOldestIfLong(id);
        MinecraftServer server = player.getServer();
        if (old != null && server != null && KnockerConfig.useExternalAI() && AiClient.allowedToSend()) {
            KnockerAI.summarize(old, KnockerMemoryStore.diary(id)).whenComplete((facts, error) -> {
                if (facts != null && !facts.isEmpty()) {
                    server.execute(() -> KnockerMemoryStore.addDiary(id, facts));
                }

                if (error != null) {
                    AiKnocker.LOGGER.warn("Не удалось записать дневник: {}", error.getMessage());
                }
            });
        }
    }

    public void say(PlayerEntity player, String text) {
        if (text != null && !text.isBlank()) {
            List<String> parts = this.humanize(player, text);
            this.sendNow(player, parts.get(0));

            for (int i = 1; i < parts.size(); i++) {
                this.queue.addLast(new KnockerChat.Outgoing(player, parts.get(i), 15 + this.random.nextInt(25)));
            }
        }
    }

    /** Sends a model-written line: already in the right language and grammatical gender. */
    public void sayAi(PlayerEntity player, String text) {
        if (text != null && !text.isBlank()) {
            String t = text.trim();
            if (!isShouting(t) && this.knocker.getPhase().ordinal() <= KnockerPhase.CURIOUS.ordinal()) {
                t = lowerFirst(t);
            }
            this.sendNow(player, t);
        }
    }

    public void sayLater(PlayerEntity player, String text, int delay) {
        if (text != null && !text.isBlank()) {
            player.sendMessage(Text.literal("§8Кнокер печатает..."), true);
            List<String> parts = this.humanize(player, text);
            this.queue.addLast(new KnockerChat.Outgoing(player, parts.get(0), delay));

            for (int i = 1; i < parts.size(); i++) {
                this.queue.addLast(new KnockerChat.Outgoing(player, parts.get(i), 15 + this.random.nextInt(25)));
            }
        }
    }

    public void sayRandomPhrase(PlayerEntity player) {
        if (player != null) {
            String recall = this.random.nextInt(3) == 0 ? this.knocker.getQuestions().recall(player) : null;
            if (recall != null && !this.brain.saidRecently(recall)) {
                this.say(player, recall);
            } else {
                int ph = this.knocker.getPhase().ordinal();
                if (FLIRT[ph] != null && this.random.nextInt(100) < FLIRT_CHANCE[ph]) {
                    String f = this.brain.pick(FLIRT[ph]);
                    if (!this.brain.saidRecently(f)) {
                        this.say(player, f);
                        return;
                    }
                }

                String[] phrases = KnockerMessages.getRandomPhrases(this.knocker.getPhase().ordinal());
                this.say(player, this.brain.pick(phrases));
            }
        }
    }

    public void tick() {
        KnockerChat.Outgoing next = this.queue.peekFirst();
        if (next == null) {
            this.queueTimer = 0;
        } else if (++this.queueTimer >= next.delay()) {
            this.queue.pollFirst();
            this.queueTimer = 0;
            if (!next.player().isRemoved()) {
                this.sendNow(next.player(), next.text());
            }
        }
    }

    public String displayName(PlayerEntity player) {
        if (this.knocker.getPhase().ordinal() >= KnockerPhase.ATTACHED.ordinal()) {
            String his = KnockerMemoryStore.facts(player.getUuid()).get("his_name");
            if (his != null && !his.isBlank()) {
                return his;
            }
        }

        return "Кнокер";
    }

    private void sendNow(PlayerEntity player, String text) {
        this.lastSpokeTick = this.knocker.tickCounter;
        this.brain.noteSaid(text);
        boolean human = KnockerConfig.chatStyle.equals("human");
        KnockerPhase phase = this.knocker.getPhase();
        if (human) {
            int color = KnockerThoughts.color(phase);
            player.sendMessage(
                Text.literal("<" + this.displayName(player) + "> ")
                    .append(Text.literal(text).styled(s -> s.withColor(color))),
                false
            );
        } else {
            int color = KnockerThoughts.color(phase);
            player.sendMessage(
                Text.literal("§c[" + this.displayName(player) + "] ")
                    .append(Text.literal(text).styled(s -> s.withColor(color))),
                false
            );
        }

        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.contains("хе-хе") && !lower.contains("ха-ха") && !lower.contains("хи-хи")) {
            if (isShouting(text) && phase.ordinal() >= KnockerPhase.OBSESSION.ordinal()) {
                this.knocker.playAction("scream");
            } else if (text.trim().endsWith("?") && phase.ordinal() >= KnockerPhase.OBSESSION.ordinal() && this.random.nextInt(6) == 0) {
                this.knocker.playAction("head_tilt");
            }
        } else {
            this.knocker.playAction("laugh");
        }

        if (!lower.contains("хе-хе") && !lower.contains("ха-ха") && !lower.contains("хи-хи")) {
            if (lower.contains("тук")) {
                this.knocker.playSoundFor(player, ModSounds.KNOCK, 0.6F, 1.0F);
            } else if (isShouting(text) && phase == KnockerPhase.PARANOIA && this.random.nextInt(10) < 3) {
                this.knocker.playSoundFor(player, ModSounds.SCREAM, 0.35F, 1.0F);
            } else if (phase.ordinal() <= KnockerPhase.CURIOUS.ordinal() && this.random.nextInt(8) == 0) {
                this.knocker.playSoundFor(player, ModSounds.WHISPER, 0.35F, 0.9F + this.random.nextFloat() * 0.2F);
            }
        } else {
            boolean distorted = phase == KnockerPhase.PARANOIA && this.random.nextInt(3) == 0;
            this.knocker.playSoundFor(player, distorted ? ModSounds.LAUGH_DISTORTED : ModSounds.LAUGH, 0.6F, 1.0F);
        }
    }

    private List<String> humanize(PlayerEntity player, String text) {
        List<String> parts = new ArrayList<>();
        if (KnockerConfig.chatStyle.equals("human") && !text.isBlank()) {
            boolean shouting = isShouting(text);
            KnockerPhase phase = this.knocker.getPhase();
            String t = text.trim();
            if (!shouting && phase.ordinal() <= KnockerPhase.ATTACHED.ordinal()) {
                t = lowerFirst(t);
            }

            if (t.endsWith(".") && !t.endsWith("..") && this.random.nextInt(10) < 6) {
                t = t.substring(0, t.length() - 1);
            }

            t = KnockerStyle.apply(t, player.getUuid(), phase, shouting);
            t = KnockerGender.adapt(t, player.getUuid());
            int split = t.indexOf("... ");
            if (split > 3 && t.length() > 20 && this.random.nextInt(10) < 4) {
                parts.add(t.substring(0, split + 3));
                String rest = t.substring(split + 4).trim();
                parts.add(shouting ? rest : lowerFirst(rest));
            } else {
                parts.add(t);
            }

            return parts;
        } else {
            parts.add(KnockerGender.adapt(text, player.getUuid()));
            return parts;
        }
    }

    private static String lowerFirst(String s) {
        if (s.isEmpty()) {
            return s;
        } else {
            return s.length() > 1 && Character.isUpperCase(s.charAt(1)) ? s : s.substring(0, 1).toLowerCase(Locale.ROOT) + s.substring(1);
        }
    }

    private static boolean isShouting(String text) {
        int upper = 0;

        for (int i = 0; i < text.length(); i++) {
            if (Character.isUpperCase(text.charAt(i))) {
                upper++;
            }
        }

        return upper >= 6;
    }

    public KnockerBrain getBrain() {
        return this.brain;
    }

    private static record Outgoing(PlayerEntity player, String text, int delay) {
    }
}
