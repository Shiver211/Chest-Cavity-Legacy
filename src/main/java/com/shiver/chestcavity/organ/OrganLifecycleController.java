package com.shiver.chestcavity.organ;

import com.shiver.chestcavity.capability.ChestCavityData;
import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.chest.organs.OrganData;
import com.shiver.chestcavity.chest.types.ChestCavityType;
import com.shiver.chestcavity.crt.CrTChestCavityEvents;
import com.shiver.chestcavity.network.ChestCavityNetwork;
import com.shiver.chestcavity.registry.CCEnchantments;
import com.shiver.chestcavity.registry.CCItems;
import com.shiver.chestcavity.registry.CCOrganScores;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 负责器官装备、胸腔开启、复制和死亡重置等生命周期逻辑。
 */
public final class OrganLifecycleController {

    private OrganLifecycleController() {
    }

    /**
     * 设置槽位中的器官，并发布装备变更事件和分数同步。
     *
     * @param chestCavity 要修改的胸腔数据。
     * @param slot 槽位索引。
     * @param stack 要放入的器官物品。
     */
    public static void setOrganAndRecalculate(IChestCavity chestCavity, int slot, ItemStack stack) {
        ItemStack oldStack = chestCavity.getOrgan(slot);
        ItemStack oldCopy = oldStack.isEmpty() ? ItemStack.EMPTY : oldStack.copy();
        ItemStack newCopy = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        chestCavity.setOrgan(slot, stack);
        publishOrganChange(chestCavity, slot, oldCopy, newCopy);
        applyAndSyncScoreChanges(chestCavity);
    }

    /**
     * 打开胸腔，并用默认布局填充槽位。
     *
     * @param chestCavity 要打开的胸腔数据。
     */
    public static void openChestCavity(IChestCavity chestCavity) {
        if (!chestCavity.isOpened()) {
            ChestCavityType type = OrganTypeResolver.getAssignedType(chestCavity);
            if (type == null) {
                return;
            }
            for (int i = 0; i < chestCavity.getSlotCount() && i < type.getDefaultChestCavity().size(); i++) {
                ItemStack stack = type.getDefaultChestCavity().getStack(i);
                chestCavity.setOrganRaw(i, stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
            }
            chestCavity.setOpened(true);
            chestCavity.clearProjectileQueue();
            OrganTickController.disconnectCrystal(chestCavity);
            setOrganCompatibility(chestCavity);
            ChestCavityHelper.recalculateOrganScores(chestCavity);
            boolean synced = applyAndSyncScoreChangesInternal(chestCavity);
            EntityLivingBase owner = chestCavity.getOwner();
            if (!synced && owner != null && !owner.world.isRemote) {
                ChestCavityNetwork.sendChestCavitySync(owner);
            }
        }
    }

    /**
     * 把一个实体的胸腔状态复制到另一个实体。
     *
     * @param original 源实体。
     * @param replacement 目标实体。
     * @param wasDeath 是否由于死亡导致复制。
     */
    public static void copy(EntityLivingBase original, EntityLivingBase replacement, boolean wasDeath) {
        IChestCavity oldCavity = ChestCavityHelper.getOrNull(original);
        IChestCavity newCavity = ChestCavityHelper.getOrNull(replacement);
        if (oldCavity != null && newCavity != null) {
            newCavity.copyFrom(oldCavity);
            newCavity.setOwner(replacement);
            if (wasDeath && replacement instanceof EntityPlayer) {
                resetPlayerChestCavityAfterDeath(oldCavity, newCavity);
            }
        }
    }

    /**
     * 销毁所有带有指定分数标签的器官。
     *
     * @param chestCavity 要处理的胸腔数据。
     * @param scoreId 分数标识。
     */
    public static void destroyOrgansWithScore(IChestCavity chestCavity, String scoreId) {
        if (chestCavity == null || scoreId == null) {
            return;
        }
        ChestCavityType type = ChestCavityHelper.getChestCavityType(chestCavity);
        boolean changed = false;
        for (int slot = 0; slot < chestCavity.getSlotCount(); slot++) {
            ItemStack stack = chestCavity.getOrgan(slot);
            OrganData data = OrganDataResolver.resolve(type, stack);
            if (data != null && data.getOrganScores().containsKey(scoreId)) {
                chestCavity.setOrganRaw(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            ChestCavityHelper.recalculateOrganScores(chestCavity);
            applyAndSyncScoreChanges(chestCavity);
        }
    }

    /**
     * 判断一个胸腔当前是否允许被打开。
     *
     * @param chestCavity 要检查的胸腔数据。
     * @return `true` 表示允许打开。
     */
    public static boolean isOpenable(IChestCavity chestCavity) {
        if (chestCavity == null) {
            return false;
        }
        if (OrganTypeResolver.getAssignedType(chestCavity) == null) {
            return false;
        }

        EntityLivingBase owner = chestCavity.getOwner();
        if (owner == null || !owner.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST).isEmpty()) {
            return false;
        }

        ChestCavityHelper.recalculateOrganScores(chestCavity);
        boolean weakEnough = owner.getHealth() <= com.shiver.chestcavity.config.CCConfig.CHEST_OPENER_ABSOLUTE_HEALTH_THRESHOLD
                || owner.getHealth() <= owner.getMaxHealth() * com.shiver.chestcavity.config.CCConfig.CHEST_OPENER_FRACTIONAL_HEALTH_THRESHOLD;
        boolean easyAccess = chestCavity.getOrganScore(CCOrganScores.EASE_OF_ACCESS) > 0.0F;
        return weakEnough || easyAccess;
    }

    /**
     * 应用器官分数变更，并在服务端同步到客户端。
     *
     * @param chestCavity 要处理的胸腔数据。
     */
    public static void applyAndSyncScoreChanges(IChestCavity chestCavity) {
        applyAndSyncScoreChangesInternal(chestCavity);
    }

    /**
     * 应用属性修正并按需同步分数变更，返回本次是否已发送同步包（避免调用方重复发包）。
     */
    public static boolean applyAndSyncScoreChangesAndReport(IChestCavity chestCavity) {
        return applyAndSyncScoreChangesInternal(chestCavity);
    }

    private static boolean applyAndSyncScoreChangesInternal(IChestCavity chestCavity) {
        EntityLivingBase owner = chestCavity.getOwner();
        if (owner == null) {
            return false;
        }

        if (!owner.world.isRemote) {
            OrganAttributeController.apply(owner, chestCavity);
        }

        if (ChestCavityHelper.hasScoreChanges(chestCavity)) {
            chestCavity.copyCurrentScoresToOld();
            if (!owner.world.isRemote) {
                ChestCavityNetwork.sendChestCavitySync(owner);
                return true;
            }
        }
        return false;
    }

    /**
     * 为胸腔中的真实器官写入或调整兼容性标签。
     *
     * @param chestCavity 要处理的胸腔数据。
     */
    private static void setOrganCompatibility(IChestCavity chestCavity) {
        EntityLivingBase owner = chestCavity.getOwner();
        if (owner == null) {
            return;
        }

        ChestCavityType type = ChestCavityHelper.getChestCavityType(chestCavity);
        for (int i = 0; i < chestCavity.getSlotCount(); i++) {
            ItemStack stack = chestCavity.getOrgan(i);
            OrganData data = OrganDataResolver.resolve(type, stack);
            if (data != null && !data.isPseudoOrgan()) {
                OrganCompatibility.setTag(chestCavity, stack, owner);
            }
        }

        if (type.isPlayerChestCavity()) {
            return;
        }

        java.util.Random random = owner.getRNG();
        int universalOrgans = 0;
        if (type.isBossChestCavity()) {
            universalOrgans = 3 + random.nextInt(2) + random.nextInt(2);
        } else if (random.nextFloat() < com.shiver.chestcavity.config.CCConfig.UNIVERSAL_DONOR_RATE) {
            universalOrgans = 1 + random.nextInt(3) + random.nextInt(3);
        }

        while (universalOrgans > 0) {
            ItemStack stack = chestCavity.getOrgan(random.nextInt(chestCavity.getSlotCount()));
            OrganData data = OrganDataResolver.resolve(type, stack);
            if (data != null && !data.isPseudoOrgan()) {
                OrganCompatibility.removeTag(stack);
            }
            universalOrgans--;
        }
    }

    /**
     * 在玩家死亡后重建胸腔内容，并保留符合条件的器官。
     *
     * @param oldCavity 死亡前胸腔数据。
     * @param newCavity 新玩家实体上的胸腔数据。
     */
    private static void resetPlayerChestCavityAfterDeath(IChestCavity oldCavity, IChestCavity newCavity) {
        EntityLivingBase owner = newCavity.getOwner() != null ? newCavity.getOwner() : oldCavity.getOwner();
        boolean keepInventory = owner != null && owner.world != null && owner.world.getGameRules().getBoolean("keepInventory");
        if (com.shiver.chestcavity.config.CCConfig.KEEP_CHEST_CAVITY || keepInventory) {
            ChestCavityHelper.recalculateOrganScores(newCavity);
            insertWelfareOrgans(newCavity, true);
            ChestCavityHelper.recalculateOrganScores(newCavity);
            applyAndSyncScoreChanges(newCavity);
            return;
        }

        Map<Integer, ItemStack> preserved = new LinkedHashMap<Integer, ItemStack>();
        if (oldCavity.isOpened()) {
            for (int slot = 0; slot < oldCavity.getSlotCount(); slot++) {
                ItemStack stack = oldCavity.getOrgan(slot);
                if (!stack.isEmpty() && EnchantmentHelper.getEnchantmentLevel(CCEnchantments.O_NEGATIVE, stack) >= 2) {
                    preserved.put(slot, stack.copy());
                }
            }
        }

        UUID compatId = owner != null ? owner.getUniqueID() : oldCavity.getCompatibilityId();
        if (compatId != null) {
            newCavity.setCompatibilityId(compatId);
        }
        if (newCavity.isOpened()) {
            ChestCavityType type = ChestCavityHelper.getChestCavityType(newCavity);
            for (int slot = 0; slot < newCavity.getSlotCount(); slot++) {
                ItemStack stack = slot < type.getDefaultChestCavity().size()
                        ? type.getDefaultChestCavity().getStack(slot)
                        : ItemStack.EMPTY;
                newCavity.setOrganRaw(slot, stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
            }
            setOrganCompatibility(newCavity);
            for (Map.Entry<Integer, ItemStack> entry : preserved.entrySet()) {
                if (entry.getKey() >= 0 && entry.getKey() < newCavity.getSlotCount()) {
                    newCavity.setOrganRaw(entry.getKey(), entry.getValue());
                }
            }
        }
        ChestCavityHelper.recalculateOrganScores(newCavity);
        insertWelfareOrgans(newCavity, true);
        ChestCavityHelper.recalculateOrganScores(newCavity);
        applyAndSyncScoreChanges(newCavity);
    }

    /**
     * 检查并为缺失核心生命维持器官的胸腔补充福利救济器官。
     *
     * @param chestCavity 要处理的胸腔数据。
     */
    public static void insertWelfareOrgans(IChestCavity chestCavity) {
        insertWelfareOrgans(chestCavity, false);
    }

    /**
     * 检查并为缺失核心生命维持器官的胸腔补充福利救济器官。
     *
     * @param chestCavity 要处理的胸腔数据。
     * @param deferDrops 是否将满仓被挤出的器官延迟至重生完成事件返还。
     */
    public static void insertWelfareOrgans(IChestCavity chestCavity, boolean deferDrops) {
        if (chestCavity == null || !chestCavity.isOpened()) {
            return;
        }
        // urgently essential organs are: heart, spine, lung, and just a touch of strength
        if (chestCavity.getOrganScore(CCOrganScores.HEALTH) <= 0.0F) {
            forcefullyAddOrgan(chestCavity, new ItemStack(CCItems.ROTTEN_HEART), 4, deferDrops);
        }
        if (chestCavity.getOrganScore(CCOrganScores.BREATH_RECOVERY) <= 0.0F) {
            forcefullyAddOrgan(chestCavity, new ItemStack(CCItems.ROTTEN_LUNG), 3, deferDrops);
        }
        if (chestCavity.getOrganScore(CCOrganScores.NERVES) <= 0.0F) {
            forcefullyAddOrgan(chestCavity, new ItemStack(CCItems.ROTTEN_SPINE), 13, deferDrops);
        }
        if (chestCavity.getOrganScore(CCOrganScores.STRENGTH) <= 0.0F) {
            forcefullyAddOrgan(chestCavity, new ItemStack(Items.ROTTEN_FLESH, 16), 0, deferDrops);
        }
    }

    /**
     * 强行将器官加入胸腔，若胸腔已满则替换推荐槽位中的物品并妥善处理被挤出的旧物品。
     *
     * @param chestCavity 目标胸腔数据。
     * @param stack 要放入的器官物品。
     * @param preferredSlot 优先放置或替换的推荐槽位。
     */
    public static void forcefullyAddOrgan(IChestCavity chestCavity, ItemStack stack, int preferredSlot) {
        forcefullyAddOrgan(chestCavity, stack, preferredSlot, false);
    }

    /**
     * 强行将器官加入胸腔，跳过禁用槽位并优先避免替换保留器官；若胸腔已满则妥善返还或延迟返还被挤出的旧物品。
     *
     * @param chestCavity 目标胸腔数据。
     * @param stack 要放入的器官物品。
     * @param preferredSlot 优先放置或替换的推荐槽位。
     * @param deferDrops 是否将掉落/返还延迟至玩家重生完成事件。
     */
    public static void forcefullyAddOrgan(IChestCavity chestCavity, ItemStack stack, int preferredSlot, boolean deferDrops) {
        if (chestCavity == null || stack == null || stack.isEmpty()) {
            return;
        }
        int slotCount = chestCavity.getSlotCount();
        if (slotCount <= 0) {
            return;
        }

        // 1. 若推荐槽位合法、未禁用且为空，直接放入推荐槽位
        if (preferredSlot >= 0 && preferredSlot < slotCount
                && !ChestCavityHelper.isSlotForbidden(chestCavity, preferredSlot)) {
            ItemStack inPreferred = chestCavity.getOrgan(preferredSlot);
            if (inPreferred.isEmpty()) {
                chestCavity.setOrgan(preferredSlot, stack.copy());
                return;
            }
        }

        // 2. 若未禁用槽位存在同类可堆叠物品，合并堆叠
        for (int i = 0; i < slotCount; i++) {
            if (ChestCavityHelper.isSlotForbidden(chestCavity, i)) {
                continue;
            }
            ItemStack existing = chestCavity.getOrgan(i);
            if (!existing.isEmpty() && existing.isItemEqual(stack) && ItemStack.areItemStackTagsEqual(existing, stack)) {
                int maxStack = Math.min(existing.getMaxStackSize(), 64);
                if (existing.getCount() + stack.getCount() <= maxStack) {
                    ItemStack merged = existing.copy();
                    merged.grow(stack.getCount());
                    chestCavity.setOrgan(i, merged);
                    return;
                }
            }
        }

        // 3. 寻找第一个未禁用的空槽位放入
        for (int i = 0; i < slotCount; i++) {
            if (!ChestCavityHelper.isSlotForbidden(chestCavity, i) && chestCavity.getOrgan(i).isEmpty()) {
                chestCavity.setOrgan(i, stack.copy());
                return;
            }
        }

        // 4. 胸腔已满，挑选未禁用的替换槽位，优先避免覆盖带 O 型阴性 II+ 的保留器官
        int targetSlot = findReplacementSlot(chestCavity, preferredSlot);
        if (targetSlot < 0) {
            return;
        }
        ItemStack oldStack = chestCavity.getOrgan(targetSlot);
        ItemStack oldCopy = oldStack.isEmpty() ? ItemStack.EMPTY : oldStack.copy();
        chestCavity.setOrgan(targetSlot, stack.copy());

        if (!oldCopy.isEmpty()) {
            EntityLivingBase owner = chestCavity.getOwner();
            if (deferDrops && owner instanceof EntityPlayer && chestCavity instanceof ChestCavityData) {
                ((ChestCavityData) chestCavity).addPendingRespawnReturn(oldCopy);
                return;
            }
            returnDisplacedOrgan(owner, oldCopy);
        }
    }

    /**
     * 在玩家重生后将克隆阶段暂存的被挤出器官返还到玩家背包或安全掉落于重生点。
     *
     * @param player 已完成重生的玩家。
     */
    public static void deliverPendingRespawnReturns(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        IChestCavity chestCavity = ChestCavityHelper.getOrNull(player);
        if (!(chestCavity instanceof ChestCavityData)) {
            return;
        }
        ChestCavityData data = (ChestCavityData) chestCavity;
        if (!data.hasPendingRespawnReturns()) {
            return;
        }
        for (ItemStack stack : data.drainPendingRespawnReturns()) {
            returnDisplacedOrgan(player, stack);
        }
    }

    private static int findReplacementSlot(IChestCavity chestCavity, int preferredSlot) {
        int slotCount = chestCavity.getSlotCount();
        if (preferredSlot >= 0 && preferredSlot < slotCount
                && !ChestCavityHelper.isSlotForbidden(chestCavity, preferredSlot)
                && !isPreservedOrgan(chestCavity.getOrgan(preferredSlot))) {
            return preferredSlot;
        }
        int fallbackNonForbidden = -1;
        if (preferredSlot >= 0 && preferredSlot < slotCount
                && !ChestCavityHelper.isSlotForbidden(chestCavity, preferredSlot)) {
            fallbackNonForbidden = preferredSlot;
        }
        for (int i = 0; i < slotCount; i++) {
            if (ChestCavityHelper.isSlotForbidden(chestCavity, i)) {
                continue;
            }
            if (fallbackNonForbidden < 0) {
                fallbackNonForbidden = i;
            }
            if (!isPreservedOrgan(chestCavity.getOrgan(i))) {
                return i;
            }
        }
        return fallbackNonForbidden;
    }

    private static boolean isPreservedOrgan(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && EnchantmentHelper.getEnchantmentLevel(CCEnchantments.O_NEGATIVE, stack) >= 2;
    }

    private static void returnDisplacedOrgan(EntityLivingBase owner, ItemStack oldStack) {
        if (owner == null || owner.world == null || owner.world.isRemote || oldStack == null || oldStack.isEmpty()) {
            return;
        }
        boolean keepInventory = owner.world.getGameRules().getBoolean("keepInventory");
        if ((keepInventory || isPreservedOrgan(oldStack)) && owner instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) owner;
            if (!player.inventory.addItemStackToInventory(oldStack)) {
                owner.entityDropItem(oldStack, 0.0F);
            }
        } else {
            owner.entityDropItem(oldStack, 0.0F);
        }
    }

    /**
     * 向 CraftTweaker 事件系统发布器官装备或卸下事件。
     *
     * @param chestCavity 要处理的胸腔数据。
     * @param slot 变更槽位。
     * @param oldStack 旧器官。
     * @param newStack 新器官。
     */
    private static void publishOrganChange(IChestCavity chestCavity, int slot, ItemStack oldStack, ItemStack newStack) {
        EntityLivingBase owner = chestCavity.getOwner();
        if (owner == null || owner.world == null || owner.world.isRemote) {
            return;
        }
        ChestCavityType type = ChestCavityHelper.getChestCavityType(chestCavity);
        if (oldStack != null && !oldStack.isEmpty()) {
            OrganData oldData = OrganDataResolver.resolve(type, oldStack);
            CrTChestCavityEvents.publishOrganUnequipped(owner, slot, oldStack, oldData != null && oldData.isPseudoOrgan());
        }
        if (newStack != null && !newStack.isEmpty()) {
            OrganData newData = OrganDataResolver.resolve(type, newStack);
            CrTChestCavityEvents.publishOrganEquipped(owner, slot, newStack, newData != null && newData.isPseudoOrgan());
        }
    }
}
