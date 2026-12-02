package com.theneru.knocker.entity;

import com.theneru.knocker.KnockerGiftUtils;
import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerPhase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.sound.SoundCategory;

public class KnockerMovement {
    public static final int CHEST_SEARCH_RADIUS = 32;
    public static final int GIFT_SEARCH_RADIUS = 8;
    private static final int CHEST_TIMEOUT = 400;
    private final KnockerEntity knocker;
    private BlockPos targetPos = null;
    private KnockerMovement.TargetType targetType = KnockerMovement.TargetType.NONE;
    private int targetTimer = 0;
    private int chestSearchCooldown = 0;
    private final Map<BlockPos, Integer> ignoredChests = new HashMap<>();
    private int followPause = 0;
    private Vec3d flashReturnPos = null;
    private int flashTicks = 0;

    public KnockerMovement(KnockerEntity knocker) {
        this.knocker = knocker;
    }

    public void tick(PlayerEntity player, boolean canSteal) {
        if (player != null && this.flashTicks <= 0) {
            KnockerPhase phase = this.knocker.getPhase();
            if (phase.ordinal() < KnockerPhase.ATTACHED.ordinal()) {
                this.clearTarget();
            } else {
                if (this.chestSearchCooldown > 0) {
                    this.chestSearchCooldown--;
                }

                if (this.followPause > 0) {
                    this.followPause--;
                }

                if (this.targetTimer > 0 && --this.targetTimer == 0) {
                    if (this.targetType == KnockerMovement.TargetType.CHEST && this.targetPos != null) {
                        this.ignoreChest(this.targetPos, 1200);
                    }

                    this.clearTarget();
                }

                if (this.knocker.tickCounter % 10 == 0 || this.targetType == KnockerMovement.TargetType.NONE) {
                    this.chooseTarget(player, phase, canSteal);
                }

                if (this.targetType == KnockerMovement.TargetType.PLAYER) {
                    this.targetPos = player.getBlockPos();
                }

                if (this.targetPos != null) {
                    this.moveToTarget(phase);
                }
            }
        }
    }

    private void chooseTarget(PlayerEntity player, KnockerPhase phase, boolean canSteal) {
        ItemEntity gift = this.findNearestGift(8);
        if (gift != null) {
            this.setTarget(gift.getBlockPos(), KnockerMovement.TargetType.GIFT, 100);
        } else {
            if (canSteal) {
                if (this.targetType == KnockerMovement.TargetType.CHEST && this.isChestWorthStealing(this.targetPos)) {
                    return;
                }

                if (this.chestSearchCooldown <= 0) {
                    this.chestSearchCooldown = 40;
                    BlockPos chest = this.findNearestChest(32);
                    if (chest != null) {
                        this.setTarget(chest, KnockerMovement.TargetType.CHEST, 400);
                        return;
                    }
                }
            }

            if (phase.ordinal() >= KnockerPhase.LOVE.ordinal() && this.followPause <= 0) {
                this.setTarget(player.getBlockPos(), KnockerMovement.TargetType.PLAYER, 0);
            } else {
                this.clearTarget();
            }
        }
    }

    private void setTarget(BlockPos pos, KnockerMovement.TargetType type, int timeout) {
        if (type != this.targetType || !pos.equals(this.targetPos)) {
            this.targetPos = pos.toImmutable();
            this.targetType = type;
            this.targetTimer = timeout;
        }
    }

    public void clearTarget() {
        this.targetPos = null;
        this.targetType = KnockerMovement.TargetType.NONE;
        this.targetTimer = 0;
    }

    private ItemEntity findNearestGift(int radius) {
        List<ItemEntity> items = this.knocker
            .getWorld()
            .getEntitiesByClass(
                ItemEntity.class,
                this.knocker.getBoundingBox().expand((double)radius),
                itemx -> itemx.isAlive()
                        && !this.knocker.isOwnDrop(itemx)
                        && itemx.getOwner() instanceof PlayerEntity
                        && KnockerGiftUtils.isGift(itemx.getStack())
            );
        ItemEntity best = null;
        double bestDist = Double.MAX_VALUE;

        for (ItemEntity item : items) {
            double d = this.knocker.squaredDistanceTo(item);
            if (d < bestDist) {
                bestDist = d;
                best = item;
            }
        }

        return best;
    }

    private BlockPos findNearestChest(int radius) {
        World world = this.knocker.getWorld();
        BlockPos center = this.knocker.getBlockPos();
        int chunkRadius = (radius >> 4) + 1;
        int centerCx = center.getX() >> 4;
        int centerCz = center.getZ() >> 4;
        BlockPos best = null;
        double bestDist = (double)radius * (double)radius;

        for (int cx = centerCx - chunkRadius; cx <= centerCx + chunkRadius; cx++) {
            for (int cz = centerCz - chunkRadius; cz <= centerCz + chunkRadius; cz++) {
                WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz);
                if (chunk != null) {
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        if (be instanceof ChestBlockEntity) {
                            ChestBlockEntity chest = (ChestBlockEntity)be;
                            BlockPos pos = be.getPos();
                            if (Math.abs(pos.getY() - center.getY()) <= 8
                                && !this.isIgnored(pos)
                                && !chest.isEmpty()
                                && !this.knocker.getItems().isStash(pos)) {
                                double d = pos.getSquaredDistance(center);
                                if (d < bestDist) {
                                    bestDist = d;
                                    best = pos.toImmutable();
                                }
                            }
                        }
                    }
                }
            }
        }

        return best;
    }

    private boolean isChestWorthStealing(BlockPos pos) {
        if (pos != null && !this.isIgnored(pos) && !this.knocker.getItems().isStash(pos)) {
            if (this.knocker.getWorld().getBlockEntity(pos) instanceof ChestBlockEntity chest && !chest.isEmpty()) {
                return true;
            }

            return false;
        } else {
            return false;
        }
    }

    public void ignoreChest(BlockPos pos, int ticks) {
        this.ignoredChests.put(pos.toImmutable(), this.knocker.tickCounter + ticks);
    }

    private boolean isIgnored(BlockPos pos) {
        Integer until = this.ignoredChests.get(pos);
        if (until == null) {
            return false;
        } else if (until <= this.knocker.tickCounter) {
            this.ignoredChests.remove(pos);
            return false;
        } else {
            return true;
        }
    }

    private void moveToTarget(KnockerPhase phase) {
        Vec3d target = Vec3d.ofBottomCenter(this.targetPos);
        double distSq = this.knocker.squaredDistanceTo(target);
        double stopDist = this.targetType == KnockerMovement.TargetType.PLAYER ? 2.5 : 1.5;
        if (distSq <= stopDist * stopDist) {
            if (this.targetType == KnockerMovement.TargetType.PLAYER) {
                this.knocker.getNavigation().stop();
            }
        } else {
            if (this.knocker.tickCounter % 10 == 0 || this.knocker.getNavigation().isIdle()) {
                this.knocker.getNavigation().startMovingTo(target.x, target.y, target.z, this.getSpeed(phase));
            }

            if (this.knocker.tickCounter % 60 == 0 && !this.knocker.getNavigation().isIdle() && this.knocker.getRandom().nextInt(4) == 0) {
                this.knocker
                    .getWorld()
                    .playSound(
                        null,
                        this.knocker.getBlockPos(),
                        ModSounds.STEP,
                        SoundCategory.HOSTILE,
                        0.35F,
                        0.9F + this.knocker.getRandom().nextFloat() * 0.2F
                    );
            }
        }
    }

    private double getSpeed(KnockerPhase phase) {
        return switch (phase) {
            case CURIOUS -> 1.0;
            case ATTACHED -> 1.15;
            case LOVE -> 1.3;
            case OBSESSION -> 1.5;
            case PARANOIA -> 1.8;
            default -> 1.0;
        };
    }

    public void pauseFollow(PlayerEntity player, int ticks) {
        this.followPause = ticks;
        this.clearTarget();
        Vec3d away = this.knocker.getPos().subtract(player.getPos());
        if (away.horizontalLengthSquared() < 0.01) {
            away = new Vec3d(1.0, 0.0, 0.0);
        }

        Vec3d to = this.knocker.getPos().add(away.normalize().multiply(10.0));
        this.knocker.getNavigation().startMovingTo(to.x, to.y, to.z, 1.0);
    }

    public boolean isFollowPaused() {
        return this.followPause > 0;
    }

    public boolean isGoingToChest() {
        return this.targetType == KnockerMovement.TargetType.CHEST;
    }

    public boolean isAtChest() {
        return this.targetType == KnockerMovement.TargetType.CHEST
            && this.targetPos != null
            && this.knocker.squaredDistanceTo(Vec3d.ofCenter(this.targetPos)) <= 6.25;
    }

    public BlockPos getTargetPos() {
        return this.targetPos;
    }

    public boolean teleportBehind(PlayerEntity player) {
        return this.placeRelative(player, -2.0, false);
    }

    public boolean appearInFront(PlayerEntity player) {
        boolean ok = this.placeRelative(player, 1.3, true);
        if (ok) {
            this.knocker.showScareLook();
            this.knocker.playAction("appear");
        }

        return ok;
    }

    public boolean flashBehind(PlayerEntity player, int ticks) {
        Vec3d previous = this.flashTicks > 0 && this.flashReturnPos != null ? this.flashReturnPos : this.knocker.getPos();
        if (!this.teleportBehind(player)) {
            return false;
        } else {
            this.flashReturnPos = previous;
            this.flashTicks = ticks;
            return true;
        }
    }

    public void tickFlash() {
        if (this.flashTicks > 0) {
            if (--this.flashTicks == 0 && this.flashReturnPos != null) {
                this.teleportTo(this.flashReturnPos);
                this.flashReturnPos = null;
            }
        }
    }

    public void teleportTo(Vec3d pos) {
        this.knocker.getNavigation().stop();
        this.knocker.refreshPositionAndAngles(pos.x, pos.y, pos.z, this.knocker.getYaw(), this.knocker.getPitch());
    }

    private boolean placeRelative(PlayerEntity player, double forward, boolean facePlayer) {
        float yaw = player.getYaw();
        double rad = Math.toRadians((double)yaw);
        double dirX = -Math.sin(rad);
        double dirZ = Math.cos(rad);
        double[] scales = new double[]{1.0, 0.7, 1.5};
        double[] yOffsets = new double[]{0.0, 1.0, -1.0};

        for (double scale : scales) {
            for (double dy : yOffsets) {
                Vec3d pos = new Vec3d(
                    player.getX() + dirX * forward * scale, player.getY() + dy, player.getZ() + dirZ * forward * scale
                );
                if (this.isFree(pos)) {
                    float knockerYaw = facePlayer ? yaw + 180.0F : yaw;
                    this.clearTarget();
                    this.knocker.getNavigation().stop();
                    this.knocker.refreshPositionAndAngles(pos.x, pos.y, pos.z, knockerYaw, 0.0F);
                    this.knocker.setHeadYaw(knockerYaw);
                    this.knocker.setBodyYaw(knockerYaw);
                    this.knocker
                        .getWorld()
                        .playSound(
                            null,
                            pos.x,
                            pos.y,
                            pos.z,
                            facePlayer ? ModSounds.STINGER : ModSounds.GLITCH,
                            SoundCategory.HOSTILE,
                            facePlayer ? 0.8F : 0.5F,
                            1.0F
                        );
                    return true;
                }
            }
        }

        return false;
    }

    private boolean isFree(Vec3d pos) {
        return this.knocker.getWorld().isSpaceEmpty(this.knocker, this.knocker.getDimensions(this.knocker.getPose()).getBoxAt(pos));
    }

    public static enum TargetType {
        NONE,
        GIFT,
        CHEST,
        PLAYER;
    }
}
