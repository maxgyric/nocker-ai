package com.theneru.knocker.ai;

import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.entity.KnockerNav;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

/**
 * Working memory between replies: actions and their real outcomes, short notes about
 * what just happened, the conversation language, and which dimensions Knocker has
 * personally visited (as opposed to merely knowing they exist).
 */
public final class KnockerMind {
    private static final int NOTE_TTL = 20 * 60 * 3;

    private record Note(String text, int tick) {
    }

    private final KnockerEntity knocker;
    private final Deque<ActionRecord> actions = new ArrayDeque<>();
    private final Deque<Note> notes = new ArrayDeque<>();
    private final Set<String> visitedDims = new LinkedHashSet<>();
    private final EmotionState emotions = new EmotionState();
    private final Personality personality = new Personality();
    private final PlaceMemory places = new PlaceMemory();
    private final Deque<String> autobiography = new ArrayDeque<>();
    private final ItemMemory items = new ItemMemory();
    private int conversations = 0;
    private int giftsReceived = 0;
    private long firstDay = -1L;
    private final long[] phaseStartDay = new long[6];
    private Lang lang = Lang.RU;
    private Boolean wasNight = null;

    public KnockerMind(KnockerEntity knocker) {
        this.knocker = knocker;
    }

    public Lang lang() {
        return lang;
    }

    public EmotionState emotions() {
        return emotions;
    }

    public Personality personality() {
        return personality;
    }

    public PlaceMemory places() {
        return places;
    }

    public ItemMemory items() {
        return items;
    }

    /** Records a thing Knocker now keeps, with where it came from. */
    public void rememberItem(net.minecraft.item.ItemStack stack, String origin) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        String biome = knocker.getWorld().getBiome(knocker.getBlockPos()).getKey().map(k -> k.getValue().getPath()).orElse("");
        items.add(net.minecraft.registry.Registries.ITEM.getId(stack.getItem()).toString(), stack.getName().getString(),
            stack.getCount(), origin, day(), biome, ItemMemory.IN_CHEST);
    }

    public void onGiftReceived() {
        giftsReceived++;
    }

    // ------------------------------------------------------------------ phase milestones

    /**
     * Experiences a phase needs before Knocker can move on to the next one. Obsession points still
     * accumulate, but stop just below the next threshold until these are lived through.
     *
     * @param target phase ordinal Knocker would enter (1..5)
     */
    public boolean milestoneMet(int target) {
        long days = firstDay < 0 ? 0 : day() - firstDay;
        long inPhase = day() - phaseStartDay[Math.max(0, target - 1)];
        double trust = personality.get(Personality.Trait.TRUST);
        return switch (target) {
            case 1 -> conversations >= 3 || days >= 2;
            case 2 -> conversations >= 10 && (giftsReceived >= 1 || places.all().size() >= 2 || items.kept() >= 1);
            case 3 -> trust >= 40 && items.kept() >= 3 && conversations >= 25;
            case 4 -> inPhase >= 2 && autobiography.size() >= 4 && places.all().size() >= 3;
            case 5 -> inPhase >= 3;
            default -> true;
        };
    }

    /** Human-readable list of what is still missing for the next phase (for /knockerstate). */
    public String nextMilestone(int current) {
        int target = current + 1;
        if (target > 5) {
            return "это последняя фаза";
        }
        long days = firstDay < 0 ? 0 : day() - firstDay;
        long inPhase = day() - phaseStartDay[current];
        List<String> need = new ArrayList<>();
        switch (target) {
            case 1 -> {
                if (conversations < 3 && days < 2) need.add("поговорить ещё " + (3 - conversations) + " раз(а) или провести рядом ещё " + (2 - days) + " дн.");
            }
            case 2 -> {
                if (conversations < 10) need.add("разговоров: " + conversations + "/10");
                if (giftsReceived < 1 && places.all().size() < 2 && items.kept() < 1) need.add("подарок, своя вещь или ещё одно памятное место");
            }
            case 3 -> {
                if (personality.get(Personality.Trait.TRUST) < 40) need.add("доверие: " + Math.round(personality.get(Personality.Trait.TRUST)) + "/40");
                if (items.kept() < 3) need.add("своих вещей: " + items.kept() + "/3");
                if (conversations < 25) need.add("разговоров: " + conversations + "/25");
            }
            case 4 -> {
                if (inPhase < 2) need.add("дней в этой фазе: " + inPhase + "/2");
                if (autobiography.size() < 4) need.add("событий его истории: " + autobiography.size() + "/4");
                if (places.all().size() < 3) need.add("памятных мест: " + places.all().size() + "/3");
            }
            case 5 -> {
                if (inPhase < 3) need.add("дней в этой фазе: " + inPhase + "/3");
            }
            default -> {
            }
        }
        return need.isEmpty() ? "всё прожито — дальше решат очки" : String.join(", ", need);
    }

    public List<String> autobiography() {
        return List.copyOf(autobiography);
    }

    private long nowSec() {
        return knocker.getWorld().getTime() / 20L;
    }

    public long day() {
        return knocker.getWorld().getTimeOfDay() / 24000L + 1L;
    }

    /** Strengthen an emotion with a reason that the model and the player can see. */
    public void feel(Emotion e, double amount, String cause) {
        emotions.feel(e, amount, cause, nowSec());
    }

    /** A line of Knocker's own life story (things he did, realised or went through). */
    public void autobio(String text) {
        autobiography.addLast("день " + day() + ": " + text);
        while (autobiography.size() > 30) {
            autobiography.removeFirst();
        }
    }

    public void rememberPlace(String name, net.minecraft.util.math.BlockPos pos, String event, int importance) {
        places.remember(name, WorldSnapshot.dimensionName(knocker.getWorld().getRegistryKey()), pos, day(), event, importance);
    }

    /** After every exchange in chat: trust and openness grow slowly from real conversations. */
    public void onConversation(boolean rude) {
        conversations++;
        if (rude) {
            personality.shift(Personality.Trait.TRUST, -1.5);
        } else {
            personality.shift(Personality.Trait.TRUST, 0.3);
            personality.shift(Personality.Trait.OPENNESS, 0.25);
        }
    }

    public void onPhaseUp(com.theneru.knocker.util.KnockerPhase phase) {
        phaseStartDay[phase.ordinal()] = day();
        feel(Emotion.SURPRISE, 0.5, "я меняюсь: " + PhaseProfile.of(phase).title.toLowerCase());
        feel(Emotion.DOUBT, 0.3, "не понимаю, что со мной происходит");
        personality.shift(Personality.Trait.SELF_AWARENESS, 8);
        autobio("я стал другим — началась фаза «" + PhaseProfile.of(phase).title + "»");
    }

    public Lang updateLang(String playerText) {
        Lang forced = Lang.fromConfig(com.theneru.knocker.KnockerConfig.replyLanguage, null);
        lang = forced != null ? forced : Lang.detect(playerText, lang);
        return lang;
    }

    public void note(String text) {
        notes.addLast(new Note(text, knocker.tickCounter));
        while (notes.size() > 5) {
            notes.removeFirst();
        }
    }

    public ActionRecord record(ActionRecord r) {
        if (r.status() == ActionRecord.Status.DONE) {
            personality.shift(Personality.Trait.CONFIDENCE, 0.5);
        } else if (r.status() == ActionRecord.Status.FAILED) {
            personality.shift(Personality.Trait.CONFIDENCE, -0.5);
            feel(Emotion.IRRITATED, 0.15, "не получилось: " + r.detail());
        }
        actions.addLast(r);
        while (actions.size() > 6) {
            actions.removeFirst();
        }
        return diag(r);
    }

    private static ActionRecord diag(ActionRecord r) {
        AiDiagnostics.lastAction = r.action.id + (r.target.isEmpty() ? "" : " " + r.target);
        AiDiagnostics.lastActionResult = r.status().ru + (r.detail().isEmpty() ? "" : ": " + r.detail());
        return r;
    }

    public String visitedDimensions() {
        return visitedDims.isEmpty() ? "пока только здесь" : String.join(", ", visitedDims);
    }

    /** Lines for the СЕЙЧАС block of the prompt. */
    public List<String> contextLines(int now) {
        List<String> out = new ArrayList<>();
        for (ActionRecord r : actions) {
            if (now - r.updatedTick() < 20 * 60 * 5) {
                out.add("Твоё действие: " + r.describe());
            }
        }
        for (Note n : notes) {
            if (now - n.tick() < NOTE_TTL) {
                out.add(n.text());
            }
        }
        return out;
    }

    /** Called once a second: follows running actions to their real result. */
    public void tick(PlayerEntity player) {
        if (knocker.tickCounter % 20 != 0) {
            return;
        }
        String dim = WorldSnapshot.dimensionName(knocker.getWorld().getRegistryKey());
        if (visitedDims.add(dim) && visitedDims.size() > 1) {
            feel(Emotion.SURPRISE, 0.6, "я впервые оказался в мире «" + dim + "»");
            feel(Emotion.CURIOUS, 0.5, "новый мир: " + dim);
            personality.shift(Personality.Trait.CURIOSITY, 3);
            personality.shift(Personality.Trait.CONFIDENCE, 2);
            rememberPlace("первые шаги в мире «" + dim + "»", knocker.getBlockPos(), "впервые попал сюда", 4);
            autobio("впервые побывал в мире «" + dim + "»");
        }
        if (firstDay < 0) {
            firstDay = day();
            int p = knocker.getPhase().ordinal();
            for (int i = 0; i <= p; i++) {
                phaseStartDay[i] = day();
            }
        }
        tickFeelings(player);
        KnockerNav.Mode mode = knocker.getNav().getMode();
        for (ActionRecord r : actions) {
            if (r.status() != ActionRecord.Status.RUNNING) {
                continue;
            }
            int now = knocker.tickCounter;
            switch (r.action) {
                case COME -> {
                    if (mode != KnockerNav.Mode.COME) {
                        boolean near = player != null && WorldSnapshot.sameDimension(knocker, player) && knocker.distanceTo(player) <= 7.5F;
                        diag(r.set(near ? ActionRecord.Status.DONE : ActionRecord.Status.FAILED, near ? "дошёл до игрока" : "не смог дойти", now));
                    }
                }
                case FOLLOW -> {
                    if (mode != KnockerNav.Mode.FOLLOW) {
                        diag(r.set(ActionRecord.Status.DONE, "перестал идти следом", now));
                    }
                }
                case STAY -> {
                    if (mode != KnockerNav.Mode.STAY) {
                        diag(r.set(ActionRecord.Status.DONE, "больше не ждёт на месте", now));
                    }
                }
                case GO_HOME -> {
                    if (mode != KnockerNav.Mode.HOME) {
                        diag(r.set(ActionRecord.Status.DONE, "дошёл до дома или прекратил", now));
                    }
                }
                case ESCORT -> {
                    if (mode != KnockerNav.Mode.ESCORT) {
                        diag(r.set(ActionRecord.Status.DONE, "провёл или прекратил", now));
                    }
                }
                case HOLD_HAND -> {
                    if (mode != KnockerNav.Mode.HAND) {
                        diag(r.set(ActionRecord.Status.DONE, "отпустил руку", now));
                    }
                }
                case GIVE_SPACE -> {
                    if (now - r.startedTick > 60) {
                        diag(r.set(ActionRecord.Status.DONE, "отошёл в сторону", now));
                    }
                }
                default -> {
                }
            }
        }
    }

    private void tickFeelings(PlayerEntity player) {
        emotions.tick(1.0);
        int p = knocker.getPhase().ordinal();
        // Story floors: every phase brings more self-awareness, memories and supernatural pressure.
        personality.atLeast(Personality.Trait.SELF_AWARENESS, p * 15.0);
        personality.atLeast(Personality.Trait.MEMORY_RECOVERY, p * 12.0);
        personality.atLeast(Personality.Trait.TRUST, new double[]{0, 5, 15, 25, 25, 20}[p]);
        personality.atLeast(Personality.Trait.SUPERNATURAL, new double[]{20, 22, 25, 35, 65, 80}[p]);
        if (knocker.tickCounter % 1200 != 0) {
            return;
        }
        boolean night = knocker.getWorld().isNight();
        if (wasNight != null && night && !wasNight) {
            if (p >= com.theneru.knocker.util.KnockerPhase.OBSESSION.ordinal()) {
                feel(Emotion.ANXIOUS, 0.25, "опустилась ночь, и потустороннее во мне сильнее");
            } else {
                feel(Emotion.CALM, 0.2, "ночь — моё время");
            }
        } else if (wasNight != null && !night && wasNight) {
            feel(Emotion.HOPE, 0.15, "рассвет");
        }
        wasNight = night;
        if (knocker.getWorld().isThundering()) {
            feel(Emotion.FEAR, 0.2, "гроза");
        }
        if (knocker.isTouchingWater()) {
            feel(Emotion.FEAR, 0.35, "вода — я боюсь воды");
        }
        if (player != null && knocker.getObsessionPoints() < 20 && places.all().isEmpty()
            && WorldSnapshot.sameDimension(knocker, player) && knocker.distanceTo(player) < 48.0F) {
            rememberPlace("место, где я впервые увидел игрока", knocker.getBlockPos(), "первая встреча", 4);
        }
    }

    public void writeNbt(NbtCompound nbt) {
        NbtList list = new NbtList();
        for (String d : visitedDims) {
            list.add(NbtString.of(d));
        }
        NbtCompound mind = new NbtCompound();
        mind.put("VisitedDims", list);
        mind.putString("Lang", lang.name());
        emotions.write(mind);
        personality.write(mind);
        places.write(mind);
        items.write(mind);
        mind.putInt("Talks", conversations);
        mind.putInt("Gifts", giftsReceived);
        mind.putLong("FirstDay", firstDay);
        mind.putLongArray("PhaseStart", phaseStartDay);
        NbtList bio = new NbtList();
        for (String b : autobiography) {
            bio.add(NbtString.of(b));
        }
        mind.put("Autobiography", bio);
        nbt.put("KnockerMind", mind);
    }

    public void readNbt(NbtCompound nbt) {
        if (!nbt.contains("KnockerMind")) {
            return;
        }
        NbtCompound mind = nbt.getCompound("KnockerMind");
        visitedDims.clear();
        NbtList list = mind.getList("VisitedDims", NbtElement.STRING_TYPE);
        for (int i = 0; i < list.size(); i++) {
            visitedDims.add(list.getString(i));
        }
        emotions.read(mind);
        personality.read(mind);
        places.read(mind);
        items.read(mind);
        conversations = mind.getInt("Talks");
        giftsReceived = mind.getInt("Gifts");
        firstDay = mind.contains("FirstDay") ? mind.getLong("FirstDay") : -1L;
        long[] ps = mind.getLongArray("PhaseStart");
        System.arraycopy(ps, 0, phaseStartDay, 0, Math.min(ps.length, phaseStartDay.length));
        autobiography.clear();
        NbtList bio = mind.getList("Autobiography", NbtElement.STRING_TYPE);
        for (int i = 0; i < bio.size(); i++) {
            autobiography.addLast(bio.getString(i));
        }
        try {
            lang = Lang.valueOf(mind.getString("Lang"));
        } catch (IllegalArgumentException e) {
            lang = Lang.RU;
        }
    }
}
