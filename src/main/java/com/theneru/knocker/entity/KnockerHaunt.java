package com.theneru.knocker.entity;

import com.theneru.knocker.AiKnocker;
import com.theneru.knocker.KnockerAdvancements;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.KnockerMemoryStore;
import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerPhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.Formatting;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.text.Text;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.block.ShapeContext;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.entity.SignText;
import net.minecraft.text.RawFilteredPair;
import net.minecraft.component.type.WrittenBookContentComponent;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.util.math.Direction.Type;

import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;

public class KnockerHaunt {
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private final Random random = new Random();
    private int nextPeekTick = -1;
    private int nextTorchTick = 0;
    private int torchesThisNight = 0;
    private long lastPorchDay = -1L;
    private int nextFakeTick = -1;
    private int nextWindowTick = 0;
    private long lastWindowNight = -1L;
    private int jealousTalkTick = -100000;
    private int watchedTalkTick = -100000;
    private int creepTick = 0;
    private BlockPos knockGlass = null;
    private int knocksLeft = 0;
    private int knockTimer = 0;
    private String fakeFollowUp = null;
    private int fakeFollowTimer = 0;
    private int lastDiaryTick = -100000;
    private int nextNestTick = 2400;
    private int nestPieces = 0;

    public KnockerHaunt(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
    }

    private int now() {
        return this.knocker.tickCounter;
    }

    public boolean tickWatched(PlayerEntity player) {
        KnockerPhase phase = this.knocker.getPhase();
        boolean active = phase == KnockerPhase.PARANOIA || phase == KnockerPhase.OBSESSION && this.knocker.getWorld().isNight();
        if (active && !this.knocker.getGuard().isFighting()) {
            double dist = (double)this.knocker.distanceTo(player);
            boolean watched = dist < 48.0 && this.knocker.canSee(player) && KnockerGestures.looksAt(player, this.knocker.getEyePos(), 0.55);
            if (watched) {
                this.knocker.getNavigation().stop();
                this.knocker.getLookControl().lookAt(player, 30.0F, 30.0F);
                if (dist < 6.0 && this.now() - this.watchedTalkTick > 6000 && this.random.nextInt(200) == 0) {
                    this.watchedTalkTick = this.now();
                    this.knocker.getChat().say(player, phase == KnockerPhase.PARANOIA ? "не моргай." : "не смотри на меня так...");
                }

                return true;
            } else {
                if (dist > 4.0 && ++this.creepTick >= 40 + this.random.nextInt(20)) {
                    this.creepTick = 0;
                    Vec3d dir = player.getPos().subtract(this.knocker.getPos()).multiply(1.0, 0.0, 1.0).normalize();
                    Vec3d next = this.knocker.getPos().add(dir.multiply(Math.min(3.0, dist - 3.0)));
                    if (!KnockerGestures.looksAt(player, next.add(0.0, 1.5, 0.0), 0.4)) {
                        this.movement.teleportTo(next);
                        if (this.random.nextInt(3) == 0) {
                            this.knocker.getWorld().playSound(null, this.knocker.getBlockPos(), ModSounds.STEP, SoundCategory.HOSTILE, 0.4F, 0.8F);
                        }
                    }
                }

                return false;
            }
        } else {
            return false;
        }
    }

    public void tick(PlayerEntity player) {
        if (player instanceof ServerPlayerEntity sp) {
            KnockerPhase phase = this.knocker.getPhase();
            int p = phase.ordinal();
            World world = this.knocker.getWorld();
            this.tickPeek(sp, phase);
            if (p >= KnockerPhase.OBSESSION.ordinal()) {
                this.tickNest(sp, phase);
            }

            if (p >= KnockerPhase.OBSESSION.ordinal()) {
                this.tickTorches(sp);
            }

            if (p >= KnockerPhase.ATTACHED.ordinal()) {
                this.tickPorch(sp, phase);
            }

            if (phase == KnockerPhase.PARANOIA) {
                this.tickFake(sp);
            }

            if (p >= KnockerPhase.LOVE.ordinal()) {
                this.tickWindow(sp, phase);
            }

            if (p >= KnockerPhase.LOVE.ordinal() && this.now() % 20 == 0) {
                this.tickJealousy(sp, phase);
            }

            if (this.knockGlass != null && --this.knockTimer <= 0) {
                world.playSound(null, this.knockGlass, ModSounds.KNOCK, SoundCategory.BLOCKS, 0.8F, 1.3F);
                this.knocker.playAction("knock");
                this.knockTimer = 14;
                if (--this.knocksLeft <= 0) {
                    this.knockGlass = null;
                }
            }

            if (this.fakeFollowUp != null && --this.fakeFollowTimer <= 0) {
                this.knocker.getChat().say(sp, this.fakeFollowUp);
                this.fakeFollowUp = null;
            }

            if (!world.isNight()) {
                this.torchesThisNight = 0;
            }
        }
    }

    private void tickPeek(ServerPlayerEntity player, KnockerPhase phase) {
        if (phase.ordinal() <= KnockerPhase.ATTACHED.ordinal()) {
            if (this.nextPeekTick < 0) {
                this.nextPeekTick = this.now() + KnockerConfig.ticksBetween(KnockerConfig.peekMin, KnockerConfig.peekMax);
            }

            if (this.now() >= this.nextPeekTick && !this.knocker.isPeeking() && !this.knocker.getGuard().isFighting()) {
                this.nextPeekTick = this.now() + KnockerConfig.ticksBetween(KnockerConfig.peekMin, KnockerConfig.peekMax);
                Vec3d spot = AiKnocker.findHideSpot(player, 12.0, 24.0, true);
                if (spot != null && AiKnocker.lastSpotIsTree) {
                    this.movement.teleportTo(spot);
                    this.knocker.startPeeking(player, 300 + this.random.nextInt(300));
                }
            }
        }
    }

    private void tickTorches(ServerPlayerEntity player) {
        World world = this.knocker.getWorld();
        BlockPos home = this.knocker.getHomePos();
        if (home != null && world.isNight() && this.now() >= this.nextTorchTick && this.torchesThisNight < 4) {
            if (!(player.squaredDistanceTo(Vec3d.ofCenter(home)) > 1024.0)) {
                this.nextTorchTick = this.now() + KnockerConfig.ticks(KnockerConfig.torch);
                List<BlockPos> torches = new ArrayList<>();

                for (BlockPos pos : BlockPos.iterate(home.add(-10, -3, -10), home.add(10, 4, 10))) {
                    BlockState st = world.getBlockState(pos);
                    if (st.isOf(Blocks.TORCH)
                        || st.isOf(Blocks.WALL_TORCH)
                        || st.isOf(Blocks.SOUL_TORCH)
                        || st.isOf(Blocks.SOUL_WALL_TORCH)) {
                        torches.add(pos.toImmutable());
                    }
                }

                if (!torches.isEmpty()) {
                    BlockPos t = torches.get(this.random.nextInt(torches.size()));
                    world.setBlockState(t, Blocks.AIR.getDefaultState());
                    world.playSound(null, t, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.6F, 1.0F);
                    if (world instanceof ServerWorld sw) {
                        sw.spawnParticles(
                            ParticleTypes.SMOKE,
                            (double)t.getX() + 0.5,
                            (double)t.getY() + 0.6,
                            (double)t.getZ() + 0.5,
                            8,
                            0.1,
                            0.1,
                            0.1,
                            0.01
                        );
                    }

                    this.torchesThisNight++;
                    if (this.torchesThisNight == 1 && this.knocker.getChat().canSpeakUnprompted(600)) {
                        this.knocker
                            .getChat()
                            .say(
                                player,
                                this.knocker.getPhase() == KnockerPhase.PARANOIA ? "В ТЕМНОТЕ ТЫ ВИДИШЬ ТОЛЬКО МЕНЯ." : "так лучше... в темноте ты ближе"
                            );
                    }
                }
            }
        }
    }

    private void tickPorch(ServerPlayerEntity player, KnockerPhase phase) {
        World world = this.knocker.getWorld();
        BlockPos home = this.knocker.getHomePos();
        if (home != null && this.now() % 100 == 0) {
            long day = world.getTimeOfDay() / 24000L;
            long time = world.getTimeOfDay() % 24000L;
            if (day != this.lastPorchDay && time <= 6000L) {
                if (!(player.squaredDistanceTo(Vec3d.ofCenter(home)) < 256.0)) {
                    this.lastPorchDay = day;
                    Vec3d at = Vec3d.ofCenter(home).add(0.0, 0.6, 0.0);
                    Item[] flowers = new Item[]{
                        Items.POPPY,
                        Items.DANDELION,
                        Items.CORNFLOWER,
                        Items.AZURE_BLUET,
                        Items.OXEYE_DAISY,
                        Items.LILY_OF_THE_VALLEY
                    };
                    Item favFlower = KnockerFavorites.flower(player.getUuid());
                    if (favFlower != null) {
                        flowers = new Item[]{favFlower};
                    }

                    ItemStack gift;
                    String note;
                    switch (phase) {
                        case ATTACHED:
                            gift = new ItemStack(flowers[this.random.nextInt(flowers.length)]);
                            note = "это тебе... не говори никому";
                            break;
                        case LOVE:
                            gift = new ItemStack(flowers[this.random.nextInt(flowers.length)], 3);
                            note = favFlower != null
                                ? this.pick("твои любимые... я помню", "ты говорила, что любишь их", "я искал их всю ночь")
                                : this.pick("я думал о тебе всю ночь", "ты красивая, когда спишь... ой", "доброе утро. это от меня");
                            break;
                        case OBSESSION:
                            gift = favFlower != null
                                ? new ItemStack(favFlower, 8)
                                : (this.random.nextBoolean() ? new ItemStack(Items.OXEYE_DAISY, 5) : new ItemStack(Items.CAKE));
                            note = this.pick("я знаю, куда ты ходила вчера", "не забывай, чья ты", "я был здесь, пока тебя не было");
                            break;
                        default:
                            Item[] creepy = new Item[]{Items.WITHER_ROSE, Items.BONE, Items.SKELETON_SKULL, Items.SPIDER_EYE};
                            gift = new ItemStack(creepy[this.random.nextInt(creepy.length)]);
                            note = this.pick("Я ВИДЕЛ ТЕБЯ", "почему ты не дома", "это осталось от того, кто подошёл к тебе");
                    }

                    this.drop(at, gift);
                    ItemStack paper = new ItemStack(Items.PAPER);
                    paper.set(DataComponentTypes.CUSTOM_NAME, Text.literal("§7" + KnockerGender.adapt(note, player.getUuid())));
                    this.drop(at, paper);
                    if (phase.ordinal() >= KnockerPhase.LOVE.ordinal() && this.random.nextInt(3) == 0) {
                        this.drop(at, this.diaryBook(player));
                    }

                    if (phase.ordinal() >= KnockerPhase.OBSESSION.ordinal()) {
                        this.placeSign(
                            home,
                            phase == KnockerPhase.PARANOIA
                                ? new String[]{"Я", "ЗНАЮ", "ГДЕ ТЫ", "СПИШЬ"}
                                : new String[]{"здесь", "живёт", KnockerGender.get(player.getUuid()) == KnockerGender.G.MALE ? "мой" : "моя", "♥"}
                        );
                    }

                    this.knocker.rememberEvent("оставил ей подарок у кровати");
                }
            }
        }
    }

    public boolean handleChat(PlayerEntity player, String norm) {
        if (!norm.contains("дневник") && !norm.contains("записи") && !norm.contains("что ты пишешь")) {
            return false;
        } else {
            KnockerPhase phase = this.knocker.getPhase();
            if (phase.ordinal() < KnockerPhase.ATTACHED.ordinal()) {
                this.knocker.getChat().say(player, "какой дневник?.. у меня нет никакого дневника");
                return true;
            } else if (this.now() - this.lastDiaryTick < 6000) {
                this.knocker.getChat().say(player, "я уже давал... перечитай");
                return true;
            } else {
                this.lastDiaryTick = this.now();
                this.knocker.playAction("give");
                player.getInventory().offerOrDrop(this.diaryBook(player));
                KnockerAdvancements.grant(player, "diary");

                this.knocker.getChat().say(player, switch (phase) {
                    case ATTACHED -> "только не смейся... ладно?";
                    case LOVE -> "там... про тебя. почти всё. не читай вслух";
                    case OBSESSION -> "Читай. Там всё о тебе. Всё.";
                    default -> "ЧИТАЙ. ТЕПЕРЬ ТЫ ЗНАЕШЬ, ЧТО Я ЗНАЮ.";
                });
                this.knocker.getThoughts().show(player, "она читает мои записи...", false, 3);
                return true;
            }
        }
    }

    private ItemStack diaryBook(PlayerEntity player) {
        List<String> lines = new ArrayList<>();
        lines.add("Я опять пишу о ней.");

        for (String e : this.knocker.getEvents()) {
            lines.add(e);
        }

        for (String f : KnockerMemoryStore.diary(player.getUuid())) {
            lines.add(f);
        }

        if (this.knocker.getPhase() == KnockerPhase.PARANOIA) {
            lines.add("ОНА МОЯ ОНА МОЯ ОНА МОЯ ОНА МОЯ ОНА МОЯ");
        } else {
            lines.add("Завтра напишу ещё.");
        }

        List<RawFilteredPair<Text>> pages = new ArrayList<>();
        StringBuilder page = new StringBuilder();

        for (String l : lines) {
            if (page.length() + l.length() > 200) {
                pages.add(RawFilteredPair.of(Text.literal(page.toString())));
                page.setLength(0);
                if (pages.size() >= 30) {
                    break;
                }
            }

            page.append("- ").append(l).append("\n\n");
        }

        if (page.length() > 0 && pages.size() < 30) {
            pages.add(RawFilteredPair.of(Text.literal(page.toString())));
        }

        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponentTypes.WRITTEN_BOOK_CONTENT, new WrittenBookContentComponent(RawFilteredPair.of("Дневник"), "Кнокер", 0, pages, true));
        return book;
    }

    private void placeSign(BlockPos home, String[] text) {
        World world = this.knocker.getWorld();

        for (Direction d : Type.HORIZONTAL) {
            for (int dist = 1; dist <= 2; dist++) {
                BlockPos pos = home.offset(d, dist);
                if (world.getBlockState(pos).isAir() && world.getBlockState(pos.down()).isSolidBlock(world, pos.down())) {
                    world.setBlockState(pos, Blocks.DARK_OAK_SIGN.getDefaultState());
                    if (world.getBlockEntity(pos) instanceof SignBlockEntity sign) {
                        SignText st = new SignText();

                        for (int i = 0; i < 4 && i < text.length; i++) {
                            st = st.withMessage(i, Text.literal(text[i]));
                        }

                        sign.setText(st, true);
                        sign.markDirty();
                    }

                    return;
                }
            }
        }
    }

    private boolean sameRoom(World world, BlockPos bed, BlockPos p) {
        boolean indoorBed = !world.isSkyVisible(bed.up());
        if (indoorBed && world.isSkyVisible(p)) {
            return false;
        } else {
            Vec3d from = Vec3d.ofCenter(bed).add(0.0, 0.6, 0.0);
            Vec3d to = Vec3d.ofCenter(p);
            BlockHitResult hit = world.raycast(new RaycastContext(from, to, ShapeType.COLLIDER, FluidHandling.NONE, ShapeContext.absent()));
            return hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS || hit.getBlockPos().equals(p) || hit.getBlockPos().equals(bed);
        }
    }

    private void tickNest(ServerPlayerEntity player, KnockerPhase phase) {
        World world = this.knocker.getWorld();
        BlockPos home = this.knocker.getHomePos();
        if (home != null && this.now() >= this.nextNestTick && this.nestPieces < 14) {
            if (!(player.squaredDistanceTo(Vec3d.ofCenter(home)) < 144.0)) {
                this.nextNestTick = this.now() + 2400 + this.random.nextInt(2400);
                BlockState[] calm = new BlockState[]{
                    (BlockState)Blocks.CANDLE.getDefaultState().with(CandleBlock.LIT, true),
                    (BlockState)Blocks.WHITE_CANDLE.getDefaultState().with(CandleBlock.LIT, true),
                    Blocks.POTTED_POPPY.getDefaultState(),
                    Blocks.POTTED_OXEYE_DAISY.getDefaultState(),
                    Blocks.POTTED_BLUE_ORCHID.getDefaultState(),
                    Blocks.RED_CARPET.getDefaultState()
                };
                BlockState[] dark = new BlockState[]{
                    (BlockState)Blocks.BLACK_CANDLE.getDefaultState().with(CandleBlock.LIT, true),
                    (BlockState)Blocks.RED_CANDLE.getDefaultState().with(CandleBlock.LIT, true),
                    Blocks.POTTED_WITHER_ROSE.getDefaultState(),
                    Blocks.SKELETON_SKULL.getDefaultState(),
                    Blocks.COBWEB.getDefaultState()
                };
                BlockState[] pool = phase == KnockerPhase.PARANOIA && this.random.nextBoolean() ? dark : calm;

                for (int attempt = 0; attempt < 20; attempt++) {
                    BlockPos pos = home.add(this.random.nextInt(7) - 3, 0, this.random.nextInt(7) - 3);

                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos p = pos.up(dy);
                        if (world.getBlockState(p).isAir()
                            && world.getBlockState(p.down()).isSolidBlock(world, p.down())
                            && this.sameRoom(world, home, p)) {
                            world.setBlockState(p, pool[this.random.nextInt(pool.length)]);
                            this.nestPieces++;
                            if (this.nestPieces == 1) {
                                this.knocker.rememberEvent("я начал украшать место вокруг её кровати. наше гнездо");
                            }

                            if (this.nestPieces == 6) {
                                this.knocker
                                    .getChat()
                                    .say(
                                        player,
                                        phase == KnockerPhase.PARANOIA
                                            ? "Я украсил твою кровать. Тебе нравится? СКАЖИ, ЧТО НРАВИТСЯ."
                                            : "Я кое-что сделал у твоей кровати... для нас."
                                    );
                            }

                            return;
                        }
                    }
                }
            }
        }
    }

    private void tickFake(ServerPlayerEntity player) {
        if (this.nextFakeTick < 0) {
            this.nextFakeTick = this.now() + KnockerConfig.ticksBetween(KnockerConfig.fakeMin, KnockerConfig.fakeMax);
        }

        if (this.now() >= this.nextFakeTick && this.fakeFollowUp == null) {
            this.nextFakeTick = this.now() + KnockerConfig.ticksBetween(KnockerConfig.fakeMin, KnockerConfig.fakeMax);
            Text name = player.getDisplayName();
            switch (this.random.nextInt(6)) {
                case 0:
                    player.sendMessage(Text.translatable("multiplayer.player.left", new Object[]{name}).formatted(Formatting.YELLOW), false);
                    this.fakeFollowUp = "шучу. ты никуда не уйдёшь.";
                    break;
                case 1:
                    player.sendMessage(
                        Text.translatable("multiplayer.player.joined", new Object[]{Text.literal("Друг")}).formatted(Formatting.YELLOW),
                        false
                    );
                    this.fakeFollowUp = "он пришёл. наконец-то. ...хе-хе. нет. никто не придёт.";
                    break;
                case 2:
                    player.sendMessage(
                        Text.literal(player.getName().getString() + " был убит Кнокером").formatted(Formatting.GRAY), false
                    );
                    this.fakeFollowUp = "пока нет.";
                    break;
                case 3:
                default:
                    player.sendMessage(Text.literal("[Сервер] ты здесь не одна").formatted(Formatting.LIGHT_PURPLE), false);
                    this.fakeFollowUp = null;
                    break;
                case 4:
                case 5:
                    String fake = KnockerGender.adapt(
                        this.pick(
                            "я люблю кнокера",
                            "я никуда не уйду",
                            "он рядом. он всегда рядом",
                            "не ищите меня",
                            "мне хорошо здесь",
                            "я его",
                            "кто-нибудь видит его?",
                            "я сама его позвала"
                        ),
                        player.getUuid()
                    );
                    Text line = Text.translatable("chat.type.text", new Object[]{name, Text.literal(fake)});
                    if (this.knocker.getWorld().getServer() != null) {
                        this.knocker.getWorld().getServer().getPlayerManager().getPlayerList().forEach(p -> p.sendMessage(line, false));
                    }

                    this.knocker.rememberEvent("я написал в чат от её имени: «" + fake + "»");
                    this.fakeFollowUp = this.pick("видишь? ты сама это сказала.", "это же правда. правда?", "теперь все знают.");
                    this.fakeFollowTimer = 80;
                    return;
            }

            this.fakeFollowTimer = 60;
        }
    }

    private void tickWindow(ServerPlayerEntity player, KnockerPhase phase) {
        World world = this.knocker.getWorld();
        BlockPos home = this.knocker.getHomePos();
        if (home != null && world.isNight() && this.now() >= this.nextWindowTick && this.knockGlass == null) {
            long night = world.getTimeOfDay() / 24000L;
            if (night != this.lastWindowNight) {
                if (!(player.squaredDistanceTo(Vec3d.ofCenter(home)) > 100.0) && !world.isSkyVisible(player.getBlockPos())) {
                    if (!player.isSleeping()) {
                        if (this.knocker.getTicksSinceTalk() >= 1200 && !this.knocker.getGames().isBusy()) {
                            if (!(this.knocker.distanceTo(player) < 12.0F) || world.isSkyVisible(this.knocker.getBlockPos().up())) {
                                this.nextWindowTick = this.now() + KnockerConfig.ticks(KnockerConfig.windowKnock);
                                BlockPos pp = player.getBlockPos();

                                for (BlockPos g : BlockPos.iterate(pp.add(-7, -1, -7), pp.add(7, 2, 7))) {
                                    if (KnockerDoors.isGlass(world.getBlockState(g))) {
                                        for (Direction d : Type.HORIZONTAL) {
                                            BlockPos out = g.offset(d);
                                            if (!(out.getSquaredDistance(pp) <= g.getSquaredDistance(pp))) {
                                                BlockPos feet = out;

                                                for (int i = 0; i < 3 && !world.getBlockState(feet.down()).isSolidBlock(world, feet.down()); i++) {
                                                    feet = feet.down();
                                                }

                                                if (world.getBlockState(feet).isAir()
                                                    && world.getBlockState(feet.up()).isAir()
                                                    && world.isSkyVisible(feet)) {
                                                    this.lastWindowNight = night;
                                                    this.movement.teleportTo(Vec3d.ofBottomCenter(feet));
                                                    this.knocker.getLookControl().lookAt(player, 90.0F, 90.0F);
                                                    this.knockGlass = g.toImmutable();
                                                    this.knocksLeft = 3;
                                                    this.knockTimer = 20;

                                                    this.knocker.getChat().say(player, switch (phase) {
                                                        case LOVE -> "тук-тук... я в окне. не пугайся";
                                                        case OBSESSION -> "Впусти меня.";
                                                        default -> "Я ВИЖУ ТЕБЯ ЧЕРЕЗ СТЕКЛО.";
                                                    });
                                                    return;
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

    private void tickJealousy(ServerPlayerEntity player, KnockerPhase phase) {
        List<LivingEntity> near = this.knocker
            .getWorld()
            .getEntitiesByClass(
                LivingEntity.class,
                player.getBoundingBox().expand(3.0),
                ex -> ex != this.knocker
                        && !(ex instanceof PlayerEntity)
                        && !(ex instanceof KnockerEntity)
                        && (ex instanceof MerchantEntity || ex instanceof PassiveEntity)
                        && (!(ex instanceof TameableEntity t) || !t.isTamed())
            );
        if (!near.isEmpty()) {
            double strength = phase == KnockerPhase.PARANOIA ? 1.4 : (phase == KnockerPhase.OBSESSION ? 1.0 : 0.6);

            for (LivingEntity e : near) {
                Vec3d away = e.getPos().subtract(player.getPos()).multiply(1.0, 0.0, 1.0);
                if (away.lengthSquared() < 0.01) {
                    away = new Vec3d(1.0, 0.0, 0.0);
                }

                away = away.normalize().multiply(strength);
                e.setVelocity(away.x, 0.35, away.z);
                e.velocityModified = true;
                if (this.knocker.getWorld() instanceof ServerWorld sw) {
                    sw.spawnParticles(ParticleTypes.ANGRY_VILLAGER, e.getX(), e.getEyeY(), e.getZ(), 2, 0.2, 0.2, 0.2, 0.0);
                }
            }

            if (this.now() - this.jealousTalkTick > 4800 && this.knocker.getChat().canSpeakUnprompted(600)) {
                this.jealousTalkTick = this.now();
                boolean villager = near.get(0) instanceof MerchantEntity;

                this.knocker.getChat().say(player, switch (phase) {
                    case LOVE -> villager ? "он стоит слишком близко к тебе..." : "даже животные... не надо, чтобы они тебя трогали";
                    case OBSESSION -> villager ? "Отойди от неё." : "Никто не будет тебя касаться. Даже они.";
                    default -> villager ? "ЕЩЁ ШАГ — И ОН НЕ ПРОСНЁТСЯ." : "ОНИ НЕ ДОЛЖНЫ ДЫШАТЬ РЯДОМ С ТОБОЙ.";
                });
            }
        }
    }

    private void drop(Vec3d at, ItemStack stack) {
        ItemEntity item = new ItemEntity(this.knocker.getWorld(), at.x, at.y, at.z, stack);
        item.setVelocity(0.0, 0.1, 0.0);
        this.knocker.markOwnDrop(item);
        this.knocker.getWorld().spawnEntity(item);
    }

    private String pick(String... lines) {
        return lines[this.random.nextInt(lines.length)];
    }
}
