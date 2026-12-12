package com.theneru.knocker.ai;

import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.KnockerMemoryStore;
import com.theneru.knocker.entity.KnockerBrain;
import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.entity.KnockerGender;
import com.theneru.knocker.entity.KnockerMood;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;

/** Reads the live game into a {@link PromptContext} and {@link PlanRules.Facts}. Server thread only. */
public final class ContextFactory {
    private static final int[] PHASE_START = {0, 100, 250, 400, 600, 800, 1000};

    private ContextFactory() {
    }

    /** Verbatim chat window: as much recent conversation as the context size allows. */
    public static List<String[]> window(PlayerEntity player) {
        int ctx = KnockerConfig.aiNumCtx;
        int maxMessages = ctx >= 16384 ? 80 : ctx >= 8192 ? 40 : 16;
        // ~3 characters per token for Cyrillic; leave room for the persona, facts and the answer.
        int maxChars = Math.max(1500, (ctx - 2600 - KnockerConfig.aiMaxTokens) * 3);
        return KnockerMemoryStore.window(player.getUuid(), maxMessages, maxChars);
    }

    public static PromptContext build(KnockerEntity k, PlayerEntity player, KnockerMind mind) {
        int phase = k.getPhase().ordinal();
        int pts = k.getObsessionPoints();
        double frac = (double) (pts - PHASE_START[phase]) / Math.max(1, PHASE_START[phase + 1] - PHASE_START[phase]);
        String stage = frac < 0.34 ? "начало фазы" : frac < 0.67 ? "середина фазы" : "конец фазы";

        Personality pers = mind.personality();
        double revealScore = (pers.get(Personality.Trait.OPENNESS) + pers.get(Personality.Trait.MEMORY_RECOVERY)) / 2.0;
        String reveal = revealScore < 25 ? "почти ничего не рассказывай, только смутные намёки"
            : revealScore < 50 ? "делись обрывками воспоминаний, если спросят"
            : "можешь рассказывать о прошлом связно, если об этом заходит речь";

        boolean inGroup = k.getChat().groupActive(player);
        List<String> now = new ArrayList<>(WorldSnapshot.capture(k, player));
        for (PlayerEntity other : k.getChat().othersNear(player)) {
            now.add("Рядом другой игрок: " + playerName(k, other) + ", " + Math.round(k.distanceTo(other)) + " блоков от тебя"
                + " (вы разговаривали " + KnockerMemoryStore.historySize(other.getUuid()) / 2 + " раз).");
        }
        now.add("Твоё состояние: " + moodLine(k.getMood()) + "; " + mind.emotions().describe());
        now.addAll(mind.contextLines(k.tickCounter));

        List<String> key = keyFacts(k, player, mind);
        List<String[]> history = window(player);
        if (inGroup) {
            java.util.Set<String> names = new java.util.LinkedHashSet<>(k.getChat().getGroup().speakers(k.tickCounter, com.theneru.knocker.entity.KnockerChat.GROUP_WINDOW));
            for (PlayerEntity other : k.getChat().othersNear(player)) {
                names.add(playerName(k, other));
            }
            names.add(playerName(k, player));
            key.add(0, "в разговоре несколько игроков (" + String.join(", ", names) + "); последним написал(а) "
                + playerName(k, player) + " — отвечай именно ему или ей, не путай, кто что сказал, к остальным можно обращаться по имени");
            history = k.getChat().getGroup().window(
                KnockerConfig.aiNumCtx >= 8192 ? 40 : 16, Math.max(1500, (AiClient.numCtx() - 2600 - KnockerConfig.aiMaxTokens) * 3),
                k.tickCounter, com.theneru.knocker.entity.KnockerChat.GROUP_WINDOW
            );
        }
        return new PromptContext(
            phase, stage, playerName(k, player), genderRule(player), mind.lang(), pers.describe(), reveal,
            memory(k, player, mind), now, key, topicAnswers(k, player, mind), KnockerMemoryStore.summary(player.getUuid()), history
        );
    }

    /** Factual answers for questions about Knocker's whereabouts, his travels and the time of day. */
    static java.util.Map<Understanding.Topic, String> topicAnswers(KnockerEntity k, PlayerEntity player, KnockerMind mind) {
        java.util.Map<Understanding.Topic, String> m = new java.util.EnumMap<>(Understanding.Topic.class);
        String biome = k.getWorld().getBiome(k.getBlockPos()).getKey().map(x -> x.getValue().getPath()).orElse("?");
        if (k.isAway()) {
            m.put(Understanding.Topic.WHERE_KNOCKER, "нет, ты не рядом: ты далеко, бродишь сам по себе");
        } else if (!WorldSnapshot.sameDimension(k, player)) {
            m.put(Understanding.Topic.WHERE_KNOCKER, "нет, ты не рядом: ты в другом измерении — " + WorldSnapshot.dimensionName(k.getWorld().getRegistryKey()));
        } else {
            int d = Math.round(k.distanceTo(player));
            String near = d <= 4 ? "да, ты совсем рядом" : d <= 16 ? "ты недалеко" : d <= 48 ? "ты на расстоянии, не совсем рядом" : "нет, ты НЕ рядом, ты далеко";
            m.put(Understanding.Topic.WHERE_KNOCKER, near + ": примерно " + d + " блоков от игрока, местность — " + biome + (k.canSee(player) ? ", ты видишь игрока" : ", ты не видишь игрока"));
        }
        m.put(Understanding.Topic.KNOCKER_VISITED, "сам ты бывал только в: " + mind.visitedDimensions() + ". Во всех остальных мирах ты НЕ был, только слышал о них");
        long t = player.getWorld().getTimeOfDay() % 24000L;
        m.put(Understanding.Topic.TIME, "сейчас " + (t < 1000 || t >= 23000 ? "рассвет" : t < 11000 ? "день" : t < 13000 ? "вечер" : "ночь"));
        return m;
    }

    /** Short facts repeated at the very end of the request, where a small model attends most. */
    static List<String> keyFacts(KnockerEntity k, PlayerEntity player, KnockerMind mind) {
        List<String> f = new ArrayList<>();
        if (k.isAway()) {
            f.add("ты сейчас далеко, бродишь сам по себе — ты НЕ рядом с игроком");
        } else if (!WorldSnapshot.sameDimension(k, player)) {
            f.add("ты в другом измерении (" + WorldSnapshot.dimensionName(k.getWorld().getRegistryKey()) + ") — ты НЕ рядом с игроком");
        } else {
            int d = Math.round(k.distanceTo(player));
            String how = d <= 4 ? "совсем рядом" : d <= 16 ? "недалеко" : d <= 48 ? "на расстоянии" : "далеко, НЕ рядом";
            f.add("ты в " + d + " блоках от игрока (" + how + ")" + (k.canSee(player) ? ", видишь его" : ", не видишь его"));
        }
        f.add("лично ты бывал только в: " + mind.visitedDimensions());
        int talks = KnockerMemoryStore.historySize(player.getUuid()) / 2;
        f.add(talks <= 1
            ? "с " + playerName(k, player) + " ты разговариваешь впервые — общих воспоминаний с ним или с ней нет, не выдумывай их"
            : "с " + playerName(k, player) + " вы уже разговаривали " + talks + " раз; общие воспоминания — только из памяти и истории разговора");
        long t = player.getWorld().getTimeOfDay() % 24000L;
        f.add("сейчас " + (t < 1000 || t >= 23000 ? "рассвет" : t < 11000 ? "день" : t < 13000 ? "вечер" : "ночь"));
        return f;
    }

    public static PlanRules.Facts facts(KnockerEntity k, PlayerEntity player, KnockerMind mind) {
        boolean same = WorldSnapshot.sameDimension(k, player);
        boolean hostile = !player.getWorld().getOtherEntities(player, player.getBoundingBox().expand(16.0), e -> e instanceof Monster && e.isAlive()).isEmpty();
        return new PlanRules.Facts(
            k.getPhase().ordinal(), same, same ? k.distanceTo(player) : Float.MAX_VALUE, k.isAway(), k.getMood().isSulking(),
            mind.personality().get(Personality.Trait.TRUST), k.getHomePos() != null, hostile, k.getEnding().isActive()
        );
    }

    private static List<String> memory(KnockerEntity k, PlayerEntity player, KnockerMind mind) {
        List<String> out = new ArrayList<>();
        Map<String, String> facts = KnockerMemoryStore.facts(player.getUuid());
        if (facts.containsKey("his_name")) {
            out.add("игрок зовёт ТЕБЯ «" + facts.get("his_name") + "» — это твоё прозвище, не имя игрока");
        }
        KnockerBrain brain = k.getChat().getBrain();
        if (!brain.getLikes().isEmpty()) {
            out.add("игрок любит: " + String.join(", ", brain.getLikes()));
        }
        if (facts.containsKey("others")) {
            out.add("игрок упоминал других людей: " + facts.get("others"));
        }
        int nights = k.getObserver().getNightsSlept();
        if (nights > 0) {
            out.add("игрок ночевал здесь " + nights + " раз");
        }
        out.add("лично ты бывал: " + mind.visitedDimensions() + " (о других мирах ты только слышал)");
        for (String p : mind.places().describe(WorldSnapshot.dimensionName(player.getWorld().getRegistryKey()), player.getBlockPos(), 5)) {
            out.add("место: " + p);
        }
        String coll = mind.items().collections();
        if (!coll.isEmpty()) {
            out.add("в твоей скрине хранится: " + coll);
        }
        List<ItemMemory.Entry> things = mind.items().all();
        for (ItemMemory.Entry e : things.subList(Math.max(0, things.size() - 4), things.size())) {
            out.add("вещь: " + e.describe());
        }
        if (!k.getItems().hasStash()) {
            out.add("своей скрини у тебя пока нет");
        }
        List<String> bio = mind.autobiography();
        for (String b : bio.subList(Math.max(0, bio.size() - 6), bio.size())) {
            out.add("твоя история: " + b);
        }
        List<String> events = k.getEvents();
        for (String e : events.subList(Math.max(0, events.size() - 6), events.size())) {
            out.add("событие " + e.replace("она ", "игрок ").replace("её", "игрока").replace("ей ", "игроку "));
        }
        List<String> diary = KnockerMemoryStore.diary(player.getUuid());
        for (String f : diary.subList(Math.max(0, diary.size() - 12), diary.size())) {
            out.add("из дневника: " + f);
        }
        if (events.isEmpty() && diary.isEmpty() && KnockerMemoryStore.historySize(player.getUuid()) < 4) {
            out.add("вы почти не знакомы, общих воспоминаний нет — не выдумывай их");
        }
        return out;
    }

    /** The name this player goes by: told to Knocker, else the account name. Never another player's name. */
    public static String playerName(KnockerEntity knocker, PlayerEntity player) {
        String told = KnockerMemoryStore.facts(player.getUuid()).get("name");
        if (told != null && !told.isBlank()) {
            return told;
        }
        String brain = knocker.getChat().getBrain().getPlayerName();
        // The brain keeps a single name; it belongs to the chosen player only.
        if (brain != null && knocker.isChosen(player)) {
            return brain;
        }
        return player.getName().getString();
    }

    private static String genderRule(PlayerEntity player) {
        return switch (KnockerGender.get(player.getUuid())) {
            case FEMALE -> "Это девушка — говори с ней в женском роде.";
            case MALE -> "Это парень — говори с ним в мужском роде.";
            default -> "Пол игрока неизвестен — избегай родовых окончаний.";
        };
    }

    private static String moodLine(KnockerMood mood) {
        if (mood.isSulking()) {
            return "ты обижен на игрока и отвечаешь коротко и холодно, пока он не извинится";
        }
        String line = mood.aiLine();
        if (line.isEmpty()) {
            return "спокоен";
        }
        return line.replace("Настроение сейчас: ", "").replace("она говорила о других", "игрок говорил о других").replace("с ней", "с игроком").replace("на неё", "на игрока");
    }
}
