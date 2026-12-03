package com.theneru.knocker.ai;

import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.entity.KnockerNav;
import com.theneru.knocker.util.KnockerPhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * DynamicEventDirector: Knocker's own pastimes, chosen from what is actually around him and what he
 * cares about — never random noise. Every activity has a cause in the game state:
 * a flower or ripe berries nearby (his collection, his food supply), something in his hands that
 * belongs in his chest, a place he remembers. Runs on the server thread, once a second.
 */
public final class ActivityDirector {
    private final KnockerEntity k;
    private final Random random = new Random();
    private int nextTick = 20 * 60 * 2;

    public ActivityDirector(KnockerEntity knocker) {
        this.k = knocker;
    }

    public void tick(PlayerEntity player) {
        if (k.tickCounter < nextTick || player == null) {
            return;
        }
        nextTick = k.tickCounter + interval();
        if (!idle(player)) {
            return;
        }
        // Order reflects priorities: tidy up first, then gather, then wander to memories.
        if (stashRun(player) || gather(player) || visitPlace(player)) {
            return;
        }
    }

    /** 3–7 minutes, sooner for a more curious Knocker. */
    private int interval() {
        double curiosity = k.getMind().personality().get(Personality.Trait.CURIOSITY) / 100.0;
        int base = 20 * 60 * (3 + random.nextInt(5));
        return (int) (base * (1.4 - curiosity * 0.6));
    }

    private boolean idle(PlayerEntity player) {
        return k.getPhase().ordinal() >= KnockerPhase.CURIOUS.ordinal()
            && !k.isAway()
            && k.getNav().getMode() == KnockerNav.Mode.NONE
            && !k.getGuard().isFighting()
            && !k.getGames().isBusy()
            && !k.getActions().isSitting()
            && !k.getMood().isSulking()
            && !k.getEnding().isActive()
            && k.getTicksSinceTalk() > 20 * 60
            && WorldSnapshot.sameDimension(k, player)
            && k.distanceTo(player) < 64.0F;
    }

    /** Something in his off hand belongs in his chest. */
    private boolean stashRun(PlayerEntity player) {
        ItemStack held = k.getOffHandStack();
        BlockPos stash = k.getItems().getStashPos();
        if (held.isEmpty() || stash == null || k.getBlockPos().getSquaredDistance(stash) > 64 * 64) {
            return false;
        }
        k.getNav().startErrand(player, Vec3d.ofBottomCenter(stash.up()), 20 * 60, () -> {
            ItemStack h = k.getOffHandStack().copy();
            k.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            k.getItems().stash(h);
            k.getMind().feel(Emotion.CALM, 0.2, "разложил свои вещи в скрине");
            k.getMind().note("Ты только что отнёс " + h.getName().getString() + " в свою скриню.");
        });
        return true;
    }

    /** A flower for his collection or ripe berries for his supplies, picked by hand. */
    private boolean gather(PlayerEntity player) {
        if (!KnockerConfig.behaviorGather) {
            return false;
        }
        World w = k.getWorld();
        BlockPos home = k.getHomePos();
        BlockPos origin = k.getBlockPos();
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos p : BlockPos.iterate(origin.add(-14, -3, -14), origin.add(14, 3, 14))) {
            // the player's garden is not his to pick
            if (home != null && p.getSquaredDistance(home) < 24 * 24) {
                continue;
            }
            BlockState s = w.getBlockState(p);
            if (s.isIn(BlockTags.SMALL_FLOWERS) || s.isOf(Blocks.SWEET_BERRY_BUSH) && s.get(SweetBerryBushBlock.AGE) >= 2) {
                found.add(p.toImmutable());
                if (found.size() >= 12) {
                    break;
                }
            }
        }
        if (found.isEmpty()) {
            return false;
        }
        BlockPos target = found.get(random.nextInt(found.size()));
        k.getNav().startErrand(player, Vec3d.ofBottomCenter(target), 20 * 45, () -> pick(player, target));
        return true;
    }

    private void pick(PlayerEntity player, BlockPos pos) {
        World w = k.getWorld();
        BlockState s = w.getBlockState(pos);
        ItemStack got;
        if (s.isIn(BlockTags.SMALL_FLOWERS)) {
            got = new ItemStack(s.getBlock().asItem());
            w.breakBlock(pos, false, k);
        } else if (s.isOf(Blocks.SWEET_BERRY_BUSH) && s.get(SweetBerryBushBlock.AGE) >= 2) {
            int age = s.get(SweetBerryBushBlock.AGE);
            got = new ItemStack(Items.SWEET_BERRIES, age == 3 ? 2 + random.nextInt(2) : 1);
            w.setBlockState(pos, s.with(SweetBerryBushBlock.AGE, 1), 2);
            w.playSound(null, pos, SoundEvents.BLOCK_SWEET_BERRY_BUSH_PICK_BERRIES, SoundCategory.BLOCKS, 1.0F, 0.9F);
        } else {
            return; // someone was faster
        }
        k.getLookControl().lookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        k.getMind().rememberItem(got, "сорвал сам");
        k.getItems().stash(got);
        boolean flower = got.isIn(net.minecraft.registry.tag.ItemTags.SMALL_FLOWERS);
        k.getMind().feel(flower ? Emotion.JOY : Emotion.PROUD, 0.25, (flower ? "сорвал цветок для своей коллекции: " : "собрал себе ягод: ") + got.getName().getString());
        if (flower && k.getMind().items().kept() == 1) {
            k.getMind().autobio("начал собирать свою коллекцию");
        }
        if (k.distanceTo(player) < 24.0F && random.nextInt(2) == 0) {
            k.getChat().sayInitiative(player, (flower ? "ты сорвал цветок (" : "ты собрал ягоды (") + got.getName().getString() + ") и положил в свою скриню");
        }
    }

    /** Goes back to a place he remembers and lingers there for a moment. */
    private boolean visitPlace(PlayerEntity player) {
        if (random.nextInt(3) != 0) {
            return false;
        }
        String dim = WorldSnapshot.dimensionName(k.getWorld().getRegistryKey());
        List<PlaceMemory.Place> options = new ArrayList<>();
        for (PlaceMemory.Place p : k.getMind().places().all()) {
            double d = Math.sqrt(p.pos().getSquaredDistance(k.getBlockPos()));
            if (p.dimension().equals(dim) && d > 16 && d < 96 && !p.name().contains("погиб")) {
                options.add(p);
            }
        }
        if (options.isEmpty()) {
            return false;
        }
        PlaceMemory.Place p = options.get(random.nextInt(options.size()));
        k.getNav().startErrand(player, Vec3d.ofBottomCenter(p.pos()), 20 * 90, () -> {
            k.getMind().feel(Emotion.NOSTALGIC, 0.3, "вернулся к месту «" + p.name() + "»");
            k.getMind().note("Ты сам пришёл к месту «" + p.name() + "» и вспомнил: " + p.event() + ".");
        });
        return true;
    }
}
