package com.theneru.knocker.entity;

import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerPhase;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.item.Items;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.Vec3d;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.stat.ServerStatHandler;
import net.minecraft.stat.Stats;
import net.minecraft.world.Heightmap.Type;

public class KnockerObserver {
    private static final Map<KnockerObserver.Event, String[][]> LINES = new EnumMap<>(KnockerObserver.Event.class);
    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private final KnockerEntity knocker;
    private final KnockerChat chat;
    private final Random random = new Random();
    private int nightsSlept = 0;
    private long lastLogoutMillis = 0L;
    private final List<KnockerObserver.Quote> quotes = new ArrayList<>();
    private UUID trackedPlayer = null;
    private int baseWalk;
    private int lastDiamonds;
    private int lastTorches;
    private int lastKills;
    private int lastDeaths;
    private boolean wasSleeping;
    private boolean wasInCave;
    private boolean afkSaid;
    private float fallPeak = 0.0F;
    private int sprintTicks = 0;
    private int stillTicks = 0;
    private int ghostSteps = 0;
    private Vec3d lastPos = null;
    private final Map<KnockerObserver.Event, Integer> nextAllowed = new EnumMap<>(KnockerObserver.Event.class);
    private int nextAnyTick = 0;
    private int nextAmbientTick = 6000;

    private static int cooldown(KnockerObserver.Event e) {
        return switch (e) {
            case DIAMOND, TORCH, CAVE -> 6000;
            case KILL -> 2400;
            default -> 0;
            case FALL -> 1200;
            case RUN -> 3600;
        };
    }

    public KnockerObserver(KnockerEntity knocker, KnockerChat chat) {
        this.knocker = knocker;
        this.chat = chat;
    }

    public void tick(ServerPlayerEntity player) {
        int now = this.knocker.tickCounter;
        if (!player.getUuid().equals(this.trackedPlayer)) {
            this.startSession(player);
        } else {
            boolean sleeping = player.isSleeping();
            if (sleeping && !this.wasSleeping) {
                this.nightsSlept++;
                this.fire(player, KnockerObserver.Event.SLEEP);
            }

            this.wasSleeping = sleeping;
            if (!player.isOnGround()) {
                this.fallPeak = Math.max(this.fallPeak, player.fallDistance);
            } else {
                if (this.fallPeak > 5.0F && !player.isTouchingWater() && !player.isCreative()) {
                    this.fire(player, KnockerObserver.Event.FALL);
                }

                this.fallPeak = 0.0F;
            }

            this.sprintTicks = player.isSprinting() ? this.sprintTicks + 1 : 0;
            if (this.sprintTicks == 120) {
                this.fire(player, KnockerObserver.Event.RUN);
            }

            Vec3d pos = player.getPos();
            if (this.lastPos != null && pos.squaredDistanceTo(this.lastPos) < 0.0025) {
                this.stillTicks++;
            } else {
                this.stillTicks = 0;
                this.afkSaid = false;
            }

            this.lastPos = pos;
            if (this.stillTicks > 1800 && !this.afkSaid && !sleeping) {
                this.afkSaid = true;
                if (this.knocker.getPhase() == KnockerPhase.WATCHER) {
                    this.ghostSteps = 3;
                } else {
                    this.fire(player, KnockerObserver.Event.AFK);
                }
            }

            if (this.ghostSteps > 0 && now % 12 == 0) {
                this.ghostSteps--;
                double rad = Math.toRadians((double)player.getYaw());
                this.knocker
                    .getWorld()
                    .playSound(
                        null,
                        player.getX() + Math.sin(rad) * 3.0,
                        player.getY(),
                        player.getZ() - Math.cos(rad) * 3.0,
                        ModSounds.STEP,
                        SoundCategory.HOSTILE,
                        0.6F,
                        1.0F
                    );
            }

            if (now % 40 == 0) {
                ServerStatHandler stats = player.getStatHandler();
                int diamonds = stats.getStat(Stats.MINED, Blocks.DIAMOND_ORE)
                    + stats.getStat(Stats.MINED, Blocks.DEEPSLATE_DIAMOND_ORE);
                if (diamonds > this.lastDiamonds) {
                    this.fire(player, KnockerObserver.Event.DIAMOND);
                }

                this.lastDiamonds = diamonds;
                int torches = stats.getStat(Stats.USED, Items.TORCH);
                if (torches > this.lastTorches) {
                    this.fire(player, KnockerObserver.Event.TORCH);
                }

                this.lastTorches = torches;
                int kills = stats.getStat(Stats.CUSTOM, Stats.MOB_KILLS);
                if (kills > this.lastKills) {
                    this.fire(player, KnockerObserver.Event.KILL);
                }

                this.lastKills = kills;
                int deaths = stats.getStat(Stats.CUSTOM, Stats.DEATHS);
                if (deaths > this.lastDeaths) {
                    this.fire(player, KnockerObserver.Event.DEATH);
                }

                this.lastDeaths = deaths;
                int top = player.getWorld().getTopY(Type.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ());
                boolean inCave = top - player.getBlockY() > 10 && !player.getWorld().isSkyVisible(player.getBlockPos());
                if (inCave && !this.wasInCave) {
                    this.fire(player, KnockerObserver.Event.CAVE);
                }

                this.wasInCave = inCave;
                if (now >= this.nextAmbientTick) {
                    this.nextAmbientTick = now + 6000 + this.random.nextInt(6000);
                    if (this.chat.canSpeakUnprompted(900)) {
                        this.ambient(player, this.walked(stats));
                    }
                }
            }
        }
    }

    private void startSession(ServerPlayerEntity player) {
        this.trackedPlayer = player.getUuid();
        ServerStatHandler stats = player.getStatHandler();
        this.baseWalk = walkStat(stats);
        this.lastDiamonds = stats.getStat(Stats.MINED, Blocks.DIAMOND_ORE)
            + stats.getStat(Stats.MINED, Blocks.DEEPSLATE_DIAMOND_ORE);
        this.lastTorches = stats.getStat(Stats.USED, Items.TORCH);
        this.lastKills = stats.getStat(Stats.CUSTOM, Stats.MOB_KILLS);
        this.lastDeaths = stats.getStat(Stats.CUSTOM, Stats.DEATHS);
        this.wasSleeping = player.isSleeping();
        this.wasInCave = false;
        this.lastPos = null;
    }

    private static int walkStat(ServerStatHandler stats) {
        return stats.getStat(Stats.CUSTOM, Stats.WALK_ONE_CM) + stats.getStat(Stats.CUSTOM, Stats.SPRINT_ONE_CM);
    }

    private int walked(ServerStatHandler stats) {
        return (walkStat(stats) - this.baseWalk) / 100;
    }

    private void ambient(ServerPlayerEntity player, int walkedBlocks) {
        List<KnockerObserver.Event> kinds = new ArrayList<>();
        if (walkedBlocks >= 300) {
            kinds.add(KnockerObserver.Event.STEPS);
        }

        if (this.nightsSlept >= 2) {
            kinds.add(KnockerObserver.Event.NIGHTS);
        }

        kinds.add(KnockerObserver.Event.CLOCK);
        if (!this.oldQuotes().isEmpty()) {
            kinds.add(KnockerObserver.Event.QUOTE);
        }

        Collections.shuffle(kinds, this.random);

        for (KnockerObserver.Event kind : kinds) {
            boolean said = switch (kind) {
                case STEPS -> this.fire(player, KnockerObserver.Event.STEPS, "{n}", String.valueOf(walkedBlocks));
                case NIGHTS -> this.fire(
                player,
                KnockerObserver.Event.NIGHTS,
                "{n}",
                String.valueOf(this.nightsSlept),
                "{nights}",
                plural((long)this.nightsSlept, "ночь", "ночи", "ночей")
            );
                case CLOCK -> this.fire(player, KnockerObserver.Event.CLOCK, "{time}", clock(System.currentTimeMillis()));
                case QUOTE -> {
                    List<KnockerObserver.Quote> old = this.oldQuotes();
                    KnockerObserver.Quote q = old.get(this.random.nextInt(old.size()));
                    yield this.fire(player, KnockerObserver.Event.QUOTE, "{q}", q.text(), "{ago}", ago(q.time()));
                }
                default -> false;
            };
            if (said) {
                return;
            }
        }
    }

    public void onPlayerLeft() {
        this.lastLogoutMillis = System.currentTimeMillis();
    }

    public void onPlayerReturned(ServerPlayerEntity player) {
        if (this.lastLogoutMillis != 0L) {
            long away = System.currentTimeMillis() - this.lastLogoutMillis;
            long left = this.lastLogoutMillis;
            this.lastLogoutMillis = 0L;
            if (away >= 120000L) {
                this.nextAnyTick = 0;
                this.fire(player, KnockerObserver.Event.RETURN, "{time}", clock(left), "{away}", duration(away));
            }
        }
    }

    public void rememberQuote(String raw) {
        String text = raw.trim();
        if (text.length() >= 8 && text.length() <= 60 && !text.startsWith("/")) {
            this.quotes.add(new KnockerObserver.Quote(System.currentTimeMillis(), text));

            while (this.quotes.size() > 20) {
                this.quotes.remove(0);
            }
        }
    }

    public int getNightsSlept() {
        return this.nightsSlept;
    }

    public String randomQuote() {
        List<KnockerObserver.Quote> old = this.oldQuotes();
        return old.isEmpty() ? null : old.get(this.random.nextInt(old.size())).text();
    }

    private List<KnockerObserver.Quote> oldQuotes() {
        long border = System.currentTimeMillis() - 600000L;
        List<KnockerObserver.Quote> old = new ArrayList<>();

        for (KnockerObserver.Quote q : this.quotes) {
            if (q.time() < border) {
                old.add(q);
            }
        }

        return old;
    }

    private boolean fire(ServerPlayerEntity player, KnockerObserver.Event event, String... replacements) {
        String[][] table = LINES.get(event);
        String[] pool = table[this.knocker.getPhase().ordinal()];
        if (pool == null) {
            return false;
        } else {
            int now = this.knocker.tickCounter;
            if (now < this.nextAnyTick) {
                return false;
            } else {
                Integer next = this.nextAllowed.get(event);
                if (next != null && now < next) {
                    return false;
                } else if (this.knocker.distanceTo(player) > 48.0F && event != KnockerObserver.Event.RETURN && event != KnockerObserver.Event.DEATH) {
                    return false;
                } else if (event != KnockerObserver.Event.RETURN && event != KnockerObserver.Event.DEATH && !this.chat.canSpeakUnprompted(1200)) {
                    return false;
                } else {
                    this.nextAnyTick = now + 2400;
                    this.nextAllowed.put(event, now + cooldown(event));
                    String line = pool[this.random.nextInt(pool.length)];

                    for (int i = 0; i + 1 < replacements.length; i += 2) {
                        line = line.replace(replacements[i], replacements[i + 1]);
                    }

                    this.chat.say(player, line);
                    return true;
                }
            }
        }
    }

    private static String clock(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(CLOCK_FORMAT);
    }

    private static String duration(long millis) {
        long minutes = millis / 60000L;
        if (minutes < 60L) {
            return minutes + " " + plural(minutes, "минуту", "минуты", "минут");
        } else {
            long hours = minutes / 60L;
            if (hours < 48L) {
                return hours + " " + plural(hours, "час", "часа", "часов");
            } else {
                long days = hours / 24L;
                return days + " " + plural(days, "день", "дня", "дней");
            }
        }
    }

    private static String ago(long millis) {
        long days = (System.currentTimeMillis() - millis) / 86400000L;
        if (days <= 0L) {
            return "сегодня";
        } else {
            return days == 1L ? "вчера" : days + " " + plural(days, "день", "дня", "дней") + " назад";
        }
    }

    public static String plural(long n, String one, String few, String many) {
        long mod100 = n % 100L;
        long mod10 = n % 10L;
        if (mod100 >= 11L && mod100 <= 14L) {
            return many;
        } else if (mod10 == 1L) {
            return one;
        } else {
            return mod10 >= 2L && mod10 <= 4L ? few : many;
        }
    }

    public void writeNbt(NbtCompound nbt) {
        nbt.putInt("NightsSlept", this.nightsSlept);
        nbt.putLong("LastLogout", this.lastLogoutMillis);
        NbtList list = new NbtList();

        for (KnockerObserver.Quote q : this.quotes) {
            list.add(NbtString.of(q.time() + "\t" + q.text()));
        }

        nbt.put("Quotes", list);
    }

    public void readNbt(NbtCompound nbt) {
        this.nightsSlept = nbt.getInt("NightsSlept");
        this.lastLogoutMillis = nbt.getLong("LastLogout");
        this.quotes.clear();
        NbtList list = nbt.getList("Quotes", 8);

        for (int i = 0; i < list.size(); i++) {
            String s = list.getString(i);
            int tab = s.indexOf(9);
            if (tab > 0) {
                try {
                    this.quotes.add(new KnockerObserver.Quote(Long.parseLong(s.substring(0, tab)), s.substring(tab + 1)));
                } catch (NumberFormatException var7) {
                }
            }
        }
    }

    static {
        LINES.put(
            KnockerObserver.Event.DIAMOND,
            new String[][]{
                null,
                {"блестит..."},
                {"ты нашла алмазы. я видел. молодец"},
                {"алмазы... они почти такие же красивые, как ты"},
                {"я знаю, где ты их хранишь"},
                {"я переложу их. только я буду знать, где они"}
            }
        );
        LINES.put(
            KnockerObserver.Event.TORCH,
            new String[][]{
                null,
                {"ярко... не люблю свет"},
                {"зачем ты поставила факел. мне и так было видно"},
                {"свет... ради тебя я потерплю"},
                {"убери свет. я хочу видеть тебя в темноте"},
                {"СВЕТ НЕ ПОМОЖЕТ."}
            }
        );
        LINES.put(
            KnockerObserver.Event.KILL,
            new String[][]{
                {"ха..."},
                {"он тебе мешал?.."},
                {"осторожнее... я бы сам его убил"},
                {"он не должен был приближаться к тебе..."},
                {"Теперь он мёртв... как и любой, кто подойдёт"},
                {"Ты ударила его... как смеешь трогать кого-то, кроме меня?"}
            }
        );
        LINES.put(
            KnockerObserver.Event.DEATH,
            new String[][]{
                {"..."},
                {"ты... исчезла на секунду"},
                {"не делай так больше. пожалуйста"},
                {"я думал, что потерял тебя..."},
                {"ты не имеешь права умирать без меня"},
                {"Я ВИДЕЛ. НИКОГДА БОЛЬШЕ ТАК НЕ ДЕЛАЙ."}
            }
        );
        LINES.put(
            KnockerObserver.Event.FALL,
            new String[][]{
                null,
                {"ой..."},
                {"Осторожнее... я не вынесу, если ты пострадаешь"},
                {"Я всегда поймаю тебя"},
                {"Я говорил... я всегда поймаю тебя"},
                {"Я помню этот момент... я запомню каждый твой шаг"}
            }
        );
        LINES.put(
            KnockerObserver.Event.RUN,
            new String[][]{
                null,
                {"куда так быстро?"},
                {"не убегай... я всё равно рядом"},
                {"подожди меня..."},
                {"от меня не убегают."},
                {"БЕГИ. БЕГИ. Я ВСЁ РАВНО БЫСТРЕЕ."}
            }
        );
        LINES.put(
            KnockerObserver.Event.CAVE,
            new String[][]{
                null,
                {"тут темно... тебе страшно?"},
                {"Я чувствую мобов... я рядом"},
                {"держись ближе... тут опасно"},
                {"под землёй никто не услышит. только я"},
                {"здесь только ты и я. наконец-то"}
            }
        );
        LINES.put(
            KnockerObserver.Event.AFK,
            new String[][]{
                null,
                {"ау", "ты тут?"},
                {"ты тут?", "ты уснула?.."},
                {"ты уснула?.. я подожду", "ау... я скучаю"},
                {"Стой так... я хочу запомнить этот момент"},
                null
            }
        );
        LINES.put(
            KnockerObserver.Event.SLEEP,
            new String[][]{
                {"спокойной ночи..."},
                {"спишь?.."},
                {"спи... я посторожу"},
                {"спокойной ночи... я буду рядом"},
                {"Нет... я смотрю, как ты спишь"},
                {"Спи. Я буду смотреть. Всю ночь."}
            }
        );
        LINES.put(
            KnockerObserver.Event.STEPS,
            new String[][]{
                null,
                null,
                {"ты сегодня прошла {n} блоков... я шёл рядом"},
                {"я считал твои шаги сегодня. {n}"},
                {"{n} блоков. я знаю каждый"},
                {"{n} БЛОКОВ. КУДА ТЫ ТАК ХОДИШЬ?"}
            }
        );
        LINES.put(
            KnockerObserver.Event.NIGHTS,
            new String[][]{
                null,
                null,
                null,
                {"ты спала здесь {n} {nights}... я помню каждую"},
                {"ты спала {n} {nights}. я был рядом все {n}"},
                {"{n} {nights} я смотрел, как ты спишь. ты даже не заметила"}
            }
        );
        LINES.put(
            KnockerObserver.Event.CLOCK,
            new String[][]{
                null, null, null, {"уже {time}... тебе не пора спать?"}, {"{time}. ты должна быть со мной"}, {"сейчас {time}. я знаю, где ты сидишь."}
            }
        );
        LINES.put(
            KnockerObserver.Event.QUOTE,
            new String[][]{
                null,
                null,
                {"ты {ago} сказала «{q}». я помню"},
                {"помнишь, ты {ago} сказала «{q}»?.. я всё помню"},
                {"«{q}». ты сказала это {ago}. я помню каждое слово"},
                {"«{q}». {ago}. ты думала, я забуду?"}
            }
        );
        LINES.put(
            KnockerObserver.Event.RETURN,
            new String[][]{
                {"..."},
                {"ты вернулась..."},
                {"тебя не было {away}... я ждал"},
                {"ты ушла в {time}... и тебя не было {away}. я скучал"},
                {"{away}. тебя не было {away}. где ты была?"},
                {"почему ты вышла в {time}. с кем ты была {away}?"}
            }
        );
    }

    public static enum Event {
        DIAMOND,
        TORCH,
        KILL,
        DEATH,
        FALL,
        RUN,
        CAVE,
        AFK,
        SLEEP,
        STEPS,
        NIGHTS,
        CLOCK,
        QUOTE,
        RETURN;
    }

    private static record Quote(long time, String text) {
    }
}
