package com.theneru.knocker.entity;

import com.theneru.knocker.KnockerMemoryStore;
import com.theneru.knocker.util.KnockerPhase;
import java.util.Random;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import net.minecraft.world.LightType;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.text.Text;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.block.entity.SignText;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.util.math.Direction.Type;

public class KnockerEarly {
    private final KnockerEntity knocker;
    private final Random random = new Random();
    private int nextChestTick = 6000;
    private boolean signPlaced = false;
    private int nextTrinketTick = 4000;
    private Vec3d trail = null;
    private int trailTick = 0;
    private int nextTorchTick = 0;
    private int torchesPlaced = 0;
    private int warnTick = -100000;
    private static final Item[] TRINKETS = new Item[]{
        Items.FEATHER,
        Items.DANDELION,
        Items.POPPY,
        Items.STICK,
        Items.WHEAT_SEEDS,
        Items.NAUTILUS_SHELL,
        Items.FLINT,
        Items.SWEET_BERRIES,
        Items.STRING,
        Items.AMETHYST_SHARD
    };

    public KnockerEarly(KnockerEntity knocker) {
        this.knocker = knocker;
    }

    private int now() {
        return this.knocker.tickCounter;
    }

    public void tick(PlayerEntity player) {
        KnockerPhase phase = this.knocker.getPhase();
        if (this.now() % 20 == 0) {
            if (phase == KnockerPhase.WATCHER) {
                this.tickChest(player);
                this.tickSign(player);
            }

            if (phase == KnockerPhase.CURIOUS || phase == KnockerPhase.ATTACHED) {
                this.tickTrinkets(player, phase);
            }

            if (phase.ordinal() >= KnockerPhase.ATTACHED.ordinal()) {
                if (phase.ordinal() <= KnockerPhase.LOVE.ordinal()) {
                    this.tickTorches(player);
                }

                this.tickWarnings(player, phase);
            }
        }
    }

    private void tickChest(PlayerEntity player) {
        if (this.now() >= this.nextChestTick) {
            this.nextChestTick = this.now() + 9000 + this.random.nextInt(9000);
            World world = this.knocker.getWorld();
            BlockPos center = player.getBlockPos();

            for (BlockPos p : BlockPos.iterate(center.add(-16, -4, -16), center.add(16, 4, 16))) {
                if (world.getBlockEntity(p) instanceof ChestBlockEntity chest) {
                    double d = player.squaredDistanceTo(Vec3d.ofCenter(p));
                    if (!(d < 36.0) && !(d > 256.0) && !KnockerGestures.looksAt(player, Vec3d.ofCenter(p), 0.85)) {
                        BlockPos pos = p.toImmutable();
                        world.playSound(null, pos, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, 0.6F, 0.9F);
                        world.playSound(null, pos, SoundEvents.BLOCK_CHEST_CLOSE, SoundCategory.BLOCKS, 0.6F, 0.9F);
                        if (this.random.nextInt(3) == 0) {
                            ItemStack note = new ItemStack(Items.PAPER);
                            note.set(
                                DataComponentTypes.CUSTOM_NAME, Text.literal("§7" + this.pick("...", "кто ты?", "ты здесь живёшь?", "я просто посмотрел"))
                            );

                            for (int i = 0; i < chest.size(); i++) {
                                if (chest.getStack(i).isEmpty()) {
                                    chest.setStack(i, note);
                                    chest.markDirty();
                                    break;
                                }
                            }
                        }

                        this.knocker.rememberEvent("я тихо заглянул в её сундук");
                        return;
                    }
                }
            }
        }
    }

    private void tickSign(PlayerEntity player) {
        BlockPos home = this.knocker.getHomePos();
        if (!this.signPlaced && home != null && !(player.squaredDistanceTo(Vec3d.ofCenter(home)) < 400.0)) {
            if (KnockerMemoryStore.facts(player.getUuid()).containsKey("who_sign")) {
                this.signPlaced = true;
            } else {
                World world = this.knocker.getWorld();

                for (Direction d : Type.HORIZONTAL) {
                    BlockPos pos = home.offset(d, 2);
                    if (world.getBlockState(pos).isAir() && world.getBlockState(pos.down()).isSolidBlock(world, pos.down())) {
                        world.setBlockState(pos, Blocks.BIRCH_SIGN.getDefaultState());
                        if (world.getBlockEntity(pos) instanceof SignBlockEntity sign) {
                            sign.setText(new SignText().withMessage(1, Text.literal("кто ты?")), true);
                            sign.markDirty();
                        }

                        this.signPlaced = true;
                        KnockerMemoryStore.setFact(player.getUuid(), "who_sign", "done");
                        this.knocker.rememberEvent("я оставил у её кровати табличку «кто ты?»");
                        return;
                    }
                }
            }
        }
    }

    private void tickTrinkets(PlayerEntity player, KnockerPhase phase) {
        if (this.trail != null && this.now() - this.trailTick <= 2400) {
            if (this.now() >= this.nextTrinketTick && !(player.squaredDistanceTo(this.trail) < 144.0)) {
                this.nextTrinketTick = this.now() + 6000 + this.random.nextInt(6000);
                ItemStack item = new ItemStack(TRINKETS[this.random.nextInt(TRINKETS.length)]);
                item.set(
                    DataComponentTypes.CUSTOM_NAME,
                    Text.literal(
                        "§7"
                            + KnockerGender.adapt(
                                phase == KnockerPhase.CURIOUS
                                    ? this.pick("это тебе?..", "ты обронила?", "нашёл...", "я видел, как ты здесь стояла")
                                    : this.pick("это тебе", "я подумал о тебе", "просто так...", "тут ты стояла. я запомнил"),
                                player.getUuid()
                            )
                    )
                );
                ItemEntity e = new ItemEntity(this.knocker.getWorld(), this.trail.x, this.trail.y + 0.3, this.trail.z, item);
                e.setVelocity(0.0, 0.05, 0.0);
                this.knocker.markOwnDrop(e);
                this.knocker.getWorld().spawnEntity(e);
                this.knocker.rememberEvent("оставил ей мелочь там, где она стояла");
                this.trail = null;
            }
        } else {
            if (player.isOnGround()) {
                this.trail = player.getPos();
                this.trailTick = this.now();
            }
        }
    }

    private void tickTorches(PlayerEntity player) {
        World world = this.knocker.getWorld();
        if (this.now() >= this.nextTorchTick && !world.isSkyVisible(player.getBlockPos())) {
            if (world.getLightLevel(LightType.BLOCK, player.getBlockPos()) <= 3) {
                if (!(this.knocker.distanceTo(player) > 16.0F)) {
                    this.nextTorchTick = this.now() + 400;
                    if (this.torchesPlaced < 12) {
                        BlockPos base = player.getBlockPos();

                        for (BlockPos p : BlockPos.iterate(base.add(-2, -1, -2), base.add(2, 1, 2))) {
                            if (!p.equals(base)
                                && !p.equals(base.up())
                                && world.getBlockState(p).isAir()
                                && world.getBlockState(p.down()).isSolidBlock(world, p.down())) {
                                world.setBlockState(p.toImmutable(), Blocks.TORCH.getDefaultState());
                                world.playSound(null, p, SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.6F, 1.0F);
                                this.torchesPlaced++;
                                if (this.torchesPlaced == 1 && this.knocker.getChat().canSpeakUnprompted(300)) {
                                    this.knocker.getChat().say(player, this.pick("тебе темно... держи свет", "так светлее. не бойся", "я посвечу"));
                                }

                                return;
                            }
                        }
                    }
                }
            }
        }
    }

    private void tickWarnings(PlayerEntity player, KnockerPhase phase) {
        if (this.now() - this.warnTick >= 1200) {
            for (HostileEntity e : this.knocker
                .getWorld()
                .getEntitiesByClass(HostileEntity.class, player.getBoundingBox().expand(7.0), ex -> ex.isAlive() && ex.getTarget() == player)) {
                boolean behind = !KnockerGestures.looksAt(player, e.getEyePos(), 0.3);
                if (behind) {
                    this.warnTick = this.now();
                    String what = e instanceof CreeperEntity ? "крипер" : e.getName().getString().toLowerCase();

                    this.knocker.getChat().say(player, switch (phase) {
                        case ATTACHED -> "сзади! " + what + "!";
                        case LOVE -> "осторожно, сзади " + what + "... я рядом";
                        case OBSESSION -> "Сзади " + what + ". Сейчас его не станет.";
                        default -> "ОН СЗАДИ. Я ЕГО УБЬЮ.";
                    });
                    return;
                }
            }
        }
    }

    private String pick(String... lines) {
        return lines[this.random.nextInt(lines.length)];
    }
}
