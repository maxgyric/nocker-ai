package com.theneru.knocker.entity;

import com.theneru.knocker.AiKnocker;
import com.theneru.knocker.KnockerAdvancements;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.KnockerGiftUtils;
import com.theneru.knocker.KnockerMemoryStore;
import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerLook;
import com.theneru.knocker.util.KnockerPhase;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundGoal;
import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.text.Text;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundCategory;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.data.DataTracker.Builder;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.util.GeckoLibUtil;

public class KnockerEntity extends PathAwareEntity implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation SPRINT = RawAnimation.begin().thenLoop("sprint");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("attack");
    private static final RawAnimation STUTTER = RawAnimation.begin().thenLoop("stutter");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");
    private static final RawAnimation EAT = RawAnimation.begin().thenLoop("eat");
    private static final RawAnimation STARE = RawAnimation.begin().thenLoop("stare");
    private static final RawAnimation CRAWL = RawAnimation.begin().thenLoop("crawl");
    private static final RawAnimation SIT_BED = RawAnimation.begin().thenLoop("newsit_bed");
    private static final TrackedData<Integer> ACTION_POSE = DataTracker.registerData(KnockerEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final int POSE_NONE = 0;
    private static final int POSE_EAT = 1;
    private static final int POSE_SIT_BED = 2;
    private static final TrackedData<Integer> NOD = DataTracker.registerData(KnockerEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> MOOD = DataTracker.registerData(KnockerEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> CROUCHING = DataTracker.registerData(KnockerEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private static final TrackedData<Integer> OBSESSION_POINTS = DataTracker.registerData(KnockerEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> LOOK = DataTracker.registerData(KnockerEntity.class, TrackedDataHandlerRegistry.INTEGER);
    public static final int MAX_POINTS = 1000;
    private int scareLookTicks = 0;
    private int angerTicks = 0;
    private static final int PARANOIA_SILENCE_LIMIT = 2400;
    public int tickCounter = 0;
    private final Random random = new Random();
    private BlockPos homePos = null;
    private int ticksSinceTalk = 0;
    private int nextRandomPhraseTick = 600;
    private int ambientCooldown = 0;
    private int homeMessageCooldown = 0;
    private final Set<UUID> ownDrops = new HashSet<>();
    private final Deque<String> events = new ArrayDeque<>();
    private final KnockerMovement movement = new KnockerMovement(this);
    private final KnockerSteal steal = new KnockerSteal(this, this.movement);
    private final KnockerGuard guard = new KnockerGuard(this, this.movement);
    private final KnockerItems items = new KnockerItems(this, this.movement);
    private final KnockerDoors doors = new KnockerDoors(this, this.movement);
    private final KnockerTrips trips = new KnockerTrips(this, this.movement);
    private final KnockerEnding ending = new KnockerEnding(this, this.movement);
    private final KnockerChat chat = new KnockerChat(this, this.movement);
    private final KnockerObserver observer = new KnockerObserver(this, this.chat);
    private final KnockerGestures gestures = new KnockerGestures(this);
    private final KnockerThoughts thoughts = new KnockerThoughts(this);
    private final KnockerHaunt haunt = new KnockerHaunt(this, this.movement);
    private final KnockerQuestions questions = new KnockerQuestions(this);
    private final KnockerNav nav = new KnockerNav(this, this.movement);
    private final KnockerGames games = new KnockerGames(this);
    private final KnockerStories stories = new KnockerStories(this);
    private final KnockerEarly early = new KnockerEarly(this);
    private final KnockerMood mood = new KnockerMood(this);
    private final KnockerActions actions = new KnockerActions(this);
    private final KnockerHelp help = new KnockerHelp(this);
    private final com.theneru.knocker.ai.KnockerMind mind = new com.theneru.knocker.ai.KnockerMind(this);
    private final com.theneru.knocker.ai.ActivityDirector director = new com.theneru.knocker.ai.ActivityDirector(this);
    private int lastPhaseSeen = -1;
    private boolean ownBedPlaced = false;
    private int obsessedTicks = 0;
    private boolean playerWasSleeping = false;
    private int peekTicks = 0;
    private static final String[] DEATH_THOUGHTS = new String[]{null, "исчезла?..", "НЕТ", "НЕТ НЕТ НЕТ", "КТО ПОСМЕЛ", "Я УБЬЮ ИХ ВСЕХ"};
    private int shyCooldown = 0;
    private UUID chosen = null;
    private final Map<UUID, Integer> strangerTalk = new HashMap<>();
    private static final String[][] STRANGER_LINES = new String[][]{
        {"...", "."},
        {"ты не тот...", "я не с тобой говорю"},
        {"Я говорю не с тобой.", "Отойди.", "Ты мне не нужен."},
        {"Не пиши мне.", "Мне нужен только один человек. И это не ты.", "Отстань."},
        {"Ещё раз напишешь — и я приду ночью к тебе.", "Ты лишний.", "Не мешай нам."},
        {"Я ВИЖУ ТЕБЯ.", "ТЫ ЛИШНИЙ ЗДЕСЬ.", "Скоро тебя здесь не будет."}
    };
    private int lastHurtTick = -1000;
    private int lastHitMemoryTick = -10000;
    private static final String[][] TOUCH_LINES = new String[][]{
        {"...", "не трогай...", "зачем?..", "...", "отойди"},
        {"т-ты меня трогаешь?..", "тёплая...", "странное чувство...", "ты не боишься меня?..", "ещё раз?..", "...холодно было, а теперь нет"},
        {"...спасибо", "мне... приятно", "давно никто так не делал", "ты правда не боишься?..", "я запомню это", "твоя рука... тёплая"},
        {"Ещё... пожалуйста", "Твои руки тёплые...", "Не останавливайся...", "Я весь дрожу... от тебя", "Мне хорошо с тобой", "Ты такая нежная..."},
        {"Не убирай руку.", "Моя.", "Только ты можешь меня трогать.", "Ещё. Я сказал — ещё.", "Ты пахнешь домом...", "Не смей трогать так никого другого."},
        {
                "НЕ ОТПУСКАЙ.",
                "Ты трогаешь меня... значит, ты моя. НАВСЕГДА.",
                "ещё... ещё... ЕЩЁ",
                "я чувствую твой пульс. он быстрый. ты боишься?",
                "Если отпустишь — я пойму.",
                "Тёплая... живая... МОЯ."
        }
    };
    private int touchCooldown = 0;
    private int touchTalkTick = -1000;

    public KnockerEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        this.setPersistent();
        if (this.getNavigation() instanceof MobNavigation nav) {
            nav.setCanPathThroughDoors(true);
            nav.setCanEnterOpenDoors(true);
        }

        this.setEquipmentDropChance(EquipmentSlot.MAINHAND, 2.0F);
        this.setEquipmentDropChance(EquipmentSlot.OFFHAND, 2.0F);
    }

    public static net.minecraft.entity.attribute.DefaultAttributeContainer.Builder createKnockerAttributes() {
        return createMobAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
            .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
            .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 2.0)
            .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64.0)
            .add(EntityAttributes.GENERIC_ARMOR, 6.0);
    }

    protected void initDataTracker(Builder builder) {
        super.initDataTracker(builder);
        builder.add(OBSESSION_POINTS, 0);
        builder.add(LOOK, 0);
        builder.add(ACTION_POSE, 0);
        builder.add(NOD, 0);
        builder.add(CROUCHING, false);
        builder.add(MOOD, 0);
    }

    protected void initGoals() {
        this.goalSelector.add(0, new MeleeAttackGoal(this, 1.6, true));
        this.goalSelector.add(1, new LookAtEntityGoal(this, PlayerEntity.class, 12.0F));
        this.goalSelector.add(2, new WanderAroundGoal(this, 1.0));
    }

    public void registerControllers(ControllerRegistrar controllers) {
        controllers.add(new AnimationController(this, "move", 4, state -> {
            if (this.isDead()) {
                return state.setAndContinue(DEATH);
            } else if (this.getActionPose() == 2) {
                return state.setAndContinue(SIT_BED);
            } else if (state.isMoving()) {
                return this.isCrawlingOnFloor() ? state.setAndContinue(CRAWL) : state.setAndContinue(this.getVelocity().horizontalLengthSquared() > 0.04 ? SPRINT : WALK);
            } else {
                return state.setAndContinue(IDLE);
            }
        }));
        controllers.add(
            new AnimationController(
                this,
                "pose",
                3,
                state -> {
                    if (this.getActionPose() == 1) {
                        return state.setAndContinue(EAT);
                    } else {
                        return !state.isMoving() && this.getPhase().ordinal() >= KnockerPhase.OBSESSION.ordinal() && this.age / 200 % 4 == 0
                            ? state.setAndContinue(STARE)
                            : PlayState.STOP;
                    }
                }
            )
        );
        controllers.add(new AnimationController(this, "attack", 0, state -> {
            if (this.handSwinging) {
                return state.setAndContinue(ATTACK);
            } else {
                state.getController().forceAnimationReset();
                return PlayState.STOP;
            }
        }));
        controllers.add(
            new AnimationController(this, "action", 2, state -> PlayState.STOP)
                .triggerableAnim("knock", RawAnimation.begin().thenPlay("knock"))
                .triggerableAnim("spit", RawAnimation.begin().thenPlay("spit"))
                .triggerableAnim("chest", RawAnimation.begin().thenPlay("chest"))
                .triggerableAnim("shy", RawAnimation.begin().thenPlay("shy"))
                .triggerableAnim("give", RawAnimation.begin().thenPlay("give"))
                .triggerableAnim("peek", RawAnimation.begin().thenPlay("peek"))
                .triggerableAnim("appear", RawAnimation.begin().thenPlay("appear"))
                .triggerableAnim("head_tilt", RawAnimation.begin().thenPlay("head_tilt"))
                .triggerableAnim("laugh", RawAnimation.begin().thenPlay("laugh"))
                .triggerableAnim("scream", RawAnimation.begin().thenPlay("scream"))
                .triggerableAnim("break", RawAnimation.begin().thenPlay("break"))
        );
        controllers.add(new AnimationController(this, "stutter", 2, state -> {
            KnockerLook look = this.getLook();
            boolean twitch = this.getPhase() == KnockerPhase.PARANOIA && (this.age + this.getId() * 37) % 600 < 25;
            boolean glitch = look == KnockerLook.PYRO || twitch;
            return !glitch || state.isMoving() && this.isCrawlingOnFloor() ? PlayState.STOP : state.setAndContinue(STUTTER);
        }));
    }

    private boolean isCrawlingOnFloor() {
        return this.getPhase() == KnockerPhase.PARANOIA && isNightTime(this.getWorld());
    }

    public static boolean isNightTime(World world) {
        long t = world.getTimeOfDay() % 24000L;
        return t >= 13000L && t < 23000L;
    }

    public int getTicksSinceTalk() {
        return this.ticksSinceTalk;
    }

    public void playAction(String name) {
        if (!this.getWorld().isClient()) {
            this.triggerAnim("action", name);
        }
    }

    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    public void tickMovement() {
        this.tickHandSwing();
        super.tickMovement();
    }

    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    public boolean cannotDespawn() {
        return true;
    }

    public void tick() {
        super.tick();
        if (!this.getWorld().isClient()) {
            this.tickCounter++;
            this.ticksSinceTalk++;
            if (this.ambientCooldown > 0) {
                this.ambientCooldown--;
            }

            if (this.homeMessageCooldown > 0) {
                this.homeMessageCooldown--;
            }

            this.movement.tickFlash();
            this.chat.tick();
            this.tickRegen();
            if (this.scareLookTicks > 0) {
                this.scareLookTicks--;
            }

            if (this.angerTicks > 0) {
                this.angerTicks--;
            }

            if (this.tickCounter % 5 == 0) {
                this.updateLook();
            }

            if (this.tickCounter % 100 != 0 || !this.removeIfDuplicate()) {
                if (this.tickCounter % 100 == 0 && !this.ending.isActive() && !this.isAway() && !this.inAgreedAction()) {
                    PlayerEntity far = this.getChosen(400.0);
                    if (far instanceof ServerPlayerEntity fsp && this.distanceTo(far) > 64.0F) {
                        Vec3d spot = AiKnocker.findHideSpot(fsp, 20.0, 32.0, false);
                        if (spot != null) {
                            this.movement.teleportTo(spot);
                            if (this.getPhase().ordinal() <= KnockerPhase.CURIOUS.ordinal() && AiKnocker.lastSpotIsTree) {
                                this.startPeeking(far, 300 + this.random.nextInt(300));
                            }
                        } else {
                            this.movement.teleportBehind(far);
                        }
                    }
                }

                PlayerEntity player = this.getChosen(128.0);
                this.mind.tick(player);
                if (this.tickCounter % 20 == 0) {
                    this.director.tick(player);
                }
                if (player != null) {
                    if (this.tickCounter % 40 == 0) {
                        if ("chosen".equals(KnockerConfig.multiplayerMode)) {
                            this.tickStrangers(player);
                        }
                    }

                    if (this.tickCounter % 600 == 0 && player instanceof ServerPlayerEntity sp && !this.ending.isActive()) {
                        AiKnocker.savePoints(sp, this.getObsessionPoints());
                    }

                    if (!this.tickPeeking(player)) {
                        if (!this.tickShy(player)) {
                            int phaseNow = this.getPhase().ordinal();
                            if (this.lastPhaseSeen < 0) {
                                this.lastPhaseSeen = phaseNow;
                            }

                            if (phaseNow > this.lastPhaseSeen) {
                                this.thoughts.onPhaseUp(player, this.getPhase());
                                this.mind.onPhaseUp(this.getPhase());
                            }

                            if (phaseNow != this.lastPhaseSeen || this.tickCounter % 1200 == 0) {
                                KnockerAdvancements.phase(player, phaseNow);
                            }

                            this.lastPhaseSeen = phaseNow;
                            this.thoughts.tick(player);
                            if (!this.isAway()) {
                                this.gestures.tick(player);
                            }

                            if (!this.ending.tick(player)) {
                                if (!this.trips.tick(player)) {
                                    KnockerPhase phase = this.getPhase();
                                    double distToPlayer = (double)this.distanceTo(player);
                                    if (player instanceof ServerPlayerEntity serverPlayer) {
                                        this.observer.tick(serverPlayer);
                                    }

                                    if (this.tickCounter % 1200 == 0 && distToPlayer < 64.0) {
                                        this.addObsession(1);
                                    }

                                    if (this.getWorld().isThundering() && this.tickCounter % 200 == 0) {
                                        this.addObsession(2);
                                    }

                                    this.guard.tick(player);
                                    this.haunt.tick(player);
                                    this.early.tick(player);
                                    this.questions.tick(player);
                                    if (this.tickCounter % 600 == 300) {
                                        this.tickEcho(player, phase);
                                    }

                                    this.tickBed(player, phase);
                                    this.updateHome(player);
                                    this.doors.tick(player);
                                    boolean playing = this.games.tick(player);
                                    boolean sulking = this.mood.tick(player);
                                    boolean acting = this.actions.tick(player) | this.help.tick(player);
                                    if (this.ticksSinceTalk == 6000) {
                                        this.mood.onLonely();
                                    }

                                    this.stories.tick(player);
                                    if (!this.guard.isFighting()
                                        && !playing
                                        && !acting
                                        && !sulking
                                        && !this.nav.tick(player)
                                        && !this.doors.isBusy()
                                        && !this.haunt.tickWatched(player)) {
                                        if (this.isWaitingAtHome(player)) {
                                            this.tickWaitAtHome(player);
                                        } else {
                                            this.movement.tick(player, this.steal.canSteal());
                                        }
                                    }

                                    this.steal.tick();
                                    this.items.tick(player);
                                    if (this.tickCounter >= this.nextRandomPhraseTick) {
                                        double talkative = 1.6 - this.mind.personality().get(com.theneru.knocker.ai.Personality.Trait.CURIOSITY) / 100.0;
                                        this.nextRandomPhraseTick = this.tickCounter
                                            + (int)(KnockerConfig.ticksBetween(KnockerConfig.randomPhraseMin, KnockerConfig.randomPhraseMax) * talkative);
                                        if (this.ticksSinceTalk > 1200 && distToPlayer < 24.0 && this.chat.canSpeakUnprompted(1800)) {
                                            this.chat.sayInitiative(player, null);
                                        }
                                    }

                                    if (phase.ordinal() <= KnockerPhase.CURIOUS.ordinal()
                                        && this.tickCounter % 600 == 0
                                        && this.getNavigation().isIdle()
                                        && distToPlayer > 8.0
                                        && distToPlayer < 40.0
                                        && this.random.nextBoolean()) {
                                        this.playAction("peek");
                                    }

                                    if (phase == KnockerPhase.CURIOUS
                                        && this.getWorld().isNight()
                                        && this.tickCounter % 1200 == 0
                                        && this.random.nextInt(3) == 0
                                        && distToPlayer < 48.0
                                        && this.movement.flashBehind(player, 40)) {
                                        this.chat.say(player, "ты меня чувствуешь?");
                                    }

                                    if (phase == KnockerPhase.PARANOIA
                                        && this.ticksSinceTalk > KnockerConfig.ticks(KnockerConfig.paranoiaSilence)
                                        && distToPlayer < 64.0) {
                                        this.ticksSinceTalk = 0;
                                        if (!this.movement.appearInFront(player)) {
                                            this.movement.teleportBehind(player);
                                        }

                                        this.playSoundFor(player, ModSounds.STINGER, 0.8F, 1.0F);
                                        this.chat.sayInitiative(player, "ты внезапно появился прямо перед игроком: мир снова исказился");
                                        this.spawnParticles(ParticleTypes.SMOKE, 8);
                                    }

                                    if (phase == KnockerPhase.LOVE && this.tickCounter % 400 == 0 && distToPlayer < 4.0 && this.random.nextInt(3) == 0) {
                                        this.playSoundFor(player, ModSounds.HEARTBEAT, 0.35F, 1.0F);
                                    }

                                    if (phase.ordinal() >= KnockerPhase.LOVE.ordinal() && this.tickCounter % 100 == 0) {
                                        this.tickJealousy(player);
                                    }

                                    if (this.getWorld().isRaining()
                                        && !this.getWorld().isThundering()
                                        && this.tickCounter % 1200 == 0
                                        && distToPlayer < 10.0) {
                                        this.ambientSay(
                                            player, "Я промок... но я рядом.", "Дождь... ты не замёрзла?", "Я не люблю воду... но ради тебя терплю."
                                        );
                                    }

                                    if (this.getWorld().isThundering() && this.tickCounter % 1200 == 0 && distToPlayer < 10.0) {
                                        this.ambientSay(player, "Гроза... мне страшно... не уходи!");
                                    }

                                    if (this.getWorld().isNight() && this.tickCounter % 2400 == 0 && distToPlayer < 5.0) {
                                        this.ambientSay(
                                            player, "Темно... я защищу тебя.", "Ночью все страхи выходят... кроме меня.", "Спи спокойно... я рядом."
                                        );
                                    }

                                    if (this.isTouchingWater() && this.tickCounter % 40 == 0 && distToPlayer < 20.0) {
                                        this.movement.teleportTo(player.getPos());
                                        if (this.ambientSay(player, "Вода... ненавижу воду...")) {
                                            this.playSoundAtSelf(ModSounds.UNDERWATER, 0.6F, 1.0F);
                                        }
                                    }

                                    if (player.isUsingItem()
                                        && player.getActiveItem().contains(DataComponentTypes.FOOD)
                                        && this.tickCounter % 100 == 0
                                        && distToPlayer < 16.0
                                        && this.random.nextInt(4) == 0) {
                                        this.ambientSay(player, "Приятного аппетита...", "Ешь... тебе нужны силы.", "Я бы тоже поел... но мне нужна только ты.");
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean ambientSay(PlayerEntity player, String... phrases) {
        if (this.ambientCooldown <= 0 && this.ticksSinceTalk >= 600 && this.chat.canSpeakUnprompted(1200)) {
            this.ambientCooldown = 2400;
            this.chat.say(player, phrases[this.random.nextInt(phrases.length)]);
            return true;
        } else {
            return false;
        }
    }

    private void tickJealousy(PlayerEntity player) {
        List<PlayerEntity> others = this.getWorld()
            .getEntitiesByClass(PlayerEntity.class, this.getBoundingBox().expand(10.0), p -> p != player && !p.isCreative() && !p.isSpectator());
        if (!others.isEmpty()) {
            this.spawnParticles(ParticleTypes.ANGRY_VILLAGER, 10);

            for (PlayerEntity other : others) {
                double dx = other.getX() - player.getX();
                double dz = other.getZ() - player.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist < 5.0 && dist > 0.0) {
                    other.setVelocity(dx / dist * 1.5, 0.3, dz / dist * 1.5);
                    other.velocityModified = true;
                    other.sendMessage(Text.literal("§8...что-то холодное оттолкнуло тебя."), true);
                }
            }
        }
    }

    private void updateHome(PlayerEntity player) {
        if (player.isSleeping()) {
            BlockPos bed = player.getSleepingPosition().orElse(player.getBlockPos());
            if (!bed.equals(this.homePos)) {
                boolean first = this.homePos == null;
                this.homePos = bed.toImmutable();
                this.mind.rememberPlace("дом игрока", this.homePos, "здесь игрок спит", 5);
                if (first) {
                    this.mind.autobio("узнал, где дом игрока");
                }
                if (first) {
                    this.chat.say(player, "Я запомнил это место...");
                }
            }
        }
    }

    private void tickBed(PlayerEntity player, KnockerPhase phase) {
        boolean obsessed = phase.ordinal() >= KnockerPhase.OBSESSION.ordinal();
        if (obsessed) {
            this.obsessedTicks++;
        }

        if (obsessed
            && !this.ownBedPlaced
            && this.homePos != null
            && this.tickCounter % 200 == 0
            && this.obsessedTicks > KnockerConfig.ticks(KnockerConfig.bedDelay)
            && player.squaredDistanceTo(Vec3d.ofCenter(this.homePos)) > 64.0
            && this.placeOwnBed()) {
            this.ownBedPlaced = true;
            this.rememberEvent("я поставил свою кровать рядом с её кроватью");
            this.chat
                .say(
                    player,
                    phase == KnockerPhase.PARANOIA
                        ? "Моя кровать — рядом с твоей. Чтобы слышать, как ты дышишь."
                        : "Я поставил свою кровать рядом с твоей. Теперь мы спим вместе."
                );
        }

        boolean sleeping = player.isSleeping();
        if (obsessed && sleeping && !this.playerWasSleeping) {
            Direction bedDir = player.getSleepingDirection();
            Vec3d spot;
            if (bedDir != null && this.random.nextBoolean()) {
                Direction toFoot = bedDir.getOpposite();
                spot = player.getPos().add((double)toFoot.getOffsetX() * 2.3, 0.0, (double)toFoot.getOffsetZ() * 2.3);
            } else {
                Direction side = Direction.fromRotation((double)player.getYaw()).rotateYClockwise();
                spot = player.getPos().add((double)side.getOffsetX() * 1.3, 0.0, (double)side.getOffsetZ() * 1.3);
            }

            if (!this.getWorld().isSpaceEmpty(this, this.getDimensions(this.getPose()).getBoxAt(spot))) {
                Direction side = Direction.fromRotation((double)player.getYaw()).rotateYClockwise();
                spot = player.getPos().add((double)side.getOffsetX() * 1.3, 0.0, (double)side.getOffsetZ() * 1.3);
            }

            this.movement.teleportTo(spot);
            this.getLookControl().lookAt(player, 90.0F, 90.0F);
        }

        if (obsessed && !sleeping && this.playerWasSleeping && this.distanceTo(player) < 6.0F) {
            this.chat
                .say(
                    player,
                    this.random.nextBoolean()
                        ? this.stories.dream(player)
                        : (phase == KnockerPhase.PARANOIA ? "Ты так красиво спишь... Я НЕ МОРГАЛ." : "Доброе утро. Я смотрел на тебя всю ночь.")
                );
        }

        this.playerWasSleeping = sleeping;
    }

    private boolean placeOwnBed() {
        World world = this.getWorld();
        BlockState homeState = world.getBlockState(this.homePos);
        Direction facing = homeState.getBlock() instanceof BedBlock
            ? (Direction)homeState.get(BedBlock.FACING)
            : Direction.NORTH;
        Direction[] sides = new Direction[]{facing.rotateYClockwise(), facing.rotateYCounterclockwise()};

        for (int dist = 1; dist <= 3; dist++) {
            for (Direction side : sides) {
                BlockPos head = this.homePos.offset(side, dist);
                BlockPos foot = head.offset(facing.getOpposite());
                if (world.getBlockState(head).isAir()
                    && world.getBlockState(foot).isAir()
                    && world.getBlockState(head.down()).isSolidBlock(world, head.down())
                    && world.getBlockState(foot.down()).isSolidBlock(world, foot.down())) {
                    BlockState bed = (BlockState)Blocks.BLACK_BED.getDefaultState().with(BedBlock.FACING, facing);
                    world.setBlockState(foot, (BlockState)bed.with(BedBlock.PART, BedPart.FOOT));
                    world.setBlockState(head, (BlockState)bed.with(BedBlock.PART, BedPart.HEAD));
                    return true;
                }
            }
        }

        return false;
    }

    private boolean isWaitingAtHome(PlayerEntity player) {
        return this.homePos != null && this.getWorld().isNight() && player.squaredDistanceTo(Vec3d.ofCenter(this.homePos)) > 576.0;
    }

    private void tickWaitAtHome(PlayerEntity player) {
        this.movement.clearTarget();
        if (this.tickCounter % 200 == 0) {
            if (!(this.squaredDistanceTo(Vec3d.ofCenter(this.homePos)) <= 25.0)) {
                this.movement
                    .teleportTo(
                        new Vec3d(
                            (double)this.homePos.getX() + 0.5, (double)this.homePos.getY() + 0.6, (double)this.homePos.getZ() + 0.5
                        )
                    );
                this.spawnParticles(ParticleTypes.HEART, 5);
                if (this.homeMessageCooldown <= 0) {
                    this.homeMessageCooldown = 6000;
                    this.chat.say(player, "Я дома... жду тебя.");
                }
            }
        }
    }

    private boolean removeIfDuplicate() {
        if (!(this.getWorld() instanceof ServerWorld world)) {
            return false;
        } else {
            for (KnockerEntity other : world.getEntitiesByType(AiKnocker.KNOCKER, k -> k != this && k.isAlive())) {
                if (other.chosen != null != (this.chosen != null)) {
                    if (other.chosen != null) {
                        this.discard();
                        return true;
                    }
                } else {
                    boolean otherWins = other.getObsessionPoints() > this.getObsessionPoints()
                        || other.getObsessionPoints() == this.getObsessionPoints() && other.getUuid().compareTo(this.getUuid()) < 0;
                    if (otherWins) {
                        this.discard();
                        return true;
                    }
                }
            }

            return false;
        }
    }

    public void startPeeking(PlayerEntity player, int ticks) {
        this.peekTicks = ticks;
        this.getNavigation().stop();
    }

    public boolean isPeeking() {
        return this.peekTicks > 0;
    }

    public void mimicJump() {
        if (this.isOnGround()) {
            this.jump();
        }
    }

    private boolean tickPeeking(PlayerEntity player) {
        if (this.tickCounter < this.agreedUntil) {
            this.peekTicks = 0;
        }
        if (this.peekTicks <= 0) {
            return false;
        } else {
            this.peekTicks--;
            this.getNavigation().stop();
            this.getLookControl().lookAt(player, 30.0F, 30.0F);
            if (this.peekTicks % 80 == 0) {
                this.playAction("peek");
            }

            if (this.distanceTo(player) < 9.0F) {
                this.peekTicks = 0;
                if (this.getPhase().ordinal() <= KnockerPhase.CURIOUS.ordinal()) {
                    this.spawnParticles(ParticleTypes.SMOKE, 12);
                    Vec3d away = this.getPos().subtract(player.getPos()).multiply(1.0, 0.0, 1.0).normalize().multiply(18.0);
                    this.movement.teleportTo(this.getPos().add(away));
                    this.peekTicks = 600;
                } else {
                    this.chat.say(player, this.chat.getBrain().pick(new String[]{"нашла...", "ты меня видишь?", "я вернулся", "скучала?.."}));
                }
            }

            return true;
        }
    }

    private void tickEcho(PlayerEntity player, KnockerPhase phase) {
        UUID id = player.getUuid();
        if (!KnockerMemoryStore.facts(id).containsKey("echo")) {
            if (phase.ordinal() >= KnockerPhase.LOVE.ordinal()) {
                KnockerMemoryStore.addGlobalMark(id, "met");
                KnockerMemoryStore.setFact(id, "echo", "done");
            } else if (phase.ordinal() >= KnockerPhase.CURIOUS.ordinal() && !(this.distanceTo(player) > 16.0F) && this.chat.canSpeakUnprompted(1200)) {
                Set<String> marks = KnockerMemoryStore.globalMarks(id);
                if (!marks.isEmpty()) {
                    KnockerMemoryStore.setFact(id, "echo", "done");
                    KnockerAdvancements.grant(player, "echo");
                    if (marks.contains("killed")) {
                        this.chat.say(player, "мне снилось... что я уже знал тебя. и что я тебя... нет. неважно.");
                        this.thoughts.force(player, "я уже делал это", false, 4);
                    } else {
                        this.chat.say(player, "мы... раньше не встречались?.. ты напоминаешь мне кого-то");
                        this.thoughts.force(player, "я тебя помню", false, 2);
                    }

                    this.rememberEvent("мне показалось, что я знал её в другом мире");
                }
            }
        }
    }

    public void onPlayerDied(ServerPlayerEntity player, DamageSource source) {
        KnockerPhase phase = this.getPhase();
        this.mind.feel(com.theneru.knocker.ai.Emotion.FEAR, 0.6, "игрок погиб у меня на глазах");
        this.mind.feel(com.theneru.knocker.ai.Emotion.SAD, 0.6, "игрок погиб");
        this.mind.rememberPlace("место, где погиб игрок", player.getBlockPos(), "игрок погиб здесь", 3);
        String thought = DEATH_THOUGHTS[phase.ordinal()];
        if (thought != null) {
            this.thoughts.force(player, thought, true, phase.ordinal() >= KnockerPhase.LOVE.ordinal() ? 6 : 2);
        }

        if (phase.ordinal() >= KnockerPhase.OBSESSION.ordinal()) {
            this.playAction("scream");
            this.playSoundFor(player, ModSounds.SCREAM, 0.5F, 0.8F);
        }

        Entity killer = source.getAttacker();
        String what = killer != null ? killer.getName().getString() : source.getName();
        this.rememberEvent("она умерла (" + what + ")");
        if (phase.ordinal() >= KnockerPhase.LOVE.ordinal()
            && killer instanceof LivingEntity mob
            && !(killer instanceof PlayerEntity)
            && !(killer instanceof KnockerEntity)
            && mob.isAlive()) {
            this.guard.revenge(mob);
        }
    }

    private boolean tickShy(PlayerEntity player) {
        if (this.shyCooldown > 0) {
            this.shyCooldown--;
        }

        KnockerPhase phase = this.getPhase();
        if (phase.ordinal() > KnockerPhase.CURIOUS.ordinal() || this.shyCooldown > 0 || this.guard.isFighting() || this.nav.isActive() || this.games.isBusy() || this.tickCounter < this.agreedUntil) {
            return false;
        } else if (!(player instanceof ServerPlayerEntity sp)) {
            return false;
        } else {
            double dist = (double)this.distanceTo(player);
            if (dist > 10.0 || !this.canSee(player) || !KnockerGestures.looksAt(player, this.getEyePos(), 0.6)) {
                return false;
            } else if (this.ticksSinceTalk < (phase == KnockerPhase.WATCHER ? 600 : 2400)) {
                return false;
            } else if (phase == KnockerPhase.CURIOUS && this.random.nextInt(4) != 0) {
                this.shyCooldown = 600;
                return false;
            } else {
                this.shyCooldown = 200;
                this.spawnParticles(ParticleTypes.SMOKE, 15);
                this.playSoundFor(player, ModSounds.GLITCH, 0.4F, 1.2F);
                Vec3d spot = AiKnocker.findHideSpot(sp, 20.0, 32.0, this.random.nextBoolean());
                boolean tree = spot != null && AiKnocker.lastSpotIsTree;
                if (spot != null) {
                    this.movement.teleportTo(spot);
                } else {
                    this.movement
                        .teleportTo(
                            this.getPos()
                                .add(this.getPos().subtract(player.getPos()).multiply(1.0, 0.0, 1.0).normalize().multiply(20.0))
                        );
                }

                if (tree) {
                    this.startPeeking(player, 400 + this.random.nextInt(400));
                }

                return true;
            }
        }
    }

    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!this.getWorld().isClient() && !this.ending.isActive()) {
            if (this.getChosen(128.0) instanceof ServerPlayerEntity sp) {
                AiKnocker.scheduleReturn(sp, this.getObsessionPoints(), 2400 + this.random.nextInt(2400));
                KnockerMemoryStore.addDiary(
                    sp.getUuid(), List.of("она убила меня (день " + (this.getWorld().getTimeOfDay() / 24000L + 1L) + "). но я вернулся")
                );
            }
        }
    }

    public PlayerEntity getChosen(double range) {
        if (this.chosen == null) {
            PlayerEntity p = this.getWorld().getClosestPlayer(this, range);
            if (p != null && !p.isSpectator()) {
                this.choose(p);
                return this.chosen.equals(p.getUuid()) ? p : this.getChosen(range);
            } else {
                return null;
            }
        } else {
            PlayerEntity p = this.getWorld().getPlayerByUuid(this.chosen);
            return p != null && !p.isSpectator() && (double)this.distanceTo(p) <= range ? p : null;
        }
    }

    public void choose(PlayerEntity p) {
        UUID world = KnockerMemoryStore.worldChosen();
        this.chosen = world != null ? world : p.getUuid();
        if (world == null) {
            KnockerMemoryStore.setWorldChosen(this.chosen);
        }
    }

    public boolean isChosen(PlayerEntity p) {
        return this.chosen == null || this.chosen.equals(p.getUuid());
    }

    private void tickStrangers(PlayerEntity mine) {
        KnockerPhase phase = this.getPhase();

        for (PlayerEntity other : this.getWorld().getPlayers()) {
            if (other != mine && !other.isSpectator() && !this.isChosen(other)) {
                double d = (double)this.distanceTo(other);
                if (!(d > 24.0)) {
                    int last = this.strangerTalk.getOrDefault(other.getUuid(), -100000);
                    if (this.tickCounter - last >= 2400 && this.random.nextInt(4) == 0) {
                        this.strangerTalk.put(other.getUuid(), this.tickCounter);

                        String line = switch (phase) {
                            case WATCHER, CURIOUS -> null;
                            case ATTACHED -> "ты кто?..";
                            case LOVE -> "Не подходи к " + genderObj(mine) + ".";
                            case OBSESSION -> "Ещё шаг к " + genderObj(mine) + " — и ты пожалеешь.";
                            case PARANOIA -> "Я ЗНАЮ, ГДЕ ТЫ СПИШЬ. ОТОЙДИ ОТ "
                            + (KnockerGender.get(mine.getUuid()) == KnockerGender.G.MALE ? "НЕГО." : "НЕЁ.");
                        };
                        if (line != null) {
                            other.sendMessage(
                                Text.literal("<Кнокер> ")
                                    .append(Text.literal(line).styled(st -> st.withColor(KnockerThoughts.color(phase)))),
                                false
                            );
                            if (phase == KnockerPhase.PARANOIA) {
                                this.playSoundFor(other, ModSounds.WHISPER, 0.8F, 0.6F);
                            }
                        }
                    }
                }
            }
        }
    }

    private static String genderObj(PlayerEntity p) {
        return KnockerGender.get(p.getUuid()) == KnockerGender.G.MALE ? "нему" : "ней";
    }

    public void handleStranger(PlayerEntity stranger, String message) {
        if (!(this.distanceTo(stranger) > 32.0F)) {
            int last = this.strangerTalk.getOrDefault(stranger.getUuid(), -100000);
            if (this.tickCounter - last >= 200) {
                this.strangerTalk.put(stranger.getUuid(), this.tickCounter);
                KnockerPhase phase = this.getPhase();
                String line = this.chat.getBrain().pick(STRANGER_LINES[phase.ordinal()]);
                stranger.sendMessage(
                    Text.literal("<Кнокер> ")
                        .append(Text.literal(line).styled(st -> st.withColor(KnockerThoughts.color(phase)))),
                    false
                );
                this.rememberEvent("со мной пытался говорить кто-то чужой: " + stranger.getName().getString());
                this.mood.onJealous();
                if (phase.ordinal() >= KnockerPhase.LOVE.ordinal()) {
                    PlayerEntity mine = this.getChosen(128.0);
                    if (mine != null) {
                        this.chat.say(mine, "С тобой тут " + stranger.getName().getString() + "... кто это?");
                    }
                }
            }
        }
    }

    public void comeTo(PlayerEntity player) {
        if (!this.movement.teleportBehind(player)) {
            this.movement.teleportTo(player.getPos());
        }
    }

    public void playSoundFor(PlayerEntity player, SoundEvent sound, float volume, float pitch) {
        this.getWorld()
            .playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundCategory.HOSTILE, volume, pitch);
    }

    public void playSoundAtSelf(SoundEvent sound, float volume, float pitch) {
        this.getWorld().playSound(null, this.getX(), this.getEyeY(), this.getZ(), sound, SoundCategory.HOSTILE, volume, pitch);
    }

    public void spawnParticles(ParticleEffect type, int count) {
        if (this.getWorld() instanceof ServerWorld world) {
            world.spawnParticles(type, this.getX(), this.getY() + 1.5, this.getZ(), count, 0.3, 0.3, 0.3, 0.0);
        }
    }

    public int getObsessionPoints() {
        return (Integer)this.dataTracker.get(OBSESSION_POINTS);
    }

    public void setObsessionPoints(int points) {
        this.dataTracker.set(OBSESSION_POINTS, Math.max(0, Math.min(1000, points)));
    }

    private static final int[] PHASE_THRESHOLDS = {100, 250, 400, 600, 800};

    /**
     * 2.0: points still grow from time, talks and storms, but stop just below the next phase
     * until that phase's experiences are lived through (see KnockerMind#milestoneMet).
     * /obsession sets points directly and is not limited.
     */
    public void addObsession(int amount) {
        int next = this.getObsessionPoints() + amount;
        if (amount > 0 && !this.getWorld().isClient) {
            for (int i = 0; i < PHASE_THRESHOLDS.length; i++) {
                if (this.getObsessionPoints() < PHASE_THRESHOLDS[i] && next >= PHASE_THRESHOLDS[i] && !this.mind.milestoneMet(i + 1)) {
                    next = PHASE_THRESHOLDS[i] - 1;
                    break;
                }
            }
        }
        this.setObsessionPoints(next);
    }

    public KnockerPhase getPhase() {
        int points = this.getObsessionPoints();
        if (points < 100) {
            return KnockerPhase.WATCHER;
        } else if (points < 250) {
            return KnockerPhase.CURIOUS;
        } else if (points < 400) {
            return KnockerPhase.ATTACHED;
        } else if (points < 600) {
            return KnockerPhase.LOVE;
        } else {
            return points < 800 ? KnockerPhase.OBSESSION : KnockerPhase.PARANOIA;
        }
    }

    public void markOwnDrop(ItemEntity item) {
        if (this.ownDrops.size() > 64) {
            this.ownDrops.clear();
        }

        this.ownDrops.add(item.getUuid());
    }

    public boolean isOwnDrop(ItemEntity item) {
        return this.ownDrops.contains(item.getUuid());
    }

    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("ObsessionPoints", this.getObsessionPoints());
        this.mind.writeNbt(nbt);
        nbt.putInt("StealCooldown", this.steal.getStealCooldown());
        nbt.putBoolean("HasHome", this.homePos != null);
        nbt.putBoolean("OwnBed", this.ownBedPlaced);
        nbt.putInt("LastPhaseSeen", this.lastPhaseSeen);
        if (this.chosen != null) {
            nbt.putUuid("Chosen", this.chosen);
        }

        nbt.putInt("ObsessedTicks", this.obsessedTicks);
        this.ending.writeNbt(nbt);
        NbtList eventList = new NbtList();

        for (String e : this.events) {
            eventList.add(NbtString.of(e));
        }

        nbt.put("Events", eventList);
        if (this.homePos != null) {
            nbt.putInt("HomeX", this.homePos.getX());
            nbt.putInt("HomeY", this.homePos.getY());
            nbt.putInt("HomeZ", this.homePos.getZ());
        }

        this.chat.getBrain().writeNbt(nbt);
        this.observer.writeNbt(nbt);
        this.items.writeNbt(nbt);
        this.help.writeNbt(nbt, this.getRegistryManager());
    }

    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        this.setObsessionPoints(nbt.getInt("ObsessionPoints"));
        this.mind.readNbt(nbt);
        this.steal.setStealCooldown(nbt.getInt("StealCooldown"));
        this.ownBedPlaced = nbt.getBoolean("OwnBed");
        this.lastPhaseSeen = nbt.contains("LastPhaseSeen") ? nbt.getInt("LastPhaseSeen") : -1;
        this.chosen = nbt.containsUuid("Chosen") ? nbt.getUuid("Chosen") : null;
        this.obsessedTicks = nbt.getInt("ObsessedTicks");
        this.ending.readNbt(nbt);
        this.events.clear();
        NbtList eventList = nbt.getList("Events", 8);

        for (int i = 0; i < eventList.size(); i++) {
            this.events.addLast(eventList.getString(i));
        }

        if (nbt.getBoolean("HasHome")) {
            this.homePos = new BlockPos(nbt.getInt("HomeX"), nbt.getInt("HomeY"), nbt.getInt("HomeZ"));
        }

        this.chat.getBrain().readNbt(nbt);
        this.observer.readNbt(nbt);
        this.items.readNbt(nbt);
        this.help.readNbt(nbt, this.getRegistryManager());
        this.trips.resetAfterLoad();
    }

    public void handlePlayerMessage(PlayerEntity player, String message) {
        this.ticksSinceTalk = 0;
        this.chat.handlePlayerMessage(player, message);
    }

    public KnockerChat getChat() {
        return this.chat;
    }

    public KnockerLook getLook() {
        return KnockerLook.of((Integer)this.dataTracker.get(LOOK));
    }

    private void updateLook() {
        KnockerLook look;
        if (this.guard.isFighting()) {
            look = KnockerLook.PSY;
        } else if (this.scareLookTicks > 0) {
            look = KnockerLook.PYRO;
        } else if (this.movement.isGoingToChest()) {
            look = KnockerLook.THEFT;
        } else if (this.angerTicks <= 0 && this.getPhase().ordinal() < KnockerPhase.LOVE.ordinal()) {
            look = KnockerLook.DEFAULT;
        } else {
            look = KnockerLook.ANGRY;
        }

        if (look.ordinal() != (Integer)this.dataTracker.get(LOOK)) {
            this.dataTracker.set(LOOK, look.ordinal());
        }

        int pose = 0;
        if (this.items.isEating()) {
            pose = 1;
        } else if (this.actions.isSitting()) {
            pose = 2;
        } else if (this.homePos != null
            && this.getWorld().isNight()
            && this.getNavigation().isIdle()
            && this.squaredDistanceTo(Vec3d.ofCenter(this.homePos)) < 6.25) {
            pose = 2;
        }

        if (pose != (Integer)this.dataTracker.get(ACTION_POSE)) {
            this.dataTracker.set(ACTION_POSE, pose);
        }
    }

    public void syncMood(int ordinal) {
        if ((Integer)this.dataTracker.get(MOOD) != ordinal) {
            this.dataTracker.set(MOOD, ordinal);
        }
    }

    public KnockerMood.Mood getMoodClient() {
        int i = (Integer)this.dataTracker.get(MOOD);
        return KnockerMood.Mood.values()[Math.max(0, Math.min(KnockerMood.Mood.values().length - 1, i))];
    }

    public KnockerHelp getHelp() {
        return this.help;
    }

    public KnockerActions getActions() {
        return this.actions;
    }

    public KnockerMood getMood() {
        return this.mood;
    }

    public boolean isCrouchingDown() {
        return (Boolean)this.dataTracker.get(CROUCHING);
    }

    public void setCrouchingDown(boolean value) {
        if (this.isCrouchingDown() != value) {
            this.dataTracker.set(CROUCHING, value);
        }
    }

    public int getNod() {
        return (Integer)this.dataTracker.get(NOD);
    }

    public void setNod(int type) {
        if (this.getNod() != type) {
            this.dataTracker.set(NOD, type);
        }
    }

    public int getActionPose() {
        return (Integer)this.dataTracker.get(ACTION_POSE);
    }

    public void showScareLook() {
        this.scareLookTicks = 60;
        this.updateLook();
    }

    public void onInsulted() {
        this.angerTicks = 600;
        this.addObsession(-5);
        PlayerEntity who = this.getChosen(64.0);
        if (who != null) {
            this.mood.onInsult(who);
        }

        this.rememberEvent("она меня оскорбила");
    }

    public boolean damage(DamageSource source, float amount) {
        if (this.getWorld().isClient()) {
            return super.damage(source, amount);
        } else {
            boolean byPlayer = source.getAttacker() instanceof PlayerEntity;
            boolean forced = source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY);
            if (!byPlayer && !forced && amount >= this.getHealth() - 1.0F) {
                amount = Math.max(0.0F, this.getHealth() - 1.0F);
            }

            boolean hurt = super.damage(source, amount);
            if (hurt) {
                this.lastHurtTick = this.tickCounter;
            }

            if (hurt && byPlayer) {
                this.ending.onHit();
                if (source.getAttacker() instanceof PlayerEntity hitter && this.isChosen(hitter)) {
                    this.mood.onHurt(hitter);
                }

                this.angerTicks = 1200;
                this.addObsession(-10);
                if (this.tickCounter - this.lastHitMemoryTick > 600) {
                    this.lastHitMemoryTick = this.tickCounter;
                    this.rememberEvent("она меня ударила");
                }
            }

            return hurt;
        }
    }

    private void tickRegen() {
        if (this.tickCounter - this.lastHurtTick >= 100 && !(this.getHealth() >= this.getMaxHealth())) {
            if (this.tickCounter % (this.guard.isFighting() ? 40 : 20) == 0) {
                this.heal(1.0F);
            }
        }
    }

    public boolean isAway() {
        return this.trips.isAway();
    }

    public void rememberEvent(String event) {
        long day = this.getWorld().getTimeOfDay() / 24000L + 1L;
        this.events.addLast("(день " + day + ") " + event);

        while (this.events.size() > 40) {
            this.events.removeFirst();
        }
    }

    public List<String> getEvents() {
        return List.copyOf(this.events);
    }

    public KnockerEnding getEnding() {
        return this.ending;
    }

    public KnockerItems getItems() {
        return this.items;
    }

    public BlockPos getHomePos() {
        return this.homePos;
    }

    public KnockerGames getGames() {
        return this.games;
    }

    public KnockerStories getStories() {
        return this.stories;
    }

    public KnockerNav getNav() {
        return this.nav;
    }

    public KnockerDoors getDoors() {
        return this.doors;
    }

    public KnockerQuestions getQuestions() {
        return this.questions;
    }

    public KnockerHaunt getHaunt() {
        return this.haunt;
    }

    public KnockerThoughts getThoughts() {
        return this.thoughts;
    }

    public KnockerGuard getGuard() {
        return this.guard;
    }

    public KnockerMovement getKnockerMovement() {
        return this.movement;
    }

    public KnockerObserver getObserver() {
        return this.observer;
    }

    private int agreedUntil = 0;

    /** Knocker agreed to do something: early-phase scare behaviours step aside for a while. */
    public void beginAgreedAction(int ticks) {
        this.peekTicks = 0;
        this.agreedUntil = Math.max(this.agreedUntil, this.tickCounter + ticks);
    }

    public boolean inAgreedAction() {
        return this.tickCounter < this.agreedUntil && this.nav.isActive();
    }

    public com.theneru.knocker.ai.KnockerMind getMind() {
        return this.mind;
    }

    public KnockerGestures getGestures() {
        return this.gestures;
    }

    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (this.getWorld().isClient()) {
            return ActionResult.SUCCESS;
        } else if (hand != Hand.MAIN_HAND || this.isAway()) {
            return ActionResult.PASS;
        } else if (!this.isChosen(player)) {
            Vec3d push = player.getPos().subtract(this.getPos()).multiply(1.0, 0.0, 1.0).normalize().multiply(0.8);
            player.setVelocity(push.x, 0.3, push.z);
            player.velocityModified = true;
            this.handleStranger(player, "");
            return ActionResult.CONSUME;
        } else {
            ItemStack stack = player.getStackInHand(hand);
            if (stack.isEmpty()) {
                int p = this.getPhase().ordinal();
                if (p >= KnockerPhase.ATTACHED.ordinal()) {
                    this.spawnParticles(ParticleTypes.HEART, 3);
                }

                if (this.touchCooldown <= this.tickCounter) {
                    this.touchCooldown = this.tickCounter + 600;
                    this.mood.onTouch(player);
                    this.addObsession(1);
                    this.rememberEvent("она прикоснулась ко мне");
                }

                if (this.tickCounter - this.touchTalkTick > 100) {
                    this.touchTalkTick = this.tickCounter;
                    this.chat.say(player, this.chat.getBrain().pick(TOUCH_LINES[p]));
                    this.thoughts.onTouch(player, this.getPhase());
                    if (p == KnockerPhase.ATTACHED.ordinal() || p == KnockerPhase.LOVE.ordinal()) {
                        this.playAction("shy");
                    } else if (p >= KnockerPhase.OBSESSION.ordinal()) {
                        this.playAction("head_tilt");
                    }
                }

                return ActionResult.CONSUME;
            } else if (!KnockerGiftUtils.isGift(stack)) {
                return ActionResult.PASS;
            } else {
                ItemStack gift = stack.copyWithCount(1);
                if (!player.getAbilities().creativeMode) {
                    stack.decrement(1);
                }

                this.items.onGiftPickup(gift, player);
                return ActionResult.CONSUME;
            }
        }
    }

    public boolean canPickUpLoot() {
        return false;
    }
}
