package com.theneru.knocker.entity;

import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.KnockerGiftUtils;
import java.util.ArrayList;
import java.util.Random;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;

public class KnockerSteal {
    public static final int STEAL_COOLDOWN = 6000;
    public static final int MIN_POINTS = 250;
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private final Random random = new Random();
    private int stealCooldown = 0;

    public KnockerSteal(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
    }

    public boolean canSteal() {
        return this.stealCooldown <= 0 && this.knocker.getObsessionPoints() >= 250;
    }

    public void tick() {
        if (this.stealCooldown > 0) {
            this.stealCooldown--;
        }

        if (this.knocker.getObsessionPoints() >= 250) {
            if (this.knocker.tickCounter % 10 == 0) {
                this.pickUpNearbyGifts();
            }

            if (this.canSteal() && this.knocker.tickCounter % 20 == 0 && this.movement.isAtChest()) {
                this.stealFromChest(this.movement.getTargetPos());
            }
        }
    }

    private void pickUpNearbyGifts() {
        for (ItemEntity item : this.knocker
            .getWorld()
            .getEntitiesByClass(
                ItemEntity.class,
                this.knocker.getBoundingBox().expand(1.5),
                itemx -> itemx.isAlive() && !this.knocker.isOwnDrop(itemx) && itemx.getOwner() instanceof PlayerEntity
            )) {
            ItemStack stack = item.getStack();
            if (!stack.isEmpty() && KnockerGiftUtils.isGift(stack)) {
                ItemStack gift = stack.copy();
                item.discard();
                this.knocker.getWorld().playSound(null, this.knocker.getBlockPos(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.NEUTRAL, 0.5F, 1.0F);
                PlayerEntity player = this.knocker.getChosen(16.0);
                this.knocker.getItems().onGiftPickup(gift, player);
                break;
            }
        }
    }

    private void stealFromChest(BlockPos pos) {
        if (pos != null) {
            if (this.knocker.getWorld().getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                ArrayList var8 = new ArrayList();

                for (int hit = 0; hit < chest.size(); hit++) {
                    if (!chest.getStack(hit).isEmpty()) {
                        var8.add(hit);
                    }
                }

                if (var8.isEmpty()) {
                    this.movement.ignoreChest(pos, 2400);
                    this.movement.clearTarget();
                } else {
                    BlockHitResult hitx = this.knocker
                        .getWorld()
                        .raycast(
                            new RaycastContext(this.knocker.getEyePos(), Vec3d.ofCenter(pos), ShapeType.COLLIDER, FluidHandling.NONE, this.knocker)
                        );
                    if (hitx.getType() != Type.MISS && !hitx.getBlockPos().equals(pos)) {
                        this.movement.ignoreChest(pos, 1200);
                        this.movement.clearTarget();
                    } else {
                        this.knocker.playAction("chest");
                        int slot = (Integer)var8.get(this.random.nextInt(var8.size()));
                        ItemStack stolen = chest.removeStack(slot);
                        chest.markDirty();
                        this.stealCooldown = KnockerConfig.ticks(KnockerConfig.steal);
                        this.movement.ignoreChest(pos, this.stealCooldown);
                        this.movement.clearTarget();
                        this.knocker.getWorld().playSound(null, pos, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, 0.5F, 0.8F);
                        this.knocker.getWorld().playSound(null, pos, SoundEvents.BLOCK_CHEST_CLOSE, SoundCategory.BLOCKS, 0.5F, 0.8F);
                        this.keepStolen(stolen);
                        PlayerEntity player = this.knocker.getChosen(16.0);
                        if (player != null) {
                            this.knocker.getChat().say(player, "Мне это пригодится...");
                        }
                    }
                }
            } else {
                this.movement.clearTarget();
            }
        }
    }

    private void keepStolen(ItemStack stack) {
        if (!stack.isEmpty()) {
            this.knocker.getItems().handleStolen(stack);
        }
    }

    public int getStealCooldown() {
        return this.stealCooldown;
    }

    public void setStealCooldown(int cooldown) {
        this.stealCooldown = cooldown;
    }
}
