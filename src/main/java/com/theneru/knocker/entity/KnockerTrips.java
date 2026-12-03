package com.theneru.knocker.entity;

import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerPhase;
import java.util.List;
import java.util.Random;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.text.Text;
import net.minecraft.sound.SoundCategory;
import net.minecraft.component.DataComponentTypes;

public class KnockerTrips {
    private static final String[] RETURN_LINES = new String[]{
        "Я вернулся. Скучала?",
        "Я принёс тебе кое-что...",
        "Не спрашивай, где я был.",
        "Я ходил туда, где темно. Это тебе.",
        "Ты ведь не уходила, пока меня не было?"
    };
    private static final String[] NOTES = new String[]{"я видел, как ты спишь", "не открывай дверь никому кроме меня", "я всегда рядом", "ты моя"};
    private static final Item[] STRANGE = new Item[]{
        Items.SKELETON_SKULL, Items.BONE, Items.WITHER_ROSE, Items.ROTTEN_FLESH, Items.SPIDER_EYE
    };
    private static final Item[] VALUABLE = new Item[]{Items.DIAMOND, Items.EMERALD, Items.GOLD_INGOT, Items.AMETHYST_SHARD};
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private final Random random = new Random();
    private boolean away = false;
    private int awayUntil = 0;
    private int nextTripTick = KnockerConfig.ticksBetween(KnockerConfig.tripMin, KnockerConfig.tripMax);
    private int returnKnocks = 0;
    private PlayerEntity returnTo = null;

    public KnockerTrips(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
    }

    public boolean isAway() {
        return this.away;
    }

    public boolean tick(PlayerEntity player) {
        int now = this.knocker.tickCounter;
        if (this.away) {
            if (player != null) {
                this.knocker.setPosition(player.getX(), player.getY() + 40.0, player.getZ());
            }

            this.knocker.setVelocity(Vec3d.ZERO);
            if (this.returnKnocks > 0) {
                if (now % 12 == 0 && this.returnTo != null) {
                    this.returnKnocks--;
                    this.knockNear(this.returnTo);
                    if (this.returnKnocks == 0) {
                        this.comeBack(this.returnTo, false);
                    }
                }

                return true;
            } else {
                if (now >= this.awayUntil && player != null) {
                    this.chooseReturn(player);
                }

                return true;
            }
        } else if (player == null || this.knocker.getPhase() != KnockerPhase.PARANOIA) {
            return false;
        } else if (now >= this.nextTripTick && !this.knocker.getGuard().isFighting() && !(this.knocker.distanceTo(player) > 48.0F)) {
            this.startTrip();
            return true;
        } else {
            return false;
        }
    }

    private void startTrip() {
        this.away = true;
        this.awayUntil = this.knocker.tickCounter + 1200 + this.random.nextInt(2400);
        this.knocker.getNavigation().stop();
        this.knocker.setInvisible(true);
        this.knocker.setNoGravity(true);
        this.knocker.setInvulnerable(true);
    }

    private void chooseReturn(PlayerEntity player) {
        World world = this.knocker.getWorld();
        BlockPos home = this.knocker.getHomePos();
        if (home != null && world.isNight() && player.getBlockPos().getSquaredDistance(home) < 1600.0 && this.random.nextInt(10) < 4) {
            BlockPos window = KnockerDoors.findWindow(world, home, 10);
            if (window != null) {
                KnockerDoors.breakWindowOpening(world, window);
            }

            this.knocker.playAction("break");
            this.restore();
            this.movement.teleportTo(new Vec3d((double)home.getX() + 0.5, (double)home.getY() + 0.6, (double)home.getZ() + 0.5));
            this.knocker.getItems().deliver(player, List.of(this.randomFind()), null);
            this.knocker.getChat().say(player, window != null ? "я дома. жду тебя у кровати." : "я дома. жду тебя.");
        } else if (this.random.nextBoolean()) {
            this.returnKnocks = 3;
            this.returnTo = player;
        } else {
            this.comeBack(player, true);
        }
    }

    private void comeBack(PlayerEntity player, boolean inFront) {
        this.restore();
        if (inFront) {
            this.movement.appearInFront(player);
        } else {
            this.movement.teleportBehind(player);
        }

        this.knocker.getItems().deliver(player, List.of(this.randomFind()), RETURN_LINES[this.random.nextInt(RETURN_LINES.length)]);
    }

    private void restore() {
        this.away = false;
        this.returnKnocks = 0;
        this.knocker.setInvisible(false);
        this.knocker.setNoGravity(false);
        this.knocker.setInvulnerable(false);
        this.nextTripTick = this.knocker.tickCounter + KnockerConfig.ticksBetween(KnockerConfig.tripMin, KnockerConfig.tripMax);
    }

    public void resetAfterLoad() {
        this.knocker.setInvisible(false);
        this.knocker.setNoGravity(false);
        this.knocker.setInvulnerable(false);
    }

    private void knockNear(PlayerEntity player) {
        double rad = Math.toRadians((double)player.getYaw());
        this.knocker
            .getWorld()
            .playSound(
                null,
                player.getX() + Math.sin(rad) * 4.0,
                player.getY() + 1.0,
                player.getZ() - Math.cos(rad) * 4.0,
                ModSounds.KNOCK,
                SoundCategory.HOSTILE,
                1.0F,
                1.0F
            );
    }

    /** A find from the trip: the source is the trip itself, and it is remembered as such. */
    private ItemStack randomFind() {
        ItemStack find = this.legacyFind();
        this.knocker.getMind().rememberItem(find, "нашёл, пока бродил один");
        this.knocker.getMind().items().moved(net.minecraft.registry.Registries.ITEM.getId(find.getItem()).toString(), "отдал игроку после прогулки");
        // Sometimes he also brings back food for his own supplies.
        if (this.random.nextInt(3) == 0) {
            ItemStack food = new ItemStack(this.random.nextBoolean() ? Items.BREAD : Items.APPLE, 1 + this.random.nextInt(3));
            this.knocker.getMind().rememberItem(food, "принёс с прогулки себе в запас");
            this.knocker.getItems().stash(food);
        }
        return find;
    }

    private ItemStack legacyFind() {
        int roll = this.random.nextInt(100);
        if (roll < 35) {
            ItemStack note = new ItemStack(Items.PAPER);
            note.set(DataComponentTypes.CUSTOM_NAME, Text.literal("§7" + NOTES[this.random.nextInt(NOTES.length)]));
            return note;
        } else if (roll < 75) {
            ItemStack strange = new ItemStack(STRANGE[this.random.nextInt(STRANGE.length)]);
            strange.set(DataComponentTypes.CUSTOM_NAME, Text.literal("§7я нашёл это для тебя"));
            return strange;
        } else {
            return new ItemStack(VALUABLE[this.random.nextInt(VALUABLE.length)]);
        }
    }
}
