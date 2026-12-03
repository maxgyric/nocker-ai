package com.theneru.knocker.entity;

import com.theneru.knocker.KnockerAdvancements;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.KnockerGiftUtils;
import com.theneru.knocker.util.KnockerMessages;
import com.theneru.knocker.util.KnockerPhase;
import com.theneru.knocker.util.KnockerWords;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.world.Heightmap.Type;

public class KnockerItems {
    private static final String[] FAVORITE_FOOD_LINES = new String[]{
        "...|м...",
        "м... вкусно...|это... моё любимое?..|откуда ты знаешь?..",
        "Это моё любимое... спасибо|Хлеб... как раньше, когда я был живым|Ты угадала...",
        "Ты помнишь, что я люблю... я так счастлив|Моё любимое... от тебя. Это лучше всего|Ты заботишься обо мне...",
        "Ты знаешь меня. Только ты.|Ты запомнила. Значит, думаешь обо мне.|Никто больше не знает, что я люблю. Только ты.",
        "Моё любимое... ты меня изучала? Хе-хе...|Ты знаешь обо мне всё... так нечестно. Я тоже хочу знать о тебе ВСЁ.|Вкусно. Я съем всё, что ты дашь."
    };
    private static final String[] FOOD_LINES = new String[]{
        "...|...",
        "...спасибо|ням...|это мне?..|вкусно...",
        "Спасибо... я давно не ел|Ты делишься со мной?..|Спасибо... правда",
        "Ты кормишь меня... как мило|Вкусно... спасибо тебе|Ты такая заботливая...|Я съем всё до крошки",
        "Ешь со мной. Всегда.|Только из твоих рук.|Спасибо. Не корми так никого больше.",
        "Ты не отравила это?.. Хе-хе. Шучу.|Вкусно... но ты вкуснее пахнешь.|Я съел. Теперь часть тебя во мне."
    };
    private static final String[] HATED_LINES = new String[]{
        "...|...",
        "фу...|не надо...|бе...",
        "Это... невкусно. Не надо так|Фу. Забери|Я такое не ем...",
        "Фу... ты правда думала, что я это ем?..|Это гадость... но я не обижаюсь|Забери, пожалуйста...",
        "Ты издеваешься?|Ещё раз — и я обижусь.|Это мусор. Я не мусор.",
        "ТЫ ХОЧЕШЬ МЕНЯ ОТРАВИТЬ?|Ты кормишь меня ЭТИМ? После всего?|Я запомню это."
    };
    private static final String[] WEAPON_LINES = new String[]{
        "...|...",
        "это... мне?|острое...|зачем?..",
        "Я буду защищать тебя им|Теперь я смогу тебя охранять|Спасибо... я не подведу",
        "Теперь никто к тебе не подойдёт|Я буду рядом. С этим.|Ты доверяешь мне оружие?..",
        "Хорошее оружие. Для тех, кто к тебе подойдёт.|Острое. Как то, что я чувствую.|Теперь все узнают, что ты под защитой.",
        "Спасибо. Теперь я смогу... защищать. Хе-хе.|Острое... интересно, каково это — на тебе?.. шучу.|Теперь никто. Никто. НИКТО не подойдёт."
    };
    private static final String[] FLOWER_LINES = new String[]{
        "...|...",
        "цветок?..|красиво...|мне?..",
        "Никто не дарил мне цветов...|Я сохраню его|Он пахнет тобой",
        "Я сохраню это... навсегда|Ты даришь мне цветы... я сейчас расплачусь|Красиво... как ты",
        "Я спрячу его. Там, где никто не найдёт.|Цветы от тебя. Мои.|Я засушу его. Чтобы он остался навсегда.",
        "Цветы... на могилы тоже кладут цветы.|Я засушу его... как всё, что ты мне даёшь.|Он завянет. А я — нет."
    };
    private static final String[] VALUABLE_LINES = new String[]{
        "...|...",
        "блестит...|это мне?..|зачем...",
        "Это... слишком. Спасибо|Я сохраню|Блестит, как твои глаза",
        "Я сохраню это... в особом месте|Ты слишком добрая ко мне...|Это сокровище. Как ты.",
        "Моё. Как и ты.|Я положу это к остальному. К твоим вещам.|Спасибо. Я это заслужил.",
        "Ты платишь мне?.. За что? ЧТО ТЫ СДЕЛАЛА?|Подкупаешь меня? Хе-хе...|Моё. МОЁ. Как ты."
    };
    private static final String[] STASH_FOUND = new String[]{
        "...",
        "э-это... не моё...",
        "Не смотри туда... пожалуйста",
        "Ты... ты не должна была это видеть... это всё твоё, я просто хранил",
        "Это моё. Закрой. Сейчас же.",
        "ТЫ РЫЛАСЬ В МОИХ ВЕЩАХ?"
    };
    private static final String[] NEAR_STASH = new String[]{
        null, null, "там ничего нет... правда", "не копай там... пожалуйста", "Отойди оттуда.", "НЕ ТРОГАЙ. ЭТО. МЕСТО."
    };
    private static final String[] FOOD_PRESENT = new String[]{
        null, null, "ты голодная... я принёс", "Поешь... я не хочу, чтобы тебе было плохо", "Ешь. Ты должна быть сильной. Для меня.", "Ешь. ЕШЬ. Я смотрю."
    };
    private static final String[] DIAMOND_PRESENT = new String[]{
        null, null, null, "Я нашёл это... оно блестит как твои глаза", "Подарок. Не теряй его.", "Я достал его глубоко-глубоко... там, где темно. Для тебя."
    };
    private static final String[] REQUEST_OK = new String[]{"...", "...подожди", "Сейчас... подожди немного", "Для тебя? Сейчас принесу...", "", ""};
    private static final String[] REQUEST_PRICE = new String[]{
        "", "", "", "", "Принесу. Но сначала скажи, что ты моя.", "Хорошо... но скажи: «я твоя». Скажи это."
    };
    private static final String[] REQUEST_NO = new String[]{
        "...", "нет... не сейчас", "Не сейчас... позже", "Прости... я ничего не нашёл", "Заслужи.", "НЕТ. Ты слишком много просишь."
    };
    private static final String[] REQUEST_BUSY = new String[]{
        "...", "я уже приносил...", "Подожди... я недавно приносил", "Чуть позже... хорошо?", "Ты уже получила своё.", "ЕЩЁ? Тебе всегда мало."
    };
    private static final String[] DELIVER = new String[]{"...", "вот...", "Держи...", "Это тебе...", "Держи. Не потеряй.", "Держи. Ты должна мне."};
    private static final String[] PRICE_PAID = new String[]{"", "", "", "", "Хорошая... держи.", "Вот так... МОЯ. Держи."};
    private static final String[] PRICE_REFUSED = new String[]{"", "", "", "", "Не хочешь?.. Ладно. Ничего не получишь.", "НЕТ? Тогда НИЧЕГО."};
    private static final int[] REQUEST_CHANCE = new int[]{0, 15, 35, 55, 75, 90};
    private static final Item[] PRESENT_FOOD = new Item[]{
        Items.BREAD, Items.COOKED_BEEF, Items.BAKED_POTATO, Items.COOKED_CHICKEN, Items.APPLE
    };
    private static final Item[] CREEPY_FINDS = new Item[]{
        Items.BONE, Items.SKELETON_SKULL, Items.SPIDER_EYE, Items.WITHER_ROSE, Items.ROTTEN_FLESH
    };
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private final Random random = new Random();
    private ItemStack eating = ItemStack.EMPTY;
    private ItemStack offhandBeforeEating = ItemStack.EMPTY;
    private ItemStack weaponBeforeEating = ItemStack.EMPTY;
    private int eatTicks = 0;
    private BlockPos stashPos = null;
    private int stashFoundCooldown = 0;
    private int nearStashCooldown = 0;
    private int nextFoodPresentTick = 6000;
    private int nextDiamondTick = 36000;
    private int requestCooldownUntil = 0;
    private KnockerItems.RequestKind pendingPriceKind = null;
    private int pendingPriceUntil = 0;
    private KnockerItems.RequestKind pendingDelivery = null;
    private int pendingDeliveryTick = 0;
    private PlayerEntity pendingPlayer = null;
    private int thanksCooldown = 0;
    private static final String[] GIVE_BACK = new String[]{
        "...", "...на", "Прости... держи", "Держи. Я просто хотел подержать", "Ладно. Только для тебя.", "НЕТ. Это моё теперь."
    };

    public KnockerItems(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
    }

    private int now() {
        return this.knocker.tickCounter;
    }

    private int phase() {
        return this.knocker.getPhase().ordinal();
    }

    public void tick(PlayerEntity player) {
        if (this.thanksCooldown > 0) {
            this.thanksCooldown--;
        }

        if (this.stashFoundCooldown > 0) {
            this.stashFoundCooldown--;
        }

        if (this.nearStashCooldown > 0) {
            this.nearStashCooldown--;
        }

        this.tickEating();
        if (this.pendingDelivery != null && this.now() >= this.pendingDeliveryTick && this.pendingPlayer != null && !this.pendingPlayer.isRemoved()) {
            List<ItemStack> have = this.itemsFor(this.pendingDelivery);
            if (have.isEmpty()) {
                this.knocker.getChat().say(this.pendingPlayer, "...я поискал в своей скрине. там нет ничего такого. найду — принесу.");
            } else {
                this.deliver(this.pendingPlayer, have, DELIVER[this.phase()]);
            }
            this.pendingDelivery = null;
        }

        if (this.pendingPriceKind != null && this.now() > this.pendingPriceUntil) {
            this.pendingPriceKind = null;
        }

        if (this.now() % 100 == 0 && player != null) {
            double dist = (double)this.knocker.distanceTo(player);
            if (this.stashPos != null
                && this.nearStashCooldown <= 0
                && NEAR_STASH[this.phase()] != null
                && player.getBlockPos().getSquaredDistance(this.stashPos) < 36.0) {
                this.nearStashCooldown = 6000;
                this.knocker.getChat().say(player, NEAR_STASH[this.phase()]);
            }

            if (!(dist > 24.0) && this.knocker.getChat().canSpeakUnprompted(400)) {
                int points = this.knocker.getObsessionPoints();
                if (points < 300
                    || this.now() < this.nextFoodPresentTick
                    || player.getHungerManager().getFoodLevel() > 10 && !(player.getHealth() < 8.0F) && hasFood(player)) {
                    if (points >= 400 && this.now() >= this.nextDiamondTick) {
                        this.nextDiamondTick = this.now() + KnockerConfig.ticksBetween(KnockerConfig.diamondMin, KnockerConfig.diamondMax);
                        String line = DIAMOND_PRESENT[this.phase()];
                        List<ItemStack> diamond = line == null ? List.of() : this.itemsFor(KnockerItems.RequestKind.DIAMOND);
                        if (!diamond.isEmpty()) {
                            this.deliver(player, diamond, line);
                        }
                    }
                } else {
                    this.nextFoodPresentTick = this.now() + KnockerConfig.ticks(KnockerConfig.foodPresent);
                    String line = FOOD_PRESENT[this.phase()];
                    List<ItemStack> food = line == null ? List.of() : this.itemsFor(KnockerItems.RequestKind.FOOD);
                    if (!food.isEmpty()) {
                        this.deliver(player, food, line);
                    }
                }
            }
        }
    }

    public void onGiftPickup(ItemStack stack, PlayerEntity player) {
        this.knocker.getGames().onGift(stack);
        if (player != null) {
            KnockerAdvancements.grant(player, "first_gift");
        }

        if (player != null && KnockerGiftUtils.classify(stack) != KnockerGiftUtils.Kind.HATED_FOOD) {
            this.knocker.getMood().onGift(player);
        }

        KnockerGiftUtils.Kind kind = KnockerGiftUtils.classify(stack);
        this.knocker.addObsession(KnockerGiftUtils.getGiftPoints(stack));
        String itemName = stack.getName().getString();

        this.knocker.rememberEvent(switch (kind) {
            case HATED_FOOD -> "она дала мне гадость: " + itemName;
            case WEAPON -> "она подарила мне оружие: " + itemName;
            case FAVORITE_FOOD -> "она угостила меня моим любимым: " + itemName;
            default -> "она подарила мне: " + itemName;
        });
        int p = this.phase();

        String line = switch (kind) {
            case HATED_FOOD -> {
                this.throwBack(stack, player);
                if (p == KnockerPhase.PARANOIA.ordinal()) {
                    this.knocker.onInsulted();
                }

                yield this.variant(HATED_LINES[p]);
            }
            case WEAPON -> {
                this.equipWeapon(stack);
                yield this.variant(WEAPON_LINES[p]);
            }
            case FAVORITE_FOOD -> {
                this.startEating(stack);
                yield null;
            }
            case FOOD -> {
                this.startEating(stack);
                yield null;
            }
            case FLOWER -> {
                this.knocker.getMind().rememberItem(stack, "подарок игрока");
                this.stash(stack);
                this.knocker.spawnParticles(ParticleTypes.HEART, 5);
                yield this.variant(FLOWER_LINES[p]);
            }
            case VALUABLE -> {
                this.knocker.getMind().rememberItem(stack, "подарок игрока");
                this.stash(stack);
                this.knocker.spawnParticles(ParticleTypes.HEART, 5);
                yield this.variant(VALUABLE_LINES[p]);
            }
            case JUNK -> null;
        };
        if (line != null && player != null) {
            this.thank(player, line);
        }
    }

    public void handleStolen(ItemStack stack) {
        switch (KnockerGiftUtils.classify(stack)) {
            case WEAPON:
                this.equipWeapon(stack);
                break;
            case JUNK:
                this.throwAway(stack);
                break;
            default:
                this.stash(stack);
        }
    }

    public String handleGiveBack(PlayerEntity player, String norm) {
        if (!KnockerMessages.containsAny(norm, "отдай", "верни", "дай обратно", "это моё", "это мое", "положи", "брось")) {
            return null;
        } else {
            ItemStack held = !this.weaponBeforeEating.isEmpty() ? this.weaponBeforeEating : this.knocker.getMainHandStack();
            if (!held.isEmpty() && (this.eating.isEmpty() || !this.weaponBeforeEating.isEmpty())) {
                int p = this.phase();
                if (p == KnockerPhase.PARANOIA.ordinal()) {
                    return GIVE_BACK[p];
                } else {
                    ItemStack give = held.copy();
                    if (!this.weaponBeforeEating.isEmpty()) {
                        this.weaponBeforeEating = ItemStack.EMPTY;
                    } else {
                        this.knocker.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                    }

                    this.knocker.playAction("give");
                    player.getInventory().offerOrDrop(give);
                    this.knocker.rememberEvent("она попросила вернуть " + give.getName().getString() + ", и я отдал");
                    return GIVE_BACK[p];
                }
            } else {
                return null;
            }
        }
    }

    private String variant(String entry) {
        return this.knocker.getChat().getBrain().pick(entry.split("\\|"));
    }

    private void thank(PlayerEntity player, String line) {
        if (this.thanksCooldown > 0) {
            this.knocker.spawnParticles(ParticleTypes.HEART, 2);
        } else {
            this.thanksCooldown = 500;
            this.knocker.getChat().say(player, line);
        }
    }

    private void startEating(ItemStack food) {
        if (!this.eating.isEmpty()) {
            this.stash(food);
        } else {
            this.eating = food.copyWithCount(1);
            if (food.getCount() > 1) {
                this.stash(food.copyWithCount(food.getCount() - 1));
            }

            this.offhandBeforeEating = this.knocker.getOffHandStack().copy();
            this.weaponBeforeEating = this.knocker.getMainHandStack().copy();
            this.knocker.equipStack(EquipmentSlot.MAINHAND, this.eating.copy());
            this.knocker.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            this.eatTicks = 40;
        }
    }

    private void tickEating() {
        if (!this.eating.isEmpty()) {
            World world = this.knocker.getWorld();
            if (this.eatTicks % 4 == 0 && world instanceof ServerWorld server) {
                Vec3d mouth = this.knocker.getEyePos().add(this.knocker.getRotationVec(1.0F).multiply(0.3));
                server.spawnParticles(
                    new ItemStackParticleEffect(ParticleTypes.ITEM, this.eating), mouth.x, mouth.y - 0.1, mouth.z, 4, 0.08, 0.08, 0.08, 0.05
                );
                world.playSound(
                    null,
                    this.knocker.getX(),
                    this.knocker.getY(),
                    this.knocker.getZ(),
                    SoundEvents.ENTITY_GENERIC_EAT,
                    SoundCategory.NEUTRAL,
                    0.6F,
                    0.9F + this.random.nextFloat() * 0.2F
                );
            }

            if (--this.eatTicks <= 0) {
                boolean favorite = KnockerGiftUtils.classify(this.eating) == KnockerGiftUtils.Kind.FAVORITE_FOOD;
                world.playSound(
                    null,
                    this.knocker.getX(),
                    this.knocker.getY(),
                    this.knocker.getZ(),
                    SoundEvents.ENTITY_PLAYER_BURP,
                    SoundCategory.NEUTRAL,
                    0.5F,
                    1.0F
                );
                this.knocker.heal(4.0F);
                this.knocker.spawnParticles(ParticleTypes.HEART, favorite ? 6 : 3);
                this.knocker.equipStack(EquipmentSlot.MAINHAND, this.weaponBeforeEating);
                this.knocker.equipStack(EquipmentSlot.OFFHAND, this.offhandBeforeEating);
                this.eating = ItemStack.EMPTY;
                this.offhandBeforeEating = ItemStack.EMPTY;
                this.weaponBeforeEating = ItemStack.EMPTY;
                PlayerEntity player = this.knocker.getChosen(16.0);
                if (player != null) {
                    this.thank(player, this.variant((favorite ? FAVORITE_FOOD_LINES : FOOD_LINES)[this.phase()]));
                }

                if (player != null && favorite) {
                    this.knocker.getThoughts().onFavoriteFood(player, this.knocker.getPhase());
                }
            }
        }
    }

    private static boolean hasFood(PlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            if (player.getInventory().getStack(i).contains(DataComponentTypes.FOOD)) {
                return true;
            }
        }

        return false;
    }

    private void throwBack(ItemStack stack, PlayerEntity player) {
        World world = this.knocker.getWorld();
        ItemEntity item = new ItemEntity(
            world, this.knocker.getX(), this.knocker.getEyeY() - 0.3, this.knocker.getZ(), stack.copy()
        );
        Vec3d dir = player != null ? player.getPos().subtract(this.knocker.getPos()).normalize() : this.knocker.getRotationVec(1.0F);
        item.setVelocity(dir.x * 0.35, 0.25, dir.z * 0.35);
        item.setPickupDelay(40);
        world.spawnEntity(item);
        this.knocker.markOwnDrop(item);
        world.playSound(
            null,
            this.knocker.getX(),
            this.knocker.getY(),
            this.knocker.getZ(),
            SoundEvents.ENTITY_LLAMA_SPIT,
            SoundCategory.NEUTRAL,
            0.7F,
            1.0F
        );
        this.knocker.playAction("spit");
    }

    private void throwAway(ItemStack stack) {
        World world = this.knocker.getWorld();
        double angle = this.random.nextDouble() * Math.PI * 2.0;
        ItemEntity item = new ItemEntity(world, this.knocker.getX(), this.knocker.getEyeY(), this.knocker.getZ(), stack.copy());
        item.setVelocity(Math.cos(angle) * 0.6, 0.4, Math.sin(angle) * 0.6);
        world.spawnEntity(item);
        this.knocker.markOwnDrop(item);
    }

    private void equipWeapon(ItemStack weapon) {
        if (!this.eating.isEmpty()) {
            if (!this.weaponBeforeEating.isEmpty()) {
                this.stash(this.weaponBeforeEating.copy());
            }

            this.weaponBeforeEating = weapon.copyWithCount(1);
        } else {
            ItemStack old = this.knocker.getMainHandStack();
            if (!old.isEmpty()) {
                this.stash(old.copy());
            }

            this.knocker.equipStack(EquipmentSlot.MAINHAND, weapon.copyWithCount(1));
        }
    }

    public boolean isEating() {
        return !this.eating.isEmpty();
    }

    public boolean isStash(BlockPos pos) {
        return this.stashPos != null && this.stashPos.equals(pos);
    }

    public void stash(ItemStack stack) {
        if (!stack.isEmpty()) {
            ChestBlockEntity chest = this.ensureStashChest();
            if (chest == null || !insert(chest, stack)) {
                if (this.knocker.getOffHandStack().isEmpty() && this.eating.isEmpty()) {
                    this.knocker.equipStack(EquipmentSlot.OFFHAND, stack.copy());
                } else {
                    this.throwAway(stack);
                }
            }
        }
    }

    private static boolean insert(ChestBlockEntity chest, ItemStack stack) {
        ItemStack rest = stack.copy();

        for (int i = 0; i < chest.size() && !rest.isEmpty(); i++) {
            ItemStack slot = chest.getStack(i);
            if (slot.isEmpty()) {
                chest.setStack(i, rest.copy());
                rest = ItemStack.EMPTY;
            } else if (ItemStack.areItemsAndComponentsEqual(slot, rest) && slot.getCount() < slot.getMaxCount()) {
                int move = Math.min(rest.getCount(), slot.getMaxCount() - slot.getCount());
                slot.increment(move);
                rest.decrement(move);
            }
        }

        chest.markDirty();
        return rest.isEmpty();
    }

    private ChestBlockEntity ensureStashChest() {
        World world = this.knocker.getWorld();
        if (this.stashPos != null) {
            if (world.isChunkLoaded(this.stashPos)) {
                BlockEntity player = world.getBlockEntity(this.stashPos);
                if (player instanceof ChestBlockEntity) {
                    return (ChestBlockEntity)player;
                }
            }

            if (!world.isChunkLoaded(this.stashPos)) {
                return null;
            }

            this.stashPos = null;
        }

        BlockPos base = this.knocker.getHomePos() != null ? this.knocker.getHomePos() : this.knocker.getBlockPos();
        PlayerEntity player = this.knocker.getChosen(64.0);

        for (int attempt = 0; attempt < 30; attempt++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            int distance = 12 + this.random.nextInt(13);
            int x = base.getX() + (int)Math.round(Math.cos(angle) * (double)distance);
            int z = base.getZ() + (int)Math.round(Math.sin(angle) * (double)distance);
            BlockPos column = new BlockPos(x, base.getY(), z);
            if (world.isChunkLoaded(column)) {
                int top = world.getTopY(Type.WORLD_SURFACE, x, z);
                BlockPos pos = new BlockPos(x, top - 3, z);
                if (player == null || !(player.getBlockPos().getSquaredDistance(pos) < 100.0)) {
                    BlockState here = world.getBlockState(pos);
                    BlockState above = world.getBlockState(pos.up());
                    if (!here.isAir()
                        && here.getFluidState().isEmpty()
                        && !above.isAir()
                        && above.getFluidState().isEmpty()
                        && world.getBlockEntity(pos) == null) {
                        world.setBlockState(pos, Blocks.CHEST.getDefaultState());
                        if (world.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                            this.stashPos = pos.toImmutable();
                            this.knocker.getMind().rememberPlace("моя скриня", this.stashPos, "сюда я складываю свои вещи", 5);
                            return chest;
                        }
                    }
                }
            }
        }

        return null;
    }

    public void onStashOpened(PlayerEntity player) {
        if (this.stashFoundCooldown <= 0) {
            this.stashFoundCooldown = 1200;
            int p = this.phase();
            this.knocker.rememberEvent("она нашла мой тайный сундук");
            this.knocker.getChat().say(player, STASH_FOUND[p]);
            if (p == KnockerPhase.PARANOIA.ordinal()) {
                this.knocker.onInsulted();
                this.movement.appearInFront(player);
            } else if (p == KnockerPhase.OBSESSION.ordinal()) {
                this.movement.teleportBehind(player);
            } else if (p >= KnockerPhase.CURIOUS.ordinal()) {
                this.knocker.playAction("shy");
                this.movement.pauseFollow(player, 600);
            }
        }
    }

    public String handleChat(PlayerEntity player, String norm) {
        int p = this.phase();
        if (this.pendingPriceKind != null) {
            if (KnockerMessages.containsAny(norm, KnockerWords.NOT_YOURS) && !KnockerMessages.containsPhrase(norm, "я твоя")) {
                this.pendingPriceKind = null;
                return PRICE_REFUSED[p];
            }

            if (KnockerMessages.containsAny(norm, KnockerWords.I_AM_YOURS)) {
                KnockerItems.RequestKind kind = this.pendingPriceKind;
                this.pendingPriceKind = null;
                this.knocker.addObsession(3);
                this.deliver(player, this.itemsFor(kind), null);
                return PRICE_PAID[p];
            }
        }

        KnockerItems.RequestKind kind = detectRequest(norm);
        if (kind == null) {
            return null;
        } else if (this.now() >= this.requestCooldownUntil && this.pendingDelivery == null) {
            int chance = REQUEST_CHANCE[p];
            if (kind == KnockerItems.RequestKind.DIAMOND) {
                chance = p >= KnockerPhase.LOVE.ordinal() ? chance / 2 : 0;
            }

            if (this.random.nextInt(100) >= chance) {
                this.requestCooldownUntil = this.now() + 1200;
                return REQUEST_NO[p];
            } else {
                this.requestCooldownUntil = this.now() + 3600;
                // 2.0: the "say you're mine" price for a gift is gone — no pressure mechanics.
                this.pendingDelivery = kind;
                this.pendingPlayer = player;
                this.pendingDeliveryTick = this.now() + 100 + this.random.nextInt(100);
                return REQUEST_OK[p];
            }
        } else {
            return REQUEST_BUSY[p];
        }
    }

    private static KnockerItems.RequestKind detectRequest(String norm) {
        if (KnockerMessages.containsAny(norm, KnockerWords.ASK_DIAMOND)) {
            return KnockerItems.RequestKind.DIAMOND;
        } else if (KnockerMessages.containsAny(norm, KnockerWords.ASK_FOOD)) {
            return KnockerItems.RequestKind.FOOD;
        } else {
            return KnockerMessages.containsAny(norm, KnockerWords.ASK_ANY) ? KnockerItems.RequestKind.ANY : null;
        }
    }

    private Item favoriteFoodOr(Item fallback) {
        PlayerEntity p = this.knocker.getChosen(64.0);
        Item fav = p == null ? null : KnockerFavorites.food(p.getUuid());
        return fav != null && this.random.nextInt(10) < 7 ? fav : fallback;
    }

    /**
     * 2.0: what Knocker can give comes from his own chest (gifts he kept, things he picked or found).
     * Takes up to {@code max} items matching the filter; empty when he has nothing suitable.
     */
    public ItemStack takeFromStash(java.util.function.Predicate<ItemStack> filter, int max) {
        if (this.stashPos == null) {
            return ItemStack.EMPTY;
        }
        ChestBlockEntity chest = this.ensureStashChest();
        if (chest == null) {
            return ItemStack.EMPTY;
        }
        for (int i = 0; i < chest.size(); i++) {
            ItemStack s = chest.getStack(i);
            if (!s.isEmpty() && filter.test(s)) {
                ItemStack out = s.split(Math.min(max, s.getCount()));
                chest.markDirty();
                this.knocker.getMind().items().moved(net.minecraft.registry.Registries.ITEM.getId(out.getItem()).toString(), "отдал игроку, день " + this.knocker.getMind().day());
                return out;
            }
        }
        return ItemStack.EMPTY;
    }

    public boolean hasStash() {
        return this.stashPos != null;
    }

    public BlockPos getStashPos() {
        return this.stashPos;
    }

    private List<ItemStack> itemsFor(KnockerItems.RequestKind kind) {
        List<ItemStack> list = new ArrayList<>();
        ItemStack fromChest = switch (kind) {
            case FOOD -> this.takeFromStash(s -> s.contains(net.minecraft.component.DataComponentTypes.FOOD), 5);
            case DIAMOND -> this.takeFromStash(s -> s.isOf(Items.DIAMOND), 1);
            default -> this.takeFromStash(s -> true, 3);
        };
        if (!fromChest.isEmpty()) {
            list.add(fromChest);
        }
        return list;
    }

    /** 1.0.0 behaviour (items from nothing), kept only for reference. */
    @SuppressWarnings("unused")
    private List<ItemStack> legacyItemsFor(KnockerItems.RequestKind kind) {
        List<ItemStack> list = new ArrayList<>();
        switch (kind) {
            case FOOD:
                list.add(new ItemStack(this.favoriteFoodOr(PRESENT_FOOD[this.random.nextInt(PRESENT_FOOD.length)]), 5));
                break;
            case DIAMOND:
                list.add(new ItemStack(Items.DIAMOND));
                break;
            case ANY:
                int roll = this.random.nextInt(100);
                if (this.phase() == KnockerPhase.PARANOIA.ordinal() && roll < 30) {
                    ItemStack creepy = new ItemStack(CREEPY_FINDS[this.random.nextInt(CREEPY_FINDS.length)]);
                    creepy.set(DataComponentTypes.CUSTOM_NAME, Text.literal("§7я нашёл это для тебя"));
                    list.add(creepy);
                } else if (roll < 50) {
                    list.add(new ItemStack(PRESENT_FOOD[this.random.nextInt(PRESENT_FOOD.length)], 5));
                } else if (roll < 70) {
                    list.add(new ItemStack(this.random.nextBoolean() ? Items.OXEYE_DAISY : Items.POPPY));
                } else if (roll < 85) {
                    list.add(new ItemStack(Items.IRON_INGOT, 3));
                } else if (roll < 95) {
                    list.add(new ItemStack(Items.EMERALD));
                } else {
                    list.add(new ItemStack(Items.DIAMOND));
                }
        }

        return list;
    }

    public boolean aiGift(PlayerEntity player) {
        if (this.now() >= this.requestCooldownUntil && this.phase() >= KnockerPhase.ATTACHED.ordinal()) {
            List<ItemStack> food = this.itemsFor(KnockerItems.RequestKind.FOOD);
            if (food.isEmpty()) {
                return false;
            }
            this.requestCooldownUntil = this.now() + 6000;
            this.deliver(player, food, null);
            return true;
        }
        return false;
    }

    public void deliver(PlayerEntity player, List<ItemStack> stacks, String line) {
        if (this.knocker.distanceTo(player) > 6.0F) {
            this.movement.teleportBehind(player);
        }

        this.knocker.getLookControl().lookAt(player, 30.0F, 30.0F);
        this.knocker.playAction("give");
        World world = this.knocker.getWorld();

        for (ItemStack stack : stacks) {
            ItemEntity item = new ItemEntity(world, player.getX(), player.getY() + 0.3, player.getZ(), stack.copy());
            item.setVelocity(0.0, 0.1, 0.0);
            item.setPickupDelay(10);
            world.spawnEntity(item);
            this.knocker.markOwnDrop(item);
        }

        if (line != null && !line.isEmpty()) {
            this.knocker.getChat().say(player, line);
        }

        this.knocker.rememberEvent("я принёс ей подарок");
    }

    public void writeNbt(NbtCompound nbt) {
        if (this.stashPos != null) {
            nbt.putInt("StashX", this.stashPos.getX());
            nbt.putInt("StashY", this.stashPos.getY());
            nbt.putInt("StashZ", this.stashPos.getZ());
        }
    }

    public void readNbt(NbtCompound nbt) {
        if (nbt.contains("StashX")) {
            this.stashPos = new BlockPos(nbt.getInt("StashX"), nbt.getInt("StashY"), nbt.getInt("StashZ"));
        }
    }

    public static enum RequestKind {
        FOOD,
        DIAMOND,
        ANY;
    }
}
