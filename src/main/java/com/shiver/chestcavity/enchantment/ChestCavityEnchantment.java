package com.shiver.chestcavity.enchantment;

import com.shiver.chestcavity.chest.organs.OrganData;
import com.shiver.chestcavity.chest.organs.OrganManager;
import com.shiver.chestcavity.registry.CCEnchantments;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;

/**
 * 胸腔模组使用的基础附魔实现，可按构造参数配置等级与限制。
 */
public class ChestCavityEnchantment extends Enchantment {

    private final int minEnchantability;
    private final int minEnchantabilityStep;
    private final int maxEnchantability;
    private final int maxEnchantabilitySpan;
    private final boolean linearRange;
    private final int maxLevel;
    private final boolean treasure;
    private final boolean curse;
    private final boolean allowedOnBooks;
    private final boolean organOnly;

    /**
     * 创建一个允许附魔书出现的胸腔附魔。
     */
    public ChestCavityEnchantment(Rarity rarity, EnumEnchantmentType type, EntityEquipmentSlot[] slots, int minEnchantability, int maxEnchantability, int maxLevel, boolean treasure, boolean curse) {
        this(rarity, type, slots, minEnchantability, maxEnchantability, maxLevel, treasure, curse, true);
    }

    /**
     * 创建一个胸腔附魔，并完整指定其全部限制属性。
     */
    public ChestCavityEnchantment(Rarity rarity, EnumEnchantmentType type, EntityEquipmentSlot[] slots, int minEnchantability, int maxEnchantability, int maxLevel, boolean treasure, boolean curse, boolean allowedOnBooks) {
        this(rarity, type, slots, minEnchantability, minEnchantability, maxEnchantability, 0, false, maxLevel, treasure, curse, allowedOnBooks, false);
    }

    /**
     * 创建一个支持自定义线性附魔能力公式和器官专属限制的胸腔附魔。
     */
    public ChestCavityEnchantment(Rarity rarity, EnumEnchantmentType type, EntityEquipmentSlot[] slots,
                                  int minBase, int minStep, int maxSpan, int maxLevel,
                                  boolean treasure, boolean curse, boolean allowedOnBooks, boolean organOnly) {
        this(rarity, type, slots, minBase, minStep, 0, maxSpan, true, maxLevel, treasure, curse, allowedOnBooks, organOnly);
    }

    private ChestCavityEnchantment(Rarity rarity, EnumEnchantmentType type, EntityEquipmentSlot[] slots,
                                   int minEnchantability, int minEnchantabilityStep,
                                   int maxEnchantability, int maxEnchantabilitySpan, boolean linearRange,
                                   int maxLevel, boolean treasure, boolean curse, boolean allowedOnBooks, boolean organOnly) {
        super(rarity, type, slots);
        this.minEnchantability = minEnchantability;
        this.minEnchantabilityStep = minEnchantabilityStep;
        this.maxEnchantability = maxEnchantability;
        this.maxEnchantabilitySpan = maxEnchantabilitySpan;
        this.linearRange = linearRange;
        this.maxLevel = maxLevel;
        this.treasure = treasure;
        this.curse = curse;
        this.allowedOnBooks = allowedOnBooks;
        this.organOnly = organOnly;
    }

    /**
     * 返回指定等级对应的最小附魔能力需求。
     *
     * @param enchantmentLevel 附魔等级。
     * @return 最小附魔能力。
     */
    @Override
    public int getMinEnchantability(int enchantmentLevel) {
        if (linearRange) {
            return minEnchantability + (enchantmentLevel - 1) * minEnchantabilityStep;
        }
        return minEnchantability * enchantmentLevel;
    }

    /**
     * 返回指定等级对应的最大附魔能力需求。
     *
     * @param enchantmentLevel 附魔等级。
     * @return 最大附魔能力。
     */
    @Override
    public int getMaxEnchantability(int enchantmentLevel) {
        if (linearRange) {
            return getMinEnchantability(enchantmentLevel) + maxEnchantabilitySpan;
        }
        return maxEnchantability * enchantmentLevel;
    }

    @Override
    public boolean canApply(ItemStack stack) {
        if (organOnly) {
            return isTrueOrganStack(stack);
        }
        return super.canApply(stack);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack) {
        if (organOnly) {
            return !treasure && isTrueOrganStack(stack);
        }
        return super.canApplyAtEnchantingTable(stack);
    }

    private static boolean isTrueOrganStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        OrganData nbtData = OrganData.fromStack(stack);
        if (nbtData != null) {
            return !nbtData.isPseudoOrgan();
        }
        return OrganManager.isTrueOrgan(stack);
    }

    /**
     * 返回该附魔允许的最大等级。
     *
     * @return 最大等级。
     */
    @Override
    public int getMaxLevel() {
        return maxLevel;
    }

    /**
     * 判断该附魔是否属于宝藏附魔。
     *
     * @return `true` 表示为宝藏附魔。
     */
    @Override
    public boolean isTreasureEnchantment() {
        return treasure;
    }

    /**
     * 判断该附魔是否属于诅咒。
     *
     * @return `true` 表示为诅咒附魔。
     */
    @Override
    public boolean isCurse() {
        return curse;
    }

    /**
     * 判断该附魔是否允许出现在附魔书上。
     *
     * @return `true` 表示允许出现在附魔书上。
     */
    @Override
    public boolean isAllowedOnBooks() {
        return allowedOnBooks;
    }

    /**
     * 判断该附魔能否与另一附魔同时存在。
     *
     * @param enchantment 另一附魔。
     * @return `true` 表示二者可共存。
     */
    @Override
    public boolean canApplyTogether(Enchantment enchantment) {
        if (!super.canApplyTogether(enchantment)) {
            return false;
        }
        if (this == CCEnchantments.SURGICAL) {
            return enchantment != CCEnchantments.TOMOPHOBIA;
        }
        if (this == CCEnchantments.TOMOPHOBIA) {
            return enchantment != CCEnchantments.SURGICAL && enchantment != CCEnchantments.MALPRACTICE;
        }
        if (this == CCEnchantments.MALPRACTICE) {
            return enchantment != CCEnchantments.TOMOPHOBIA;
        }
        return true;
    }
}
