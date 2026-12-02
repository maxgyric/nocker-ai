package com.theneru.knocker.entity;

import com.theneru.knocker.util.KnockerMessages;
import com.theneru.knocker.util.KnockerPhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.Hand;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.fluid.Fluids;
import net.minecraft.block.CampfireBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.util.math.Direction.Type;
import net.minecraft.registry.RegistryWrapper.WrapperLookup;

public class KnockerHelp {
    private final KnockerEntity knocker;
    private final Random random = new Random();
    private KnockerHelp.Job job = KnockerHelp.Job.NONE;
    private PlayerEntity who;
    private int until = 0;
    private int timer = 0;
    private BlockPos spot = null;
    private ItemStack handBefore = ItemStack.EMPTY;
    private int nextCookTick = 2400;
    private final List<ItemStack> carried = new ArrayList<>();

    public KnockerHelp(KnockerEntity knocker) {
        this.knocker = knocker;
    }

    private int now() {
        return this.knocker.tickCounter;
    }

    private int phase() {
        return this.knocker.getPhase().ordinal();
    }

    private String pick(String... lines) {
        return this.knocker.getChat().getBrain().pick(lines);
    }

    public String handleChat(PlayerEntity player, String norm) {
        int p = this.phase();
        if (KnockerMessages.containsAny(norm, "подержи", "подержи это", "держи это", "возьми это", "понеси", "поноси", "сохрани это")) {
            ItemStack hand = player.getMainHandStack();
            if (hand.isEmpty()) {
                return "что подержать?.. у тебя в руке ничего нет";
            } else if (this.carried.size() >= 9) {
                return "у меня руки заняты... забери что-нибудь";
            } else {
                this.carried.add(hand.copy());
                player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
                this.knocker.playAction("give");
                this.knocker.rememberEvent("она дала мне подержать " + hand.getName().getString());

                return switch (this.knocker.getPhase()) {
                    case WATCHER, CURIOUS -> "...ладно. держу";
                    case ATTACHED -> "держу. скажи «отдай», когда нужно";
                    case LOVE -> "я сохраню. как всё, что от тебя";
                    case OBSESSION -> "Держу. Мне нравится, когда у меня твоё.";
                    default -> "МОЁ. ...шучу. Наверное.";
                };
            }
        } else if (p < KnockerPhase.CURIOUS.ordinal()) {
            return null;
        } else if (KnockerMessages.containsAny(
            norm, "копай со мной", "пошли копать", "помоги копать", "давай копать", "покопаем", "пошли в шахту копать", "копать руду", "ищи руду"
        )) {
            this.start(KnockerHelp.Job.MINE, player, 3600);
            this.knocker.getNav().startFollow(player, 3600);

            return switch (this.knocker.getPhase()) {
                case CURIOUS -> "копать?.. хорошо... я посмотрю, что тут";
                case ATTACHED -> "пойдём. я найду для тебя что-нибудь блестящее";
                case LOVE -> "всё, что найду — твоё... почти всё";
                case OBSESSION -> "Копаем. Не отходи от меня под землёй.";
                default -> "КОПАЕМ. ТУТ ТЕМНО. ТУТ НИКТО НАС НЕ НАЙДЁТ.";
            };
        } else if (KnockerMessages.containsAny(norm, "порыбачим", "пошли рыбачить", "давай рыбачить", "рыбалка", "на рыбалку", "половим рыбу")) {
            BlockPos shore = this.findShore(player.getBlockPos());
            if (shore == null) {
                return "тут нет воды... и хорошо";
            } else {
                this.start(KnockerHelp.Job.FISH, player, 3600);
                this.spot = shore;
                this.handBefore = this.knocker.getMainHandStack().copy();
                this.knocker.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.FISHING_ROD));
                if (this.knocker.squaredDistanceTo(Vec3d.ofBottomCenter(shore)) > 400.0) {
                    this.knocker.getKnockerMovement().teleportTo(Vec3d.ofBottomCenter(shore));
                } else {
                    this.knocker
                        .getNavigation()
                        .startMovingTo((double)shore.getX() + 0.5, (double)shore.getY(), (double)shore.getZ() + 0.5, 1.0);
                }

                return this.pick("вода... я её боюсь. но с тобой посижу", "ладно... только не толкай меня в воду", "рыбалка... как раньше. с другом");
            }
        } else {
            return null;
        }
    }

    public String giveBackCarried(PlayerEntity player) {
        if (this.carried.isEmpty()) {
            return null;
        } else if (this.phase() == KnockerPhase.PARANOIA.ordinal() && this.random.nextBoolean()) {
            return "НЕТ. Теперь это моё.";
        } else {
            for (ItemStack s : this.carried) {
                player.getInventory().offerOrDrop(s);
            }

            this.carried.clear();
            this.knocker.playAction("give");
            return this.phase() >= KnockerPhase.OBSESSION.ordinal() ? "Держи. Я всё сохранил." : "держи... всё на месте";
        }
    }

    private void start(KnockerHelp.Job j, PlayerEntity player, int ticks) {
        this.stopJob();
        this.job = j;
        this.who = player;
        this.until = this.now() + ticks;
        this.timer = 0;
    }

    private void stopJob() {
        if (this.job == KnockerHelp.Job.FISH) {
            this.knocker.equipStack(EquipmentSlot.MAINHAND, this.handBefore);
        }

        this.job = KnockerHelp.Job.NONE;
        this.spot = null;
    }

    public void cancelJob() {
        if (this.job != KnockerHelp.Job.NONE) {
            this.stopJob();
        }
    }

    public boolean tick(PlayerEntity player) {
        this.tickAutoCook(player);
        if (this.job == KnockerHelp.Job.NONE) {
            return false;
        } else if (this.who != null && !this.who.isRemoved() && this.now() <= this.until) {
            this.timer++;

            return switch (this.job) {
                case MINE -> {
                    this.tickMine();
                    yield false;
                }
                case FISH -> this.tickFish();
                case COOK -> this.tickCook();
                default -> false;
            };
        } else {
            if (this.job == KnockerHelp.Job.MINE && this.who != null && !this.knocker.getGames().isBusy()) {
                this.knocker.getChat().say(this.who, "устал копать... хватит на сегодня");
            }

            this.stopJob();
            return false;
        }
    }

    private void tickMine() {
        if (this.timer % 40 == 0) {
            World world = this.knocker.getWorld();
            BlockPos c = this.knocker.getBlockPos();

            for (BlockPos p : BlockPos.iterate(c.add(-4, -2, -4), c.add(4, 3, 4))) {
                BlockState st = world.getBlockState(p);
                if (isOre(st) && exposed(world, p)) {
                    BlockPos pos = p.toImmutable();
                    this.knocker
                        .getLookControl()
                        .lookAt((double)pos.getX() + 0.5, (double)pos.getY() + 0.5, (double)pos.getZ() + 0.5);
                    this.knocker.swingHand(Hand.MAIN_HAND);
                    boolean diamond = st.isIn(BlockTags.DIAMOND_ORES) || st.isIn(BlockTags.EMERALD_ORES);
                    if (diamond && this.phase() >= KnockerPhase.OBSESSION.ordinal() && this.random.nextInt(3) == 0) {
                        world.breakBlock(pos, false, this.knocker);
                        this.knocker.getItems().stash(new ItemStack(st.isIn(BlockTags.DIAMOND_ORES) ? Items.DIAMOND : Items.EMERALD));
                        this.knocker.getChat().say(this.who, "этот я оставлю себе. хе-хе. ты же не против?");
                    } else {
                        world.breakBlock(pos, true, this.knocker);
                        if (diamond) {
                            this.knocker.getChat().say(this.who, this.pick("смотри! блестит... как ты", "это тебе. самое красивое — тебе"));
                        }
                    }

                    return;
                }
            }
        }
    }

    private static boolean isOre(BlockState st) {
        return st.isIn(BlockTags.COAL_ORES)
            || st.isIn(BlockTags.IRON_ORES)
            || st.isIn(BlockTags.COPPER_ORES)
            || st.isIn(BlockTags.GOLD_ORES)
            || st.isIn(BlockTags.REDSTONE_ORES)
            || st.isIn(BlockTags.LAPIS_ORES)
            || st.isIn(BlockTags.DIAMOND_ORES)
            || st.isIn(BlockTags.EMERALD_ORES);
    }

    private static boolean exposed(World world, BlockPos p) {
        for (Direction d : Direction.values()) {
            if (world.getBlockState(p.offset(d)).isAir()) {
                return true;
            }
        }

        return false;
    }

    private boolean tickFish() {
        if (this.knocker.distanceTo(this.who) > 24.0F) {
            this.knocker.getChat().say(this.who, "ты ушла... и я ухожу от воды");
            this.stopJob();
            return false;
        } else if (this.spot != null && this.knocker.squaredDistanceTo(Vec3d.ofBottomCenter(this.spot)) > 6.25) {
            if (this.knocker.getNavigation().isIdle()) {
                this.knocker
                    .getNavigation()
                    .startMovingTo((double)this.spot.getX() + 0.5, (double)this.spot.getY(), (double)this.spot.getZ() + 0.5, 1.0);
            }

            return true;
        } else {
            this.knocker.getNavigation().stop();
            if (this.spot != null && this.timer % 60 == 0 && this.knocker.getWorld() instanceof ServerWorld sw) {
                BlockPos w = this.waterNear(this.spot);
                if (w != null) {
                    sw.spawnParticles(
                        ParticleTypes.FISHING,
                        (double)w.getX() + 0.5,
                        (double)w.getY() + 0.9,
                        (double)w.getZ() + 0.5,
                        3,
                        0.15,
                        0.0,
                        0.15,
                        0.02
                    );
                }
            }

            if (this.spot != null) {
                BlockPos water = this.waterNear(this.spot);
                if (water != null) {
                    this.knocker
                        .getLookControl()
                        .lookAt((double)water.getX() + 0.5, (double)water.getY(), (double)water.getZ() + 0.5);
                }
            }

            if (this.timer % 400 == 0 && this.random.nextBoolean()) {
                Item fish = this.random.nextInt(4) == 0 ? Items.SALMON : Items.COD;
                ItemStack catchStack = new ItemStack(this.random.nextInt(25) == 0 ? Items.NAUTILUS_SHELL : fish);
                ItemEntity e = new ItemEntity(
                    this.knocker.getWorld(), this.who.getX(), this.who.getY() + 0.5, this.who.getZ(), catchStack
                );
                this.knocker.markOwnDrop(e);
                this.knocker.getWorld().spawnEntity(e);
                this.knocker.swingHand(Hand.MAIN_HAND);
                if (this.spot != null && this.knocker.getWorld() instanceof ServerWorld sw2) {
                    BlockPos w = this.waterNear(this.spot);
                    if (w != null) {
                        sw2.spawnParticles(
                            ParticleTypes.SPLASH,
                            (double)w.getX() + 0.5,
                            (double)(w.getY() + 1),
                            (double)w.getZ() + 0.5,
                            12,
                            0.3,
                            0.1,
                            0.3,
                            0.1
                        );
                    }
                }

                this.knocker.getWorld().playSound(null, this.knocker.getBlockPos(), SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, SoundCategory.NEUTRAL, 0.6F, 1.0F);
                this.knocker
                    .getChat()
                    .say(this.who, this.pick("поймал... держи", "рыба. тебе", "я поймал! ...не смейся", "она так дёргалась... как я, когда ты рядом"));
            } else if (this.timer % 900 == 450 && this.random.nextInt(3) == 0) {
                this.knocker.getChat().say(this.who, this.pick("я не люблю смотреть на воду...", "здесь холодно...", "не отходи далеко, ладно?"));
            }

            return true;
        }
    }

    private void tickAutoCook(PlayerEntity player) {
        if (this.job == KnockerHelp.Job.NONE && this.now() >= this.nextCookTick && this.now() % 100 == 0) {
            if (this.phase() >= KnockerPhase.ATTACHED.ordinal() && player.getHungerManager().getFoodLevel() <= 6) {
                if (!(this.knocker.distanceTo(player) > 24.0F)) {
                    BlockPos stove = this.findStove(player.getBlockPos());
                    if (stove != null) {
                        this.nextCookTick = this.now() + 9600;
                        this.start(KnockerHelp.Job.COOK, player, 400);
                        this.spot = stove;
                        this.knocker.getKnockerMovement().teleportTo(Vec3d.ofBottomCenter(stove).add(1.0, 0.0, 0.0));
                        this.knocker
                            .getChat()
                            .say(
                                player,
                                this.pick("ты голодная... подожди, я приготовлю", "сиди. я сейчас что-нибудь приготовлю", "у тебя урчит в животе... я слышу")
                            );
                    }
                }
            }
        }
    }

    private boolean tickCook() {
        this.knocker.getNavigation().stop();
        if (this.spot != null) {
            this.knocker
                .getLookControl()
                .lookAt((double)this.spot.getX() + 0.5, (double)this.spot.getY() + 0.5, (double)this.spot.getZ() + 0.5);
        }

        if (this.timer % 20 == 0 && this.spot != null && this.knocker.getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(
                ParticleTypes.SMOKE,
                (double)this.spot.getX() + 0.5,
                (double)this.spot.getY() + 1.1,
                (double)this.spot.getZ() + 0.5,
                3,
                0.2,
                0.1,
                0.2,
                0.01
            );
            sw.playSound(null, this.spot, SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.BLOCKS, 0.7F, 1.0F);
        }

        if (this.timer >= 100) {
            Item fav = KnockerFavorites.food(this.who.getUuid());
            Item cooked = fav != null && fav.getComponents().contains(DataComponentTypes.FOOD) ? fav : Items.COOKED_BEEF;
            this.knocker.getKnockerMovement().teleportBehind(this.who);
            this.knocker.playAction("give");
            this.who.getInventory().offerOrDrop(new ItemStack(cooked, 3));
            this.knocker.getChat().say(this.who, this.pick("готово. ешь, пока горячее", "я приготовил... это тебе", "ешь. я хочу, чтобы ты была сильной"));
            this.knocker.rememberEvent("я приготовил ей поесть");
            this.stopJob();
        }

        return true;
    }

    private BlockPos findShore(BlockPos center) {
        World world = this.knocker.getWorld();

        for (int r = 1; r <= 16; r++) {
            for (BlockPos p : BlockPos.iterate(center.add(-r, -4, -r), center.add(r, 3, r))) {
                if (world.getFluidState(p).isOf(Fluids.WATER) && world.getBlockState(p.up()).isAir()) {
                    for (Direction d : Type.HORIZONTAL) {
                        BlockPos side = p.offset(d);
                        BlockPos onLand = side.up();
                        if (world.getBlockState(side).isSolidBlock(world, side)
                            && world.getBlockState(onLand).isAir()
                            && world.getBlockState(onLand.up()).isAir()) {
                            return onLand.toImmutable();
                        }

                        if (world.getBlockState(side).isAir()
                            && world.getBlockState(side.up()).isAir()
                            && world.getBlockState(side.down()).isSolidBlock(world, side.down())) {
                            return side.toImmutable();
                        }
                    }
                }
            }
        }

        return null;
    }

    private BlockPos waterNear(BlockPos s) {
        for (Direction d : Type.HORIZONTAL) {
            if (this.knocker.getWorld().getFluidState(s.offset(d)).isOf(Fluids.WATER)) {
                return s.offset(d);
            }

            if (this.knocker.getWorld().getFluidState(s.offset(d).down()).isOf(Fluids.WATER)) {
                return s.offset(d).down();
            }

            if (this.knocker.getWorld().getFluidState(s.offset(d).down(2)).isOf(Fluids.WATER)) {
                return s.offset(d).down(2);
            }
        }

        return null;
    }

    private BlockPos findStove(BlockPos center) {
        World world = this.knocker.getWorld();

        for (BlockPos p : BlockPos.iterate(center.add(-16, -4, -16), center.add(16, 4, 16))) {
            BlockState st = world.getBlockState(p);
            if (st.getBlock() instanceof AbstractFurnaceBlock || st.getBlock() instanceof CampfireBlock && (Boolean)st.get(CampfireBlock.LIT)) {
                return p.toImmutable();
            }
        }

        return null;
    }

    public void writeNbt(NbtCompound nbt, WrapperLookup lookup) {
        NbtList list = new NbtList();

        for (ItemStack s : this.carried) {
            if (!s.isEmpty()) {
                list.add(s.encode(lookup));
            }
        }

        nbt.put("Carried", list);
    }

    public void readNbt(NbtCompound nbt, WrapperLookup lookup) {
        this.carried.clear();
        NbtList list = nbt.getList("Carried", 10);

        for (int i = 0; i < list.size(); i++) {
            ItemStack.fromNbt(lookup, list.getCompound(i)).ifPresent(this.carried::add);
        }
    }

    private static enum Job {
        NONE,
        MINE,
        FISH,
        COOK;
    }
}
