package com.shiver.chestcavity.item;

import com.shiver.chestcavity.capability.ChestCavityData;
import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.config.CCConfig;
import com.shiver.chestcavity.data.DataLoaders;
import com.shiver.chestcavity.organ.OrganCombatController;
import com.shiver.chestcavity.ui.ChestCavityUiBridge;
import javax.annotation.Nullable;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

/**
 * 用于打开自己或目标实体胸腔界面的工具物品。
 */
public class ChestOpener extends Item {

    /**
     * 创建胸腔开启器，并限制为不可堆叠。
     */
    public ChestOpener() {
        setMaxStackSize(1);
    }

    /**
     * 右键时优先尝试打开玩家自己的胸腔。
     *
     * @param worldIn 当前世界。
     * @param playerIn 使用物品的玩家。
     * @param handIn 使用的手。
     * @return 物品使用结果。
     */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World worldIn, EntityPlayer playerIn, EnumHand handIn) {
        ItemStack stack = playerIn.getHeldItem(handIn);

        if (openChestCavity(playerIn, playerIn, false)) {
            return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
        }

        if (!worldIn.isRemote) {
            playerIn.sendStatusMessage(new TextComponentTranslation("message.chestcavity.chest_opener_unavailable"), true);
        }
        return new ActionResult<ItemStack>(EnumActionResult.PASS, stack);
    }

    /**
     * 尝试打开目标实体胸腔，并在成功时附带击退效果。
     *
     * @param player 使用开启器的玩家。
     * @param target 目标实体。
     * @return `true` 表示成功打开或已在客户端提前确认。
     */
    public boolean openChestCavity(EntityPlayer player, EntityLivingBase target) {
        return openChestCavity(player, target, true);
    }

    /**
     * 尝试打开目标胸腔，并可选择是否附带击退效果。
     *
     * @param player 使用开启器的玩家。
     * @param target 目标实体。
     * @param shouldKnockback 是否在成功打开后施加击退。
     * @return `true` 表示成功打开或已在客户端提前确认。
     */
    public boolean openChestCavity(EntityPlayer player, @Nullable EntityLivingBase target, boolean shouldKnockback) {
        if (!canOpen(player, target)) {
            return false;
        }

        if (target.world.isRemote) {
            return true;
        }

        IChestCavity chestCavity = ChestCavityHelper.getOrNull(target);
        if (chestCavity == null) {
            return false;
        }

        if (chestCavity instanceof ChestCavityData) {
            if (((ChestCavityData) chestCavity).needsScoreRecalculation(DataLoaders.getDataVersion())) {
                ChestCavityHelper.recalculateOrganScores(chestCavity);
            }
        } else {
            ChestCavityHelper.recalculateOrganScores(chestCavity);
        }

        if (chestCavity.getOrganScore(com.shiver.chestcavity.registry.CCOrganScores.EASE_OF_ACCESS) <= 0.0F) {
            float openerDamage = calculateOpenerDamage(target.getHealth(), CCConfig.CHEST_OPENER_DAMAGE, CCConfig.CHEST_OPENER_LETHAL);
            boolean selfCreative = target == player && player.capabilities.disableDamage;
            if (openerDamage > 0.0F && !selfCreative) {
                DamageSource damageSource = shouldKnockback && target != player
                        ? DamageSource.causePlayerDamage(player)
                        : DamageSource.GENERIC;
                if (!CCConfig.CHEST_OPENER_LETHAL) {
                    float maxAllowed = Math.max(0.0F, target.getHealth() - 1.0F);
                    float predicted = OrganCombatController.applyDefense(chestCavity, damageSource, openerDamage);
                    if (predicted > maxAllowed && predicted > 0.0F) {
                        openerDamage = openerDamage * (maxAllowed / predicted);
                    }
                }
                if (openerDamage > 0.0F) {
                    if (!target.attackEntityFrom(damageSource, openerDamage)) {
                        return false;
                    }
                } else {
                    target.world.playSound(null, target.posX, target.posY, target.posZ,
                            SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.PLAYERS, 0.75F, 1.0F);
                }
            } else {
                target.world.playSound(null, target.posX, target.posY, target.posZ,
                        SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.PLAYERS, 0.75F, 1.0F);
            }
        } else {
            target.world.playSound(null, target.posX, target.posY, target.posZ,
                    SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.PLAYERS, 0.75F, 1.0F);
        }

        if (!target.isEntityAlive()) {
            return true;
        }

        ChestCavityHelper.openChestCavity(chestCavity);
        if (player instanceof EntityPlayerMP) {
            ChestCavityUiBridge.open((EntityPlayerMP) player, target);
        }

        player.getCooldownTracker().setCooldown(this, 2);
        if (shouldKnockback && target != player) {
            target.knockBack(player, 0.2F, player.posX - target.posX, player.posZ - target.posZ);
        }
        return true;
    }

    /**
     * 判断当前玩家是否满足打开目标胸腔的全部条件。
     *
     * @param player 使用开启器的玩家。
     * @param target 目标实体。
     * @return `true` 表示允许打开。
     */
    private boolean canOpen(EntityPlayer player, @Nullable EntityLivingBase target) {
        if (!(player != null
                && target != null
                && target.isEntityAlive()
                && player.getDistanceSq(target) <= ChestCavityUiBridge.MAX_INTERACT_DISTANCE_SQ
                && target.getItemStackFromSlot(EntityEquipmentSlot.CHEST).isEmpty())) {
            return false;
        }

        if (target instanceof EntityPlayer && target != player) {
            if (!CCConfig.CAN_OPEN_OTHER_PLAYERS || !player.canAttackPlayer((EntityPlayer) target)) {
                return false;
            }
        }

        IChestCavity chestCavity = ChestCavityHelper.getOrNull(target);
        if (!ChestCavityHelper.hasAssignedChestCavityType(chestCavity)) {
            return false;
        }
        return target == player || ChestCavityHelper.isOpenable(chestCavity);
    }

    /**
     * 计算开胸时应对目标造成的伤害。
     *
     * @param targetHealth 目标当前生命值。
     * @param configuredDamage 配置的开胸伤害。
     * @param isLethal 是否允许开胸致死。
     * @return 实际应造成的伤害值。
     */
    public static float calculateOpenerDamage(float targetHealth, float configuredDamage, boolean isLethal) {
        if (configuredDamage <= 0.0F) {
            return 0.0F;
        }
        if (isLethal) {
            return configuredDamage;
        }
        return Math.min(configuredDamage, Math.max(0.0F, targetHealth - 1.0F));
    }
}
