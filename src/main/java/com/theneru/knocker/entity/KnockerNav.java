package com.theneru.knocker.entity;

import com.theneru.knocker.util.KnockerMessages;
import com.theneru.knocker.util.KnockerPhase;
import com.theneru.knocker.util.KnockerWords;
import java.util.Random;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.world.Heightmap.Type;

public class KnockerNav {
    private static final String[] WHERE = new String[]{
        "где", "в какой стороне", "куда идти", "как пройти", "как дойти", "далеко ли", "как найти", "знаешь где", "подскажи дорогу"
    };
    private static final String[] ESCORT = new String[]{
        "проводи",
        "сопроводи",
        "отведи",
        "доведи",
        "проведи",
        "покажи дорогу",
        "покажи где",
        "веди меня",
        "отвези",
        "пошли в",
        "пойдем в",
        "пойдём в",
        "пошли к",
        "идем в",
        "идём в",
        "го в",
        "отправимся в",
        "веди нас"
    };
    private static final String[] COME = new String[]{
        "подойди",
        "иди сюда",
        "иди ко мне",
        "подь сюда",
        "го ко мне",
        "приди",
        "приходи",
        "подойди ко мне",
        "иди ближе",
        "подойди ближе",
        "давай сюда",
        "ко мне"
    };
    private static final String[] ENTER = new String[]{
        "зайди в дом", "заходи в дом", "зайди домой", "иди в дом", "иди домой", "зайди внутрь", "заходи внутрь", "заходи", "зайди", "входи", "войди"
    };
    private static final String[] FOLLOW = new String[]{
        "ходи со мной",
        "ходи за мной",
        "будь рядом",
        "не отходи",
        "иди за мной",
        "пошли со мной",
        "пойдем со мной",
        "пойдём со мной",
        "следуй за мной",
        "за мной",
        "пошли",
        "пойдем",
        "пойдём"
    };
    private static final String[] STAY = new String[]{
        "стой", "стоять", "жди здесь", "жди тут", "останься тут", "останься здесь", "подожди здесь", "подожди тут", "замри", "стой тут", "стой здесь"
    };
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private final Random random = new Random();
    private KnockerNav.Mode mode = KnockerNav.Mode.NONE;
    private double comeStop = 2.5;
    private Runnable errandDone = null;
    private int until = 0;
    private Vec3d goal = null;
    private String goalName = "";
    private PlayerEntity who = null;
    private Vec3d lastPos = null;
    private int stuckTicks = 0;
    private int waitTalkTick = 0;

    public KnockerNav(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
    }

    public boolean isActive() {
        return this.mode != KnockerNav.Mode.NONE;
    }

    public void stop() {
        this.mode = KnockerNav.Mode.NONE;
        this.knocker.getNavigation().stop();
    }

    public String handleChat(PlayerEntity player, String norm) {
        int p = this.knocker.getPhase().ordinal();
        if (!KnockerMessages.containsAny(norm, KnockerWords.GO_AWAY) && !norm.contains("не ходи")) {
            if (KnockerBrain.isRudeText(norm)) {
                return null;
            } else {
                KnockerNav.Place place = findPlace(norm);
                boolean escort = KnockerMessages.containsAny(norm, ESCORT);
                boolean where = KnockerMessages.containsAny(norm, WHERE);
                if (KnockerMessages.containsAny(norm, ENTER)
                    && (place == KnockerNav.Place.HOME || norm.contains("заход") || norm.contains("зайд") || norm.contains("вход") || norm.contains("войд"))
                    && !where) {
                    return this.goHome(player, p);
                } else if (place == null || !escort && !where) {
                    if (KnockerMessages.containsAny(norm, COME) && !norm.contains("не подход") && !norm.contains("не иди")) {
                        if (p == 0) {
                            return null;
                        } else {
                            this.startCome(player);
                            return this.pick(
                                new String[][]{
                                    null,
                                    {"иду...", "сейчас...", "ладно... иду"},
                                    {"Иду", "Сейчас подойду", "Уже иду"},
                                    {"Иду к тебе", "Бегу...", "Уже рядом"},
                                    {"Иду.", "Я и так всегда рядом.", "Сейчас."},
                                    {"ИДУ.", "Я УЖЕ ЗДЕСЬ.", "Ты позвала — я иду."}
                                }[p]
                            );
                        }
                    } else if (KnockerMessages.containsAny(norm, FOLLOW)
                        && !norm.contains("не иди")
                        && !norm.contains("не ходи")
                        && p >= KnockerPhase.CURIOUS.ordinal()) {
                        this.start(KnockerNav.Mode.FOLLOW, player, 3600);
                        return this.pick("иду за тобой", "куда угодно", "веди...");
                    } else if (KnockerMessages.containsAny(norm, STAY) && this.isActiveOrNear(player)) {
                        this.start(KnockerNav.Mode.STAY, player, 2400);
                        return this.pick(
                            new String[][]{
                                {"..."},
                                {"...ладно"},
                                {"Стою", "Жду тебя здесь"},
                                {"Подожду... только недолго", "Жду"},
                                {"Стою. Но я тебя вижу.", "Жду. Не заставляй ждать долго."},
                                {"СТОЮ. И СМОТРЮ.", "Я подожду. Я всегда жду."}
                            }[p]
                        );
                    } else {
                        return null;
                    }
                } else {
                    BlockPos target = this.locate(player, place);
                    if (target == null) {
                        return place == KnockerNav.Place.HOME
                            ? this.pick("а где твой дом?.. ты ещё не спала здесь", "покажи мне его... поспи там хоть раз")
                            : this.pick(
                                "не знаю... я не видел здесь " + accusative(place),
                                "я не нашёл " + accusative(place) + " поблизости",
                                "здесь нет " + genitive(place) + "..."
                            );
                    } else {
                        String dir = direction(player, target);
                        if (escort && p >= KnockerPhase.CURIOUS.ordinal()) {
                            this.startEscort(player, Vec3d.ofCenter(target), place.name);

                            return switch (p) {
                                case 1 -> "...иди за мной. " + dir;
                                case 2 -> "Пойдём, я покажу. Не отставай";
                                case 3 -> "Пойдём... я отведу тебя куда угодно";
                                case 4 -> "Иди за мной. И не отходи.";
                                default -> "ПОШЛИ. Держись рядом. ВСЕГДА рядом.";
                            };
                        } else {
                            return switch (p) {
                                case 0 -> "...туда. " + dir;
                                case 1, 2 -> place.name.substring(0, 1).toUpperCase() + place.name.substring(1) + "... " + dir + ". Хочешь, провожу?";
                                case 3 -> dir + ". Могу проводить... мне не трудно";
                                case 4 -> dir + ". Но зачем тебе туда? Тебе мало меня?";
                                default -> dir + ". ЗАЧЕМ ТЕБЕ ТУДА? КТО ТАМ?";
                            };
                        }
                    }
                }
            }
        } else {
            if (this.mode != KnockerNav.Mode.NONE) {
                this.stop();
            }

            return null;
        }
    }

    private boolean isActiveOrNear(PlayerEntity player) {
        return this.mode != KnockerNav.Mode.NONE || this.knocker.distanceTo(player) < 24.0F;
    }

    private String goHome(PlayerEntity player, int p) {
        BlockPos home = this.knocker.getHomePos();
        if (home == null) {
            return this.pick("в какой дом?.. ты ещё не спала здесь", "а где твой дом?..");
        } else {
            this.start(KnockerNav.Mode.HOME, player, 2400);
            this.goal = Vec3d.ofCenter(home);
            this.knocker.getDoors().invite(1200);
            return this.pick(
                new String[][]{
                    {"..."},
                    {"...хорошо", "внутрь?.."},
                    {"Захожу...", "Хорошо, захожу"},
                    {"Ты зовёшь меня к себе?.. Иду", "Захожу. Можно?"},
                    {"Захожу. Это теперь и мой дом.", "Иду домой. К нам."},
                    {"ЗАХОЖУ. Я и так знаю, где что лежит.", "Наш дом. НАШ."}
                }[p]
            );
        }
    }

    private void start(KnockerNav.Mode m, PlayerEntity player, int ticks) {
        this.mode = m;
        this.who = player;
        this.until = this.knocker.tickCounter + ticks;
        this.stuckTicks = 0;
        this.lastPos = this.knocker.getPos();
        this.movement.clearTarget();
    }

    /** Knocker's own errand: walk to a spot (a flower, his chest, a remembered place) and act on arrival. */
    public void startErrand(PlayerEntity anchor, Vec3d goal, int ticks, Runnable onArrive) {
        this.start(KnockerNav.Mode.ERRAND, anchor, ticks);
        this.goal = goal;
        this.errandDone = onArrive;
    }

    public void startFollow(PlayerEntity player, int ticks) {
        this.start(KnockerNav.Mode.FOLLOW, player, ticks);
    }

    public void startHand(PlayerEntity player) {
        this.start(KnockerNav.Mode.HAND, player, 3600);
    }

    /** AI action: walk to the player (no teleport unless the phase is supernatural). */
    public void startComeAction(PlayerEntity player, boolean cautious) {
        this.startCome(player);
        this.comeStop = cautious ? 6.0 : 2.5;
        // Long walks get more time than the 40 s of the original "come".
        this.until = this.knocker.tickCounter + (int)Math.max(800.0, this.knocker.distanceTo(player) * 14.0);
    }

    /** AI action: wait on this spot. */
    public void stay(PlayerEntity player) {
        this.start(KnockerNav.Mode.STAY, player, 2400);
    }

    /** AI action: go to the player's home. */
    public boolean goHomeAction(PlayerEntity player) {
        BlockPos home = this.knocker.getHomePos();
        if (home == null) {
            return false;
        }
        this.start(KnockerNav.Mode.HOME, player, 2400);
        this.goal = Vec3d.ofCenter(home);
        this.knocker.getDoors().invite(1200);
        return true;
    }

    /**
     * AI action: lead the player to a place.
     * @param placeId village, mineshaft, portal, ship or home (Russian/Ukrainian words also work)
     * @return null on success, otherwise a reason in Russian
     */
    public String escortTo(PlayerEntity player, String placeId) {
        KnockerNav.Place place = KnockerNav.Place.byId(placeId);
        if (place == null) {
            return "непонятно, куда вести";
        }
        BlockPos target = this.locate(player, place);
        if (target == null) {
            return place == KnockerNav.Place.HOME ? "ты не знаешь, где дом игрока" : "поблизости не нашёл: " + place.name;
        }
        this.startEscort(player, Vec3d.ofCenter(target), place.name);
        return null;
    }

    /** Supernatural catch-up teleports belong to the early horror and the late haunted phases only. */
    private boolean mayTeleport() {
        int p = this.knocker.getPhase().ordinal();
        return p <= KnockerPhase.CURIOUS.ordinal() || p >= KnockerPhase.OBSESSION.ordinal();
    }

    private void startCome(PlayerEntity player) {
        this.start(KnockerNav.Mode.COME, player, 800);
        this.comeStop = 2.5;
        this.knocker.getDoors().invite(800);
    }

    private void startEscort(PlayerEntity player, Vec3d target, String name) {
        this.start(KnockerNav.Mode.ESCORT, player, 12000);
        this.goal = target;
        this.goalName = name;
    }

    public boolean tick(PlayerEntity player) {
        if (this.mode == KnockerNav.Mode.NONE) {
            return false;
        } else {
            int now = this.knocker.tickCounter;
            if (now <= this.until && this.who != null && !this.who.isRemoved()) {
                double speed = 1.0 + (double)this.knocker.getPhase().ordinal() * 0.08;
                switch (this.mode) {
                    case COME:
                        if ((double)this.knocker.distanceTo(this.who) < this.comeStop) {
                            this.knocker.getLookControl().lookAt(this.who, 30.0F, 30.0F);
                            this.stop();
                            return true;
                        }

                        if (this.knocker.distanceTo(this.who) > 64.0F && this.mayTeleport()) {
                            this.movement.teleportBehind(this.who);
                            this.stop();
                            return true;
                        }

                        if (now % 10 == 0) {
                            this.knocker.getNavigation().startMovingTo(this.who, speed);
                        }
                        break;
                    case ESCORT:
                        this.tickEscort(now, speed);
                        break;
                    case ERRAND:
                        if (this.goal == null) {
                            this.stop();
                            return true;
                        }
                        if (this.knocker.squaredDistanceTo(this.goal) < 4.0) {
                            Runnable done = this.errandDone;
                            this.errandDone = null;
                            this.stop();
                            if (done != null) {
                                done.run();
                            }
                            return true;
                        }
                        if (now % 10 == 0) {
                            this.walkTowards(this.goal, speed * 0.8);
                        }
                        break;
                    case HOME:
                        if (this.goal == null || this.knocker.squaredDistanceTo(this.goal) < 6.25) {
                            this.stop();
                            return true;
                        }

                        if (now % 10 == 0) {
                            this.walkTowards(this.goal, speed);
                        }
                        break;
                    case FOLLOW:
                        if ((double)this.knocker.distanceTo(this.who) > 3.5 && now % 10 == 0) {
                            this.knocker.getNavigation().startMovingTo(this.who, speed);
                        }

                        if (this.knocker.distanceTo(this.who) > 64.0F) {
                            this.movement.teleportBehind(this.who);
                        }
                        break;
                    case STAY:
                        this.knocker.getNavigation().stop();
                        this.knocker.getLookControl().lookAt(this.who, 30.0F, 30.0F);
                        break;
                    case HAND:
                        double yaw = Math.toRadians((double)this.who.getYaw());
                        Vec3d right = new Vec3d(-Math.cos(yaw), 0.0, -Math.sin(yaw));
                        Vec3d spot = this.who.getPos().add(right.multiply(1.1));
                        double d = this.knocker.getPos().distanceTo(spot);
                        if (d > 8.0) {
                            this.movement.teleportTo(spot);
                        } else if (d > 0.6) {
                            this.knocker.getNavigation().startMovingTo(spot.x, spot.y, spot.z, this.who.isSprinting() ? 1.8 : 1.2);
                        } else {
                            this.knocker.getNavigation().stop();
                            this.knocker.setYaw(this.who.getYaw());
                            this.knocker.setBodyYaw(this.who.getYaw());
                        }

                        if (now % 40 == 0) {
                            this.knocker.spawnParticles(ParticleTypes.HEART, 1);
                        }
                }

                this.tickStuck();
                return true;
            } else {
                if (this.mode == KnockerNav.Mode.COME && this.who != null && !this.who.isRemoved() && this.knocker.distanceTo(this.who) > 6.0F && this.mayTeleport()) {
                    this.movement.teleportBehind(this.who);
                }

                this.stop();
                return false;
            }
        }
    }

    private void tickEscort(int now, double speed) {
        double toGoal = Math.sqrt(horizontalDistSq(this.knocker.getPos(), this.goal));
        double toHer = (double)this.knocker.distanceTo(this.who);
        if (toGoal < 8.0) {
            this.knocker.getMind().rememberPlace(this.goalName, this.knocker.getBlockPos(), "я привёл сюда игрока", 3);
            this.knocker.getMind().feel(com.theneru.knocker.ai.Emotion.PROUD, 0.35, "довёл игрока до места: " + this.goalName);
            this.knocker
                .getChat()
                .say(
                    this.who,
                    this.pick(
                        new String[][]{
                            {"...здесь"},
                            {"пришли... " + this.goalName},
                            {"Пришли. Вот " + this.goalName},
                            {"Вот... " + this.goalName + ". Я же говорил, доведу", "Пришли. Тебе понравилось идти со мной?"},
                            {"Пришли. Не уходи далеко отсюда.", "Вот " + this.goalName + ". Я буду рядом."},
                            {"ПРИШЛИ. Я ВСЁ ВРЕМЯ БЫЛ РЯДОМ. ЗАМЕТИЛА?", "Здесь. Не говори ни с кем."}
                        }[this.knocker.getPhase().ordinal()]
                    )
                );
            this.stop();
        } else if (toHer > 80.0) {
            this.knocker.getChat().say(this.who, this.pick("ты отстала... ладно", "я тебя потерял... ты же специально?"));
            this.stop();
        } else if (toHer > 14.0) {
            this.knocker.getNavigation().stop();
            this.knocker.getLookControl().lookAt(this.who, 30.0F, 30.0F);
            this.stuckTicks = 0;
            if (now - this.waitTalkTick > 900 && toHer > 24.0) {
                this.waitTalkTick = now;
                this.knocker.getChat().say(this.who, this.pick("не отставай...", "я жду", "сюда...", "ты где?.."));
            }
        } else {
            if (now % 10 == 0) {
                this.walkTowards(this.goal, speed);
            }

            if (now % 1200 == 0) {
                this.knocker.getChat().say(this.who, this.pick("ещё " + (int)toGoal + " блоков...", "почти пришли", "держись за мной", "осталось немного"));
            }
        }
    }

    private void walkTowards(Vec3d target, double speed) {
        Vec3d pos = this.knocker.getPos();
        Vec3d dir = target.subtract(pos).multiply(1.0, 0.0, 1.0);
        double len = dir.length();
        if (len < 20.0) {
            this.knocker.getNavigation().startMovingTo(target.x, target.y, target.z, speed);
        } else {
            Vec3d step = pos.add(dir.normalize().multiply(20.0));
            int y = this.knocker
                .getWorld()
                .getTopY(Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(step.x), MathHelper.floor(step.z));
            this.knocker.getNavigation().startMovingTo(step.x, (double)y, step.z, speed);
        }
    }

    private void tickStuck() {
        if (this.mode != KnockerNav.Mode.STAY && this.mode != KnockerNav.Mode.FOLLOW && this.mode != KnockerNav.Mode.HAND) {
            if (this.knocker.tickCounter % 20 == 0) {
                Vec3d pos = this.knocker.getPos();
                if (this.lastPos == null
                    || !(pos.squaredDistanceTo(this.lastPos) < 0.5)
                    || this.mode == KnockerNav.Mode.ESCORT && !(this.knocker.distanceTo(this.who) <= 14.0F)) {
                    this.stuckTicks = 0;
                } else {
                    this.stuckTicks += 20;
                }

                this.lastPos = pos;
                if (this.stuckTicks >= 120) {
                    this.stuckTicks = 0;
                    Vec3d target = this.mode == KnockerNav.Mode.COME ? this.who.getPos() : this.goal;
                    if (target != null) {
                        Vec3d dir = target.subtract(pos).multiply(1.0, 0.0, 1.0);
                        if (!(dir.lengthSquared() < 1.0)) {
                            Vec3d spot = this.findStandSpot(pos, dir.normalize(), Math.min(6.0, dir.length()));
                            if (spot != null) {
                                this.movement.teleportTo(spot);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * A free spot with solid ground near the current height, a few blocks along the route.
     * Replaces the old jump to the top of the world column, which pulled Knocker out of mines.
     */
    private Vec3d findStandSpot(Vec3d from, Vec3d dir, double maxStep) {
        net.minecraft.world.World world = this.knocker.getWorld();
        for (double step = maxStep; step >= 2.0; step -= 1.0) {
            Vec3d p = from.add(dir.multiply(step));
            for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                BlockPos feet = BlockPos.ofFloored(p.x, from.y + dy, p.z);
                Vec3d at = Vec3d.ofBottomCenter(feet);
                if (world.getBlockState(feet.down()).isSolidBlock(world, feet.down())
                    && world.isSpaceEmpty(this.knocker, this.knocker.getDimensions(this.knocker.getPose()).getBoxAt(at))) {
                    return at;
                }
            }
        }
        return null;
    }

    private static KnockerNav.Place findPlace(String norm) {
        for (String w : norm.split(" ")) {
            if (!w.isEmpty()) {
                String f = KnockerMessages.fold(w);

                for (KnockerNav.Place pl : KnockerNav.Place.values()) {
                    for (String stem : pl.stems) {
                        String fs = KnockerMessages.fold(stem);
                        if (pl == KnockerNav.Place.HOME ? f.equals(fs) || f.startsWith(fs) && fs.length() >= 4 : f.startsWith(fs)) {
                            return pl;
                        }
                    }
                }
            }
        }

        return null;
    }

    private BlockPos locate(PlayerEntity player, KnockerNav.Place place) {
        if (place == KnockerNav.Place.HOME) {
            return this.knocker.getHomePos();
        } else if (this.knocker.getWorld() instanceof ServerWorld world) {
            try {
                BlockPos found = world.locateStructure(place.tag, player.getBlockPos(), 64, false);
                if (found == null) {
                    return null;
                } else {
                    int y = world.getTopY(Type.MOTION_BLOCKING_NO_LEAVES, found.getX(), found.getZ());
                    return new BlockPos(found.getX(), place == KnockerNav.Place.MINESHAFT ? found.getY() : y, found.getZ());
                }
            } catch (Exception var6) {
                return null;
            }
        } else {
            return null;
        }
    }

    private static String direction(PlayerEntity player, BlockPos target) {
        double dx = (double)target.getX() + 0.5 - player.getX();
        double dz = (double)target.getZ() + 0.5 - player.getZ();
        int dist = (int)Math.sqrt(dx * dx + dz * dz);
        String[] compass = new String[]{"юг", "юго-запад", "запад", "северо-запад", "север", "северо-восток", "восток", "юго-восток"};
        double angle = Math.toDegrees(Math.atan2(-dx, dz));
        int idx = (int)Math.round(MathHelper.wrapDegrees(angle) / 45.0) & 7;
        String side = compass[(idx + 8) % 8];
        double rel = MathHelper.wrapDegrees(angle - (double)player.getYaw());
        String relative = Math.abs(rel) < 30.0
            ? "прямо перед тобой"
            : (Math.abs(rel) > 150.0 ? "у тебя за спиной" : (rel > 0.0 ? "справа от тебя" : "слева от тебя"));
        return dist < 16 ? "совсем рядом, " + relative : "на " + side + ", блоков " + roundDist(dist) + " — " + relative;
    }

    private static int roundDist(int d) {
        return d < 100 ? d / 10 * 10 : d / 50 * 50;
    }

    private static double horizontalDistSq(Vec3d a, Vec3d b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    private static String accusative(KnockerNav.Place p) {
        return switch (p) {
            case VILLAGE -> "деревню";
            case MINESHAFT -> "шахту";
            default -> p.name;
        };
    }

    private static String genitive(KnockerNav.Place p) {
        return switch (p) {
            case VILLAGE -> "деревень";
            case MINESHAFT -> "шахт";
            case PORTAL -> "порталов";
            case SHIP -> "кораблей";
            default -> "дома";
        };
    }

    private String pick(String... lines) {
        return this.knocker.getChat().getBrain().pick(lines);
    }

    public KnockerNav.Mode getMode() {
        return this.mode;
    }

    public static enum Mode {
        NONE,
        COME,
        ESCORT,
        HOME,
        FOLLOW,
        STAY,
        HAND,
        ERRAND;
    }

    private static enum Place {
        VILLAGE(StructureTags.VILLAGE, "деревня", new String[]{"деревн", "село", "сел", "жител", "посёл", "поселен", "город"}),
        MINESHAFT(StructureTags.MINESHAFT, "шахта", new String[]{"шахт", "рудник", "заброшенн"}),
        PORTAL(StructureTags.RUINED_PORTAL, "портал", new String[]{"портал"}),
        SHIP(StructureTags.SHIPWRECK, "корабль", new String[]{"корабл", "кораб", "судно"}),
        HOME(null, "дом", new String[]{"дом", "домой", "хат", "кроват", "база", "базу"});

        final TagKey<Structure> tag;
        final String name;
        final String[] stems;

        static KnockerNav.Place byId(String id) {
            if (id == null || id.isBlank()) {
                return null;
            }
            String s = id.trim().toLowerCase(java.util.Locale.ROOT);
            for (KnockerNav.Place p : values()) {
                if (p.name().equalsIgnoreCase(s)) {
                    return p;
                }
            }
            if (s.startsWith("сел") || s.startsWith("village")) {
                return VILLAGE;
            }
            return findPlace(KnockerMessages.normalize(s));
        }

        private Place(TagKey<Structure> tag, String name, String[] stems) {
            this.tag = tag;
            this.name = name;
            this.stems = stems;
        }
    }
}
