package com.theneru.knocker.entity;

import com.theneru.knocker.KnockerAdvancements;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerPhase;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.block.PaneBlock;
import net.minecraft.util.math.Vec3d;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.sound.SoundCategory;
import net.minecraft.registry.tag.BlockTags;

public class KnockerDoors {
    private static final String[][] ASK = new String[][]{
        {"..."},
        {"..."},
        {"тук-тук... можно?", "я зайду?)"},
        {"можно войти?)", "тук-тук... я зайду?)", "это я... открой?)"},
        {"я захожу.", "открой. или я сам.", "я знаю, что ты дома."},
        {"Я ЗНАЮ, ЧТО ТЫ ТАМ.", "тук. тук. тук.", "открой. ОТКРОЙ."}
    };
    private static final String[] LOCKED = new String[]{"...", "...", "закрыто?..", "ты закрылась?..", "Закрылась от меня?", "ЗАПЕРЛАСЬ?"};
    private static final String[] WINDOW = new String[]{
        "...", "...", "я... через окно, ладно?", "прости за окно... хе-хе", "Окно. Тоже вход.", "ТЫ ДУМАЛА, ДВЕРЬ МЕНЯ ОСТАНОВИТ?"
    };
    private static final String[] BREAK_DOOR = new String[]{"", "", "", "", "Я же просил открыть.", "Я ЖЕ ПРОСИЛ ОТКРЫТЬ."};
    private static final String[] OTHER_WAY = new String[]{"...", "...", "ладно... я найду другой вход", "ничего... я найду, как войти", "", ""};
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private final Random random = new Random();
    private final Map<BlockPos, Integer> doorCooldown = new HashMap<>();
    private BlockPos door = null;
    private int timer = 0;
    private int closeTimer = 0;
    private BlockPos doorToClose = null;
    private final Map<BlockPos, Integer> recentlyOpened = new HashMap<>();
    private int otherWayTimer = 0;
    private PlayerEntity target = null;
    private int invitedUntil = 0;

    public KnockerDoors(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
    }

    public void invite(int ticks) {
        this.invitedUntil = this.knocker.tickCounter + ticks;
    }

    public boolean isBusy() {
        return this.door != null;
    }

    public void tick(PlayerEntity player) {
        World world = this.knocker.getWorld();
        if (this.doorToClose != null) {
            this.closeTimer++;
            boolean passed = this.knocker.squaredDistanceTo(Vec3d.ofCenter(this.doorToClose)) > 9.0 && this.closeTimer > 40;
            if (passed || this.closeTimer > 400) {
                this.setDoor(this.doorToClose, false);
                this.doorToClose = null;
            }
        }

        if (this.otherWayTimer > 0
            && --this.otherWayTimer == 0
            && this.target != null
            && !this.target.isRemoved()
            && this.knocker.getPhase() == KnockerPhase.PARANOIA
            && this.random.nextBoolean()) {
            this.movement.teleportBehind(this.target);
        }

        if (this.door != null) {
            this.tickWaiting(world);
        } else if (this.knocker.tickCounter % 10 == 0 && player != null) {
            if (this.knocker.tickCounter < this.invitedUntil) {
                BlockPos d = this.findClosedDoor(world, 2);
                if (d != null && world.getBlockState(d).getBlock() instanceof DoorBlock db && db.getBlockSetType().canOpenByHand()) {
                    this.openAndCloseBehind(d);
                    return;
                }
            }

            KnockerPhase phase = this.knocker.getPhase();
            if (phase.ordinal() >= KnockerPhase.ATTACHED.ordinal() && !this.movement.isFollowPaused()) {
                double dist = (double)this.knocker.distanceTo(player);
                if (!(dist < 3.0) && !(dist > 32.0)) {
                    BlockPos found = this.findClosedDoor(world, 2);
                    if (found != null) {
                        if (this.doorBetween(world, found, player)) {
                            Integer openedAt = this.recentlyOpened.get(found);
                            if (openedAt != null
                                && this.knocker.tickCounter - openedAt < 2400
                                && world.getBlockState(found).getBlock() instanceof DoorBlock db
                                && db.getBlockSetType().canOpenByHand()) {
                                this.openAndCloseBehind(found);
                            } else if (!this.onCooldown(found)) {
                                this.door = found;
                                this.target = player;
                                this.timer = 60;
                                this.knocker.getNavigation().stop();
                                this.knock(world);
                                String[] pool = ASK[phase.ordinal()];
                                this.knocker.getChat().say(player, pool[this.random.nextInt(pool.length)]);
                            }
                        }
                    }
                }
            }
        }
    }

    private void tickWaiting(World world) {
        KnockerPhase phase = this.knocker.getPhase();
        this.knocker.getNavigation().stop();
        if (phase == KnockerPhase.PARANOIA && this.timer % 15 == 0 && this.timer > 0) {
            this.knock(world);
        }

        if (--this.timer <= 0) {
            BlockPos d = this.door;
            this.door = null;
            BlockState state = world.getBlockState(d);
            if (state.getBlock() instanceof DoorBlock doorBlock && !(Boolean)state.get(DoorBlock.OPEN)) {
                int p = phase.ordinal();
                if (doorBlock.getBlockSetType().canOpenByHand()) {
                    this.openAndCloseBehind(d);
                    this.cooldown(d, 2400);
                    return;
                }

                this.cooldown(d, KnockerConfig.ticks(KnockerConfig.doorKnock));
                if (this.target != null) {
                    this.knocker.getChat().say(this.target, LOCKED[p]);
                }

                BlockPos window = findWindow(world, d, 6);
                if (window != null) {
                    this.knocker.playAction("break");
                    boolean tall = breakWindowOpening(world, window);
                    if (this.target != null) {
                        this.knocker.getChat().say(this.target, WINDOW[p]);
                        if (tall) {
                            this.knocker
                                .getNavigation()
                                .startMovingTo((double)window.getX() + 0.5, (double)window.getY(), (double)window.getZ() + 0.5, 1.2);
                        } else if (p >= KnockerPhase.OBSESSION.ordinal()) {
                            this.movement.teleportBehind(this.target);
                        }
                    }

                    return;
                }

                if (p >= KnockerPhase.OBSESSION.ordinal()) {
                    this.knocker.playAction("break");
                    world.breakBlock(d, false);
                    if (this.target != null) {
                        this.knocker.getChat().say(this.target, BREAK_DOOR[p]);
                    }
                } else {
                    if (this.target != null && !OTHER_WAY[p].isEmpty()) {
                        this.knocker.getChat().say(this.target, OTHER_WAY[p]);
                    }

                    this.otherWayTimer = 200;
                }

                return;
            }

            this.cooldown(d, 2400);
        }
    }

    private boolean doorBetween(World world, BlockPos doorPos, PlayerEntity player) {
        BlockState st = world.getBlockState(doorPos);
        if (!(st.getBlock() instanceof DoorBlock)) {
            return false;
        } else {
            Direction f = (Direction)st.get(DoorBlock.FACING);
            Vec3d c = Vec3d.ofCenter(doorPos);
            double me = (this.knocker.getX() - c.x) * (double)f.getOffsetX()
                + (this.knocker.getZ() - c.z) * (double)f.getOffsetZ();
            double her = (player.getX() - c.x) * (double)f.getOffsetX() + (player.getZ() - c.z) * (double)f.getOffsetZ();
            if (me * her >= 0.0) {
                return false;
            } else {
                return player.squaredDistanceTo(c) > 256.0 ? false : !world.isSkyVisible(player.getBlockPos().up());
            }
        }
    }

    private void openAndCloseBehind(BlockPos pos) {
        this.setDoor(pos, true);
        this.recentlyOpened.put(pos.toImmutable(), this.knocker.tickCounter);
        this.doorToClose = pos.toImmutable();
        this.closeTimer = 0;
    }

    public static boolean breakWindowOpening(World world, BlockPos window) {
        world.breakBlock(window, false);
        BlockPos up = window.up();
        BlockPos down = window.down();
        if (isGlass(world.getBlockState(up))) {
            world.breakBlock(up, false);
            return true;
        } else if (isGlass(world.getBlockState(down))) {
            world.breakBlock(down, false);
            return true;
        } else {
            return world.getBlockState(up).isAir() || world.getBlockState(down).isAir();
        }
    }

    public static boolean isGlass(BlockState state) {
        return state.isIn(BlockTags.IMPERMEABLE) || state.getBlock() instanceof PaneBlock && !state.isOf(Blocks.IRON_BARS);
    }

    private void knock(World world) {
        if (this.door != null) {
            world.playSound(null, this.door, ModSounds.KNOCK, SoundCategory.BLOCKS, 0.9F, 1.0F);
            this.knocker
                .getLookControl()
                .lookAt((double)this.door.getX() + 0.5, (double)this.door.getY() + 1.5, (double)this.door.getZ() + 0.5);
            this.knocker.playAction("knock");
            if (this.target != null) {
                KnockerAdvancements.grant(this.target, "knock_knock");
            }
        }
    }

    private void setDoor(BlockPos pos, boolean open) {
        World world = this.knocker.getWorld();
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock doorBlock) {
            doorBlock.setOpen(this.knocker, world, state, pos, open);
        }
    }

    private BlockPos findClosedDoor(World world, int radius) {
        BlockPos center = this.knocker.getBlockPos();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    if (state.getBlock() instanceof DoorBlock && !(Boolean)state.get(DoorBlock.OPEN)) {
                        if (state.get(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
                            pos = pos.down();
                        }

                        return pos.toImmutable();
                    }
                }
            }
        }

        return null;
    }

    public static BlockPos findWindow(World world, BlockPos around, int radius) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;

        for (int x = -radius; x <= radius; x++) {
            for (int y = -1; y <= 3; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = around.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    if (isGlass(state)) {
                        double d = pos.getSquaredDistance(around);
                        if (d < bestDist) {
                            bestDist = d;
                            best = pos.toImmutable();
                        }
                    }
                }
            }
        }

        return best;
    }

    private boolean onCooldown(BlockPos pos) {
        Integer until = this.doorCooldown.get(pos);
        if (until == null) {
            return false;
        } else if (until <= this.knocker.tickCounter) {
            this.doorCooldown.remove(pos);
            return false;
        } else {
            return true;
        }
    }

    private void cooldown(BlockPos pos, int ticks) {
        this.doorCooldown.put(pos.toImmutable(), this.knocker.tickCounter + ticks);
    }
}
