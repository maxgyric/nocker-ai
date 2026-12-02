package com.theneru.knocker;

import java.util.Set;
import net.minecraft.item.AxeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SwordItem;
import net.minecraft.item.TridentItem;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.component.DataComponentTypes;

public class KnockerGiftUtils {
    private static final Set<Item> FAVORITE_FOOD = Set.of(
        Items.BREAD, Items.CAKE, Items.COOKIE, Items.PUMPKIN_PIE, Items.SWEET_BERRIES, Items.HONEY_BOTTLE
    );
    private static final Set<Item> HATED_FOOD = Set.of(
        Items.ROTTEN_FLESH,
        Items.SPIDER_EYE,
        Items.POISONOUS_POTATO,
        Items.PUFFERFISH,
        Items.COD,
        Items.SALMON,
        Items.TROPICAL_FISH,
        Items.COOKED_COD,
        Items.COOKED_SALMON,
        Items.SUSPICIOUS_STEW,
        Items.CHORUS_FRUIT
    );
    private static final Set<Item> FAVORITE_VALUABLE = Set.of(
        Items.DIAMOND, Items.NETHERITE_INGOT, Items.OXEYE_DAISY, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD
    );
    private static final Set<Item> VALUABLE = Set.of(
        Items.DIAMOND,
        Items.EMERALD,
        Items.GOLD_INGOT,
        Items.NETHERITE_INGOT,
        Items.IRON_INGOT,
        Items.AMETHYST_SHARD,
        Items.LAPIS_LAZULI,
        Items.GOLDEN_APPLE,
        Items.ENCHANTED_GOLDEN_APPLE,
        Items.NAME_TAG,
        Items.TOTEM_OF_UNDYING,
        Items.ECHO_SHARD,
        Items.HEART_OF_THE_SEA
    );

    public static KnockerGiftUtils.Kind classify(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) {
            Item item = stack.getItem();
            if (item instanceof SwordItem || item instanceof AxeItem || item instanceof TridentItem) {
                return KnockerGiftUtils.Kind.WEAPON;
            } else if (HATED_FOOD.contains(item)) {
                return KnockerGiftUtils.Kind.HATED_FOOD;
            } else if (FAVORITE_FOOD.contains(item)) {
                return KnockerGiftUtils.Kind.FAVORITE_FOOD;
            } else if (VALUABLE.contains(item)) {
                return KnockerGiftUtils.Kind.VALUABLE;
            } else if (stack.isIn(ItemTags.FLOWERS)) {
                return KnockerGiftUtils.Kind.FLOWER;
            } else {
                return stack.contains(DataComponentTypes.FOOD) ? KnockerGiftUtils.Kind.FOOD : KnockerGiftUtils.Kind.JUNK;
            }
        } else {
            return KnockerGiftUtils.Kind.JUNK;
        }
    }

    public static boolean isGift(ItemStack stack) {
        return classify(stack) != KnockerGiftUtils.Kind.JUNK;
    }

    public static boolean isFavoriteGift(ItemStack stack) {
        return FAVORITE_VALUABLE.contains(stack.getItem()) || FAVORITE_FOOD.contains(stack.getItem());
    }

    public static int getGiftPoints(ItemStack stack) {
        return switch (classify(stack)) {
            case HATED_FOOD -> -3;
            case WEAPON -> isFavoriteGift(stack) ? 6 : 4;
            default -> isFavoriteGift(stack) ? 5 : 2;
            case JUNK -> 0;
        };
    }

    public static enum Kind {
        FAVORITE_FOOD,
        FOOD,
        HATED_FOOD,
        WEAPON,
        FLOWER,
        VALUABLE,
        JUNK;
    }
}
