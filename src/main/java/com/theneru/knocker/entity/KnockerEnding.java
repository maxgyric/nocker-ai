package com.theneru.knocker.entity;

import com.theneru.knocker.AiKnocker;
import com.theneru.knocker.KnockerAdvancements;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.KnockerMemoryStore;
import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerMessages;
import com.theneru.knocker.util.KnockerWords;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.util.math.Vec3d;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.text.Text;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BlockFace;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.block.LanternBlock;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.world.Heightmap.Type;

public class KnockerEnding {
    public static final String GONE_TAG = "aiknocker_gone";
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private boolean done = false;
    private KnockerEnding.Stage stage = KnockerEnding.Stage.NONE;
    private int stageTick = 0;
    private int nextTryTick = 0;
    private PlayerEntity target = null;
    private BlockPos basement = null;
    private boolean caged = false;
    private int basementSince = -1;
    private int lastBreakfastDay = -1;
    private boolean glassBroken = false;
    private int leaveTimer = 0;

    public KnockerEnding(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
    }

    public boolean isActive() {
        return this.stage != KnockerEnding.Stage.NONE;
    }

    public boolean tick(PlayerEntity player) {
        int now = this.knocker.tickCounter;
        switch (this.stage) {
            case NONE:
                this.tickEscape(player);
                if (this.done && this.knocker.getObsessionPoints() < 950) {
                    this.done = false;
                    this.nextTryTick = now + 1200;
                }

                if (!this.done && player != null && now >= this.nextTryTick) {
                    if (this.knocker.getObsessionPoints() >= 1000 && this.knocker.getWorld().isNight()) {
                        if (!(this.knocker.distanceTo(player) > 24.0F) && !this.knocker.getGuard().isFighting() && !this.knocker.isAway()) {
                            this.startAsking(player);
                            return true;
                        }

                        return false;
                    }

                    return false;
                }

                return false;
            case ASKING:
                if (this.target != null && !this.target.isRemoved() && this.target.isAlive()) {
                    this.knocker.getNavigation().stop();
                    this.knocker.getLookControl().lookAt(this.target, 90.0F, 90.0F);
                    if (now - this.stageTick == 60) {
                        this.knocker.getChat().say(this.target, "Ответь мне.");
                    }

                    if (now - this.stageTick > 1200) {
                        this.refused();
                    }

                    return true;
                }

                this.stage = KnockerEnding.Stage.NONE;
                this.nextTryTick = now + 2400;
                return false;
            case GOOD:
                this.tickGood(now - this.stageTick);
                return true;
            case BAD:
                this.tickBad(now - this.stageTick);
                return true;
            case BASEMENT:
                this.tickBasement(now - this.stageTick);
                return true;
            default:
                return false;
        }
    }

    private void startAsking(PlayerEntity player) {
        this.target = player;
        this.stage = KnockerEnding.Stage.ASKING;
        this.stageTick = this.knocker.tickCounter;
        this.movement.appearInFront(player);
        this.knocker.playSoundFor(player, ModSounds.STINGER, 0.8F, 0.8F);
        this.knocker.getChat().say(player, "Ты останешься со мной навсегда?");
        this.knocker.getThoughts().force(player, "сейчас... или никогда", false, 6);
    }

    public boolean onChat(PlayerEntity player, String message) {
        if (this.stage != KnockerEnding.Stage.ASKING) {
            return this.stage == KnockerEnding.Stage.GOOD || this.stage == KnockerEnding.Stage.BAD || this.stage == KnockerEnding.Stage.BASEMENT;
        } else {
            String norm = KnockerMessages.normalize(message);
            boolean yes = KnockerMessages.containsAny(
                    norm, "да", "останусь", "я останусь", "навсегда", "останусь с тобой", "конечно", "хорошо", "ладно", "согласна", "я твоя"
                )
                || KnockerMessages.containsAny(norm, KnockerWords.I_AM_YOURS);
            boolean no = KnockerMessages.containsAny(norm, KnockerWords.NO)
                || KnockerMessages.containsAny(norm, KnockerWords.GO_AWAY)
                || KnockerMessages.containsAny(norm, KnockerWords.INSULT_PHRASES)
                || KnockerMessages.containsAny(norm, KnockerWords.BYE)
                || KnockerMessages.containsAny(norm, "не останусь", "никогда", "ни за что", "уйду", "я уйду");
            if (no && !norm.contains(" не нет ")) {
                this.refused();
            } else if (yes) {
                this.startGood();
            } else {
                this.knocker.getChat().say(player, "Да или нет?");
            }

            return true;
        }
    }

    public void onHit() {
        if (this.stage == KnockerEnding.Stage.ASKING) {
            this.startBad();
        }
    }

    private void refused() {
        if (this.knocker.getRandom().nextBoolean()) {
            this.startBasement();
        } else {
            this.startBad();
        }
    }

    private void startGood() {
        this.stage = KnockerEnding.Stage.GOOD;
        this.stageTick = this.knocker.tickCounter;
        this.knocker.getChat().say(this.target, "...Я знал.");
        this.target.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 140, 0, false, false));
        this.target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 80, 0, false, false));
    }

    private void tickGood(int t) {
        if (t == 40) {
            this.knocker.getThoughts().force(this.target, "ОНА СКАЗАЛА ДА", true, 6);
        }

        if (t == 70) {
            BlockPos center = this.buildCage(this.target);
            this.basement = center;
            this.caged = true;
            this.target.requestTeleport((double)center.getX() + 0.5, (double)center.getY(), (double)center.getZ() + 0.5);
            this.movement.teleportTo(new Vec3d((double)center.getX() + 0.5, (double)center.getY(), (double)center.getZ() + 3.5));
        }

        if (t == 110) {
            title(this.target, "§dНАВСЕГДА ВМЕСТЕ", "§7Концовка: ты осталась... здесь");
            KnockerAdvancements.grant(this.target, "forever");
            this.knocker.playAction("shy");
        }

        if (t == 180) {
            this.knocker.getChat().say(this.target, "Не бойся. Это не клетка. Это чтобы тебя никто не забрал.");
        }

        if (t == 300) {
            this.knocker.getChat().say(this.target, "Я буду приносить тебе еду. Каждое утро. И книги... ты же любишь читать?");
        }

        if (t == 420) {
            this.knocker.getChat().say(this.target, "Теперь ты никуда не уйдёшь. И я тоже.");
            this.knocker.setObsessionPoints(650);
            this.knocker.rememberEvent("она сказала «да», и я поселил её в стеклянной комнате под землёй, чтобы никто не забрал");
            this.finish();
        }
    }

    private BlockPos buildCage(PlayerEntity player) {
        World world = this.knocker.getWorld();
        BlockPos home = this.knocker.getHomePos() != null ? this.knocker.getHomePos() : player.getBlockPos();
        int floorY = Math.max(world.getBottomY() + 2, home.getY() - 14);
        BlockPos c = new BlockPos(home.getX(), floorY, home.getZ());

        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                for (int y = -1; y <= 4; y++) {
                    BlockPos p = c.add(x, y, z);
                    boolean wall = Math.abs(x) == 5 || Math.abs(z) == 5 || y == -1 || y == 4;
                    boolean glass = !wall && (Math.abs(x) == 2 || Math.abs(z) == 2 || y == 3) && Math.abs(x) <= 2 && Math.abs(z) <= 2;
                    BlockState st = wall
                        ? Blocks.DEEPSLATE_BRICKS.getDefaultState()
                        : (glass ? Blocks.GLASS.getDefaultState() : Blocks.AIR.getDefaultState());
                    world.setBlockState(p, st);
                }
            }
        }

        for (int i = -4; i <= 4; i++) {
            for (int y = 0; y <= 2; y++) {
                world.setBlockState(c.add(i, y, -4), Blocks.BOOKSHELF.getDefaultState());
                world.setBlockState(c.add(-4, y, i), Blocks.BOOKSHELF.getDefaultState());
            }
        }

        world.setBlockState(c.add(3, 3, 3), (BlockState)Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        world.setBlockState(c.add(-3, 3, 3), (BlockState)Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        world.setBlockState(c.add(0, 0, 4), Blocks.DARK_OAK_STAIRS.getDefaultState());
        BlockState bed = (BlockState)Blocks.PINK_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH);
        world.setBlockState(c.add(-1, 0, 0), (BlockState)bed.with(BedBlock.PART, BedPart.FOOT));
        world.setBlockState(c.add(-1, 0, -1), (BlockState)bed.with(BedBlock.PART, BedPart.HEAD));

        for (int x = 0; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                world.setBlockState(c.add(x, 0, z), Blocks.RED_CARPET.getDefaultState());
            }
        }

        world.setBlockState(c.add(-1, 0, 1), Blocks.RED_CARPET.getDefaultState());
        world.setBlockState(c.add(1, 2, 1), (BlockState)Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        buildHatch(world, c.add(4, 0, 4));
        this.glassBroken = false;
        return c;
    }

    private static void buildHatch(World world, BlockPos bottom) {
        int surface = world.getTopY(Type.MOTION_BLOCKING_NO_LEAVES, bottom.getX(), bottom.getZ());
        int hatchY = Math.max(bottom.getY() + 6, surface - 1);
        BlockState wall = Blocks.DEEPSLATE_BRICKS.getDefaultState();
        BlockState ladder = (BlockState)Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.NORTH);

        for (int y = bottom.getY(); y < hatchY; y++) {
            BlockPos p = new BlockPos(bottom.getX(), y, bottom.getZ());
            world.setBlockState(p.south(), wall);
            if (y > bottom.getY() + 4) {
                for (Direction d : new Direction[]{Direction.NORTH, Direction.EAST, Direction.WEST}) {
                    if (!world.getBlockState(p.offset(d)).isSolidBlock(world, p.offset(d))) {
                        world.setBlockState(p.offset(d), wall);
                    }
                }
            }

            world.setBlockState(p, ladder);
        }

        BlockPos hatch = new BlockPos(bottom.getX(), hatchY, bottom.getZ());
        world.setBlockState(
            hatch,
            (BlockState)((BlockState)Blocks.IRON_TRAPDOOR.getDefaultState().with(TrapdoorBlock.FACING, Direction.NORTH))
                .with(TrapdoorBlock.HALF, BlockHalf.TOP)
        );
        BlockPos nook = hatch.down().west();
        world.setBlockState(nook.down(), wall);
        world.setBlockState(nook.up(), wall);
        world.setBlockState(
            nook,
            (BlockState)((BlockState)Blocks.LEVER.getDefaultState().with(LeverBlock.FACE, BlockFace.CEILING))
                .with(LeverBlock.FACING, Direction.EAST)
        );
        world.setBlockState(hatch.up(), Blocks.AIR.getDefaultState());
    }

    private void startBad() {
        this.stage = KnockerEnding.Stage.BAD;
        this.stageTick = this.knocker.tickCounter;
        this.knocker.onInsulted();
        this.knocker.showScareLook();
        this.knocker.playAction("scream");
        this.knocker.playSoundFor(this.target, ModSounds.SCREAM, 0.6F, 0.8F);
        this.knocker.getChat().say(this.target, "НЕТ?");
        this.knocker.getThoughts().force(this.target, "НЕТ НЕТ НЕТ НЕТ НЕТ", true, 0);
        this.target.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 200, 0, false, false));
    }

    private void tickBad(int t) {
        if (t == 40) {
            this.movement.appearInFront(this.target);
            this.knocker.playSoundFor(this.target, ModSounds.LAUGH_DISTORTED, 0.8F, 1.0F);
            this.knocker.getChat().say(this.target, "ЕСЛИ НЕ МНОЙ — ТО НИКЕМ.");
        }

        if (t == 90) {
            this.knocker.playAction("break");
            title(this.target, "§4ЕСЛИ НЕ МНОЙ — ТО НИКЕМ", "§7Концовка: ты ушла");
            KnockerAdvancements.grant(this.target, "nobody");
            this.target.damage(this.knocker.getDamageSources().mobAttack(this.knocker), 1000.0F);
        }

        if (t == 110) {
            ItemStack note = new ItemStack(Items.PAPER);
            note.set(DataComponentTypes.CUSTOM_NAME, Text.literal("§7ты сама выбрала"));
            this.knocker.dropStack(note);
            if (this.target instanceof ServerPlayerEntity sp) {
                KnockerMemoryStore.addGlobalMark(sp.getUuid(), "killed");
                KnockerMemoryStore.forgetExcept(sp.getUuid(), "мне снится, что я уже убил её однажды. она сказала «нет». но это просто сон... правда?");
                AiKnocker.scheduleReturn(sp, 0, 6000);
            }

            this.finish();
            this.knocker.discard();
        }
    }

    private void startBasement() {
        this.stage = KnockerEnding.Stage.BASEMENT;
        this.stageTick = this.knocker.tickCounter;
        this.knocker.onInsulted();
        this.knocker.getChat().say(this.target, "...Нет?");
        this.knocker.getThoughts().force(this.target, "она не понимает. я ей помогу.", false, 3);
        this.knocker.playSoundFor(this.target, ModSounds.STINGER, 0.8F, 0.7F);
        this.target.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 220, 0, false, false));
        this.target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 120, 0, false, false));
    }

    private void tickBasement(int t) {
        if (t == 40) {
            this.knocker.getChat().say(this.target, "Тогда я не дам тебе уйти.");
        }

        if (t == 90) {
            BlockPos center = this.buildBasement(this.target);
            this.basement = center;
            this.caged = false;
            this.target.requestTeleport((double)center.getX() + 0.5, (double)center.getY(), (double)center.getZ() + 0.5);
            this.movement.teleportTo(new Vec3d((double)center.getX() + 1.5, (double)center.getY(), (double)center.getZ() + 1.5));
            this.knocker.playSoundFor(this.target, ModSounds.KNOCK, 1.0F, 0.8F);
        }

        if (t == 130) {
            title(this.target, "§4ТЫ НИКУДА НЕ УЙДЁШЬ", "§7Концовка: подвал");
            KnockerAdvancements.grant(this.target, "basement");
            this.knocker.playAction("head_tilt");
        }

        if (t == 200) {
            this.knocker.getChat().say(this.target, "Здесь тихо. Никого нет. Только мы.");
        }

        if (t == 300) {
            this.knocker.getChat().say(this.target, "Можешь попробовать выбраться... хе-хе. Я подожду.");
            this.knocker.setObsessionPoints(850);
            this.knocker.rememberEvent("она сказала «нет», и я запер её в подвале под землёй");
            this.stage = KnockerEnding.Stage.NONE;
            this.nextTryTick = this.knocker.tickCounter + KnockerConfig.ticks(KnockerConfig.endingRetry);
        }
    }

    private void tickEscape(PlayerEntity player) {
        if (this.basement != null && player != null && this.knocker.tickCounter % 40 == 0) {
            double dy = player.getY() - (double)this.basement.getY();
            boolean inside = player.squaredDistanceTo(Vec3d.ofCenter(this.basement)) <= 225.0 && dy <= 8.0;
            if (inside && !this.caged) {
                if (this.basementSince < 0) {
                    this.basementSince = this.knocker.tickCounter;
                }

                if (this.knocker.tickCounter - this.basementSince > 6000) {
                    this.basementSince = -1;
                    this.basement = null;
                    BlockPos up = this.knocker.getWorld().getTopPosition(Type.MOTION_BLOCKING_NO_LEAVES, player.getBlockPos());
                    BlockPos home = this.knocker.getHomePos();
                    BlockPos out = home != null ? home.up() : up;
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60, 0, false, false));
                    player.requestTeleport((double)out.getX() + 0.5, (double)out.getY(), (double)out.getZ() + 0.5);
                    this.knocker.getChat().say(player, "...иди. в этот раз я тебя отпускаю. в этот раз.");
                    this.knocker.rememberEvent("я выпустил её из подвала");
                    return;
                }
            }

            if (!inside) {
                this.basementSince = -1;
            }

            if (inside && this.caged) {
                Vec3d rel = player.getPos().subtract(Vec3d.ofBottomCenter(this.basement));
                boolean inGlass = Math.abs(rel.x) < 2.0 && Math.abs(rel.z) < 2.0;
                if (inGlass && !this.glassBroken) {
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, 80, 1, false, false));
                } else if (!inGlass && !this.glassBroken) {
                    this.glassBroken = true;
                    this.knocker.getLookControl().lookAt(player, 90.0F, 90.0F);
                    this.knocker.playSoundFor(player, ModSounds.STINGER, 0.6F, 0.6F);
                    this.knocker
                        .getChat()
                        .say(
                            player,
                            this.knocker
                                .getChat()
                                .getBrain()
                                .pick(new String[]{"...ты разбила стекло.", "Зачем ты это сделала?..", "Тебе было плохо в нашей комнате?"})
                        );
                    this.knocker.getThoughts().force(player, "она хочет уйти.", false, 4);
                    this.leaveTimer = 3;
                }

                if (this.leaveTimer > 0 && --this.leaveTimer <= 2) {
                    this.leaveTimer = 0;
                    this.knocker
                        .getChat()
                        .say(
                            player,
                            this.knocker
                                .getChat()
                                .getBrain()
                                .pick(
                                    new String[]{
                                        "Люк наверху открывается рычагом. Иди... если хочешь.",
                                        "Я не буду держать. Наверху люк. Но я буду ждать.",
                                        "Иди. Я подожду наверху. Я всегда жду."
                                    }
                                )
                        );
                    this.knocker.spawnParticles(ParticleTypes.LARGE_SMOKE, 15);
                    BlockPos home = this.knocker.getHomePos();
                    BlockPos top = this.knocker.getWorld().getTopPosition(Type.MOTION_BLOCKING_NO_LEAVES, home != null ? home : this.basement);
                    this.movement.teleportTo(Vec3d.ofBottomCenter(top));
                }

                if (!this.glassBroken) {
                    int day = (int)(this.knocker.getWorld().getTimeOfDay() / 24000L);
                    long time = this.knocker.getWorld().getTimeOfDay() % 24000L;
                    if (day != this.lastBreakfastDay && time > 0L && time < 3000L) {
                        this.lastBreakfastDay = day;
                        ItemStack food = new ItemStack(this.knocker.getRandom().nextBoolean() ? Items.BREAD : Items.COOKED_CHICKEN, 3);
                        ItemStack book = new ItemStack(Items.BOOK);
                        this.knocker
                            .getWorld()
                            .spawnEntity(
                                new ItemEntity(this.knocker.getWorld(), player.getX(), player.getY() + 0.5, player.getZ(), food)
                            );
                        if (this.knocker.getRandom().nextInt(3) == 0) {
                            this.knocker
                                .getWorld()
                                .spawnEntity(
                                    new ItemEntity(this.knocker.getWorld(), player.getX(), player.getY() + 0.5, player.getZ(), book)
                                );
                        }

                        this.knocker
                            .getChat()
                            .say(
                                player,
                                this.knocker
                                    .getChat()
                                    .getBrain()
                                    .pick(new String[]{"Доброе утро. Завтрак.", "Я принёс тебе поесть... ешь, пожалуйста", "Ты хорошо спала? Я смотрел."})
                            );
                    }
                }
            } else if (!inside) {
                this.basement = null;
                if (this.caged) {
                    this.caged = false;
                    this.glassBroken = false;
                    this.knocker.rememberEvent("она разбила стекло и ушла из нашей комнаты");
                    this.knocker
                        .getChat()
                        .say(
                            player,
                            this.knocker.getRandom().nextBoolean()
                                ? "Ты разбила стекло... Тебе было плохо со мной?"
                                : "Зачем?.. Я же всё для тебя сделал. Ладно. Я буду рядом. Всегда."
                        );
                    this.knocker.addObsession(100);
                    this.knocker.getThoughts().force(player, "она ушла. ОНА УШЛА.", true, 4);
                } else {
                    this.knocker.rememberEvent("она выбралась из подвала");
                    this.knocker
                        .getChat()
                        .say(
                            player,
                            this.knocker.getRandom().nextBoolean()
                                ? "Выбралась?.. Хе-хе. Умница. Но я всё равно рядом."
                                : "ТЫ ВЫБРАЛАСЬ. Ничего... В следующий раз я построю глубже."
                        );
                    this.knocker.playSoundFor(player, ModSounds.LAUGH_DISTORTED, 0.6F, 1.0F);
                }
            }
        }
    }

    private BlockPos buildBasement(PlayerEntity player) {
        World world = this.knocker.getWorld();
        int floorY = Math.max(world.getBottomY() + 2, player.getBlockY() - 14);
        BlockPos c = new BlockPos(player.getBlockX(), floorY, player.getBlockZ());

        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int y = -1; y <= 3; y++) {
                    BlockPos p = c.add(x, y, z);
                    boolean wall = Math.abs(x) == 3 || Math.abs(z) == 3 || y == -1 || y == 3;
                    world.setBlockState(p, wall ? Blocks.COBBLED_DEEPSLATE.getDefaultState() : Blocks.AIR.getDefaultState());
                }
            }
        }

        world.setBlockState(c.add(0, 2, 0), (BlockState)Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        BlockState bed = (BlockState)Blocks.BLACK_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH);
        world.setBlockState(c.add(-2, 0, -1), (BlockState)bed.with(BedBlock.PART, BedPart.FOOT));
        world.setBlockState(c.add(-2, 0, -2), (BlockState)bed.with(BedBlock.PART, BedPart.HEAD));
        BlockPos chestPos = c.add(2, 0, -2);
        world.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
        if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
            String[] notes = new String[]{
                "день 1. я смотрел, как ты спишь",
                "ты сказала «нет». ты не это имела в виду",
                "здесь тебя никто не найдёт. кроме меня",
                "я считаю твои вдохи",
                "ты моя"
            };

            for (int i = 0; i < notes.length; i++) {
                ItemStack note = new ItemStack(Items.PAPER);
                note.set(DataComponentTypes.CUSTOM_NAME, Text.literal("§7" + notes[i]));
                chest.setStack(i * 2, note);
            }

            ItemStack pick = new ItemStack(Items.STONE_PICKAXE);
            pick.set(DataComponentTypes.CUSTOM_NAME, Text.literal("§8если сможешь"));
            chest.setStack(13, pick);
            chest.setStack(15, new ItemStack(Items.BREAD, 8));
            chest.setStack(16, new ItemStack(Items.APPLE, 4));
            chest.setStack(17, new ItemStack(Items.TORCH, 8));
        }

        return c;
    }

    private void finish() {
        this.done = true;
        this.stage = KnockerEnding.Stage.NONE;
        this.nextTryTick = Integer.MAX_VALUE;
    }

    private static void title(PlayerEntity player, String title, String subtitle) {
        if (player instanceof ServerPlayerEntity sp) {
            sp.networkHandler.sendPacket(new TitleFadeS2CPacket(20, 100, 40));
            sp.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(subtitle)));
            sp.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(title)));
        }
    }

    public void writeNbt(NbtCompound nbt) {
        nbt.putBoolean("EndingDone", this.done);
        if (this.basement != null) {
            nbt.putLong("Basement", this.basement.asLong());
        }

        nbt.putBoolean("Caged", this.caged);
    }

    public void readNbt(NbtCompound nbt) {
        this.done = nbt.getBoolean("EndingDone");
        this.basement = nbt.contains("Basement") ? BlockPos.fromLong(nbt.getLong("Basement")) : null;
        this.caged = nbt.getBoolean("Caged");
    }

    private static enum Stage {
        NONE,
        ASKING,
        GOOD,
        BAD,
        BASEMENT;
    }
}
