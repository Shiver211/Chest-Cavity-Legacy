package com.shiver.chestcavity.chest.types;

import com.shiver.chestcavity.capability.ChestCavityData;
import com.shiver.chestcavity.chest.ChestCavityInventory;
import com.shiver.chestcavity.chest.organs.OrganData;
import com.shiver.chestcavity.chest.organs.OrganManager;
import com.shiver.chestcavity.organ.OrganDataResolver;
import com.shiver.chestcavity.registry.CCOrganScores;
import net.minecraft.block.Block;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemDoor;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 可通过数据文件动态组装的胸腔类型实现。
 */
public class GeneratedChestCavityType implements ChestCavityType {

    private static final Map<Integer, OrganData> DOOR_ORGAN_CACHE = new ConcurrentHashMap<>();

    private int columns = 9;
    private int rows = 3;
    private ChestCavityInventory defaultChestCavity = new ChestCavityInventory();
    private final Map<String, Float> baseOrganScores = new LinkedHashMap<>();
    private final List<ExceptionalOrgan> exceptionalOrgans = new ArrayList<>();
    private final List<Integer> forbiddenSlots = new ArrayList<>();
    private final BitSet forbiddenSlotBits = new BitSet();
    private Map<String, Float> defaultOrganScores;
    private List<ItemStack> droppableOrgans;
    private float dropRateMultiplier = 1.0F;
    private boolean bossChestCavity;
    private boolean playerChestCavity;

    /**
     * 返回该胸腔类型界面网格的列数（宽度）。
     *
     * @return 列数。
     */
    @Override
    public int getColumns() {
        return columns;
    }

    /**
     * 返回该胸腔类型界面网格的行数（高度）。
     *
     * @return 行数。
     */
    @Override
    public int getRows() {
        return rows;
    }

    /**
     * 返回该胸腔类型的总槽位数。
     *
     * @return 槽位总数。
     */
    @Override
    public int getSlotCount() {
        return columns * rows;
    }

    /**
     * 设置该胸腔类型的尺寸（列数与行数）。
     *
     * @param columns 网格列数（必须大于 0）。
     * @param rows 网格行数（必须大于 0）。
     */
    public void setDimensions(int columns, int rows) {
        if (columns <= 0 || rows <= 0) {
            return;
        }
        this.columns = Math.min(columns, ChestCavityData.MAX_COLUMNS);
        this.rows = Math.min(rows, ChestCavityData.MAX_ROWS);
        int newSize = this.columns * this.rows;
        ChestCavityInventory newInventory = new ChestCavityInventory(newSize);
        if (defaultChestCavity != null) {
            for (int i = 0; i < Math.min(defaultChestCavity.size(), newSize); i++) {
                newInventory.setStack(i, defaultChestCavity.getStack(i));
            }
        }
        this.defaultChestCavity = newInventory;
        this.forbiddenSlots.removeIf(slot -> slot == null || slot < 0 || slot >= newSize);
        rebuildForbiddenSlotBits();
        clearDerivedCache();
    }

    /**
     * 按总槽位数设置尺寸（默认以 9 列排列，若槽位数小于 9 则自适应为单行）。
     *
     * @param slots 槽位总数。
     */
    public void setSize(int slots) {
        if (slots <= 0) {
            return;
        }
        int cols = Math.min(slots, 9);
        int r = (int) Math.ceil((double) slots / cols);
        setDimensions(cols, r);
    }

    /**
     * 返回该类型的默认器官分数字典，并在首次访问时构建缓存。
     *
     * @return 默认器官分数字典。
     */
    @Override
    public Map<String, Float> getDefaultOrganScores() {
        if (defaultOrganScores == null) {
            defaultOrganScores = new LinkedHashMap<>();
            loadBaseOrganScores(defaultOrganScores);
            addInventoryOrganScores(defaultOrganScores, defaultChestCavity);
        }
        return defaultOrganScores;
    }

    /**
     * 返回指定分数项的默认值。
     *
     * @param id 分数标识。
     * @return 默认分值。
     */
    @Override
    public float getDefaultOrganScore(String id) {
        Float score = getDefaultOrganScores().get(id);
        return score == null ? 0.0F : score;
    }

    /**
     * 返回默认胸腔布局。
     *
     * @return 默认胸腔物品栏。
     */
    @Override
    public ChestCavityInventory getDefaultChestCavity() {
        return defaultChestCavity;
    }

    /**
     * 设置默认胸腔布局，并清理派生缓存。
     *
     * @param defaultChestCavity 新的默认胸腔布局。
     */
    public void setDefaultChestCavity(ChestCavityInventory defaultChestCavity) {
        int targetSize = getSlotCount();
        ChestCavityInventory aligned = new ChestCavityInventory(targetSize);
        if (defaultChestCavity != null) {
            int limit = Math.min(defaultChestCavity.size(), targetSize);
            for (int i = 0; i < limit; i++) {
                if (!isSlotForbidden(i)) {
                    aligned.setStack(i, defaultChestCavity.getStack(i));
                }
            }
        }
        this.defaultChestCavity = aligned;
        clearDerivedCache();
    }

    /**
     * 返回基础器官分数字典的只读视图。
     *
     * @return 基础器官分数字典。
     */
    public Map<String, Float> getBaseOrganScores() {
        return Collections.unmodifiableMap(baseOrganScores);
    }

    /**
     * 添加或覆盖一个基础器官分数。
     *
     * @param id 分数标识。
     * @param value 分数值。
     */
    public void addBaseOrganScore(String id, float value) {
        if (id != null) {
            baseOrganScores.put(id, value);
            clearDerivedCache();
        }
    }

    /**
     * 移除一个基础器官分数。
     *
     * @param id 分数标识。
     */
    public void removeBaseOrganScore(String id) {
        if (id != null) {
            baseOrganScores.remove(id);
            clearDerivedCache();
        }
    }

    /**
     * 用新的分数字典整体替换基础器官分数。
     *
     * @param scores 新的基础器官分数字典。
     */
    public void setBaseOrganScores(Map<String, Float> scores) {
        baseOrganScores.clear();
        if (scores != null) {
            baseOrganScores.putAll(scores);
        }
        clearDerivedCache();
    }

    /**
     * 设置默认胸腔中的某个槽位。
     *
     * @param index 槽位索引。
     * @param stack 要放入的物品。
     */
    public void setSlot(int index, ItemStack stack) {
        if (index < 0 || index >= defaultChestCavity.size()) {
            return;
        }
        ItemStack copy = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        if (!copy.isEmpty() && isSlotForbidden(index)) {
            return;
        }
        defaultChestCavity.setStack(index, copy);
        clearDerivedCache();
    }

    /**
     * 清空默认胸腔中的全部槽位。
     */
    public void clearSlots() {
        defaultChestCavity.clear();
        clearDerivedCache();
    }

    /**
     * 返回禁止使用的槽位列表。
     *
     * @return 禁用槽位列表。
     */
    public List<Integer> getForbiddenSlots() {
        return Collections.unmodifiableList(forbiddenSlots);
    }

    /**
     * 整体设置禁止使用的槽位列表。
     *
     * @param slots 新的禁用槽位列表。
     */
    public void setForbiddenSlots(List<Integer> slots) {
        forbiddenSlots.clear();
        forbiddenSlotBits.clear();
        int slotCount = getSlotCount();
        if (slots != null) {
            for (Integer slot : slots) {
                if (slot != null && slot >= 0 && slot < slotCount && !forbiddenSlotBits.get(slot)) {
                    forbiddenSlots.add(slot);
                    forbiddenSlotBits.set(slot);
                    clearForbiddenSlotDefault(slot);
                }
            }
        }
        clearDerivedCache();
    }

    /**
     * 添加一个禁止使用的槽位，并清理该槽位已有默认物品。
     *
     * @param slot 槽位索引。
     */
    public void addForbiddenSlot(int slot) {
        if (slot < 0 || slot >= getSlotCount()) {
            return;
        }
        if (!forbiddenSlotBits.get(slot)) {
            forbiddenSlots.add(slot);
            forbiddenSlotBits.set(slot);
            clearForbiddenSlotDefault(slot);
            clearDerivedCache();
        }
    }

    /**
     * 清理被标记为禁用槽位上的默认物品（子类如保底胸腔可按需覆写）。
     *
     * @param slot 被禁用的槽位索引。
     */
    protected void clearForbiddenSlotDefault(int slot) {
        if (defaultChestCavity != null && slot >= 0 && slot < defaultChestCavity.size()) {
            defaultChestCavity.setStack(slot, ItemStack.EMPTY);
        }
    }

    /**
     * 移除一个禁止使用的槽位。
     *
     * @param slot 槽位索引。
     */
    public void removeForbiddenSlot(int slot) {
        if (slot >= 0 && forbiddenSlotBits.get(slot)) {
            forbiddenSlotBits.clear(slot);
            forbiddenSlots.remove(Integer.valueOf(slot));
            clearDerivedCache();
        }
    }

    /**
     * 判断指定槽位是否被禁用（使用 BitSet 实现 O(1) 无装箱查询）。
     *
     * @param index 槽位索引。
     * @return `true` 表示该槽位不可用。
     */
    @Override
    public boolean isSlotForbidden(int index) {
        return index >= 0 && forbiddenSlotBits.get(index);
    }

    private void rebuildForbiddenSlotBits() {
        forbiddenSlotBits.clear();
        for (Integer slot : forbiddenSlots) {
            if (slot != null && slot >= 0) {
                forbiddenSlotBits.set(slot);
            }
        }
    }

    /**
     * 用默认布局填充目标胸腔物品栏。
     *
     * @param chestCavity 要填充的胸腔物品栏。
     */
    @Override
    public void fillChestCavityInventory(ChestCavityInventory chestCavity) {
        if (chestCavity == null) {
            return;
        }
        chestCavity.clear();
        for (int i = 0; i < chestCavity.size() && i < defaultChestCavity.size(); i++) {
            ItemStack stack = defaultChestCavity.getStack(i);
            chestCavity.setStack(i, stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        }
    }

    /**
     * 将基础器官分数写入目标字典。
     *
     * @param organScores 要写入的分数字典。
     */
    @Override
    public void loadBaseOrganScores(Map<String, Float> organScores) {
        organScores.clear();
        organScores.putAll(baseOrganScores);
    }

    /**
     * 尝试把普通物品识别为特殊器官数据。
     *
     * @param stack 要检查的物品堆。
     * @return 特殊器官数据，或注册表中的普通器官数据。
     */
    @Override
    public OrganData catchExceptionalOrgan(ItemStack stack) {
        for (int i = 0; i < exceptionalOrgans.size(); i++) {
            ExceptionalOrgan exceptionalOrgan = exceptionalOrgans.get(i);
            if (exceptionalOrgan.matches(stack)) {
                return exceptionalOrgan.cachedOrganData;
            }
        }
        if (isDoorOrTrapdoor(stack)) {
            int maxStack = Math.max(1, stack.getMaxStackSize());
            return DOOR_ORGAN_CACHE.computeIfAbsent(maxStack, size -> {
                OrganData data = new OrganData();
                Map<String, Float> scores = new LinkedHashMap<>();
                scores.put(CCOrganScores.EASE_OF_ACCESS, (float) size);
                data.setPseudoOrgan(true);
                data.setOrganScores(scores);
                return data;
            });
        }
        return null;
    }

    /**
     * 返回默认胸腔布局中可掉落的真实器官列表。
     *
     * @return 可掉落器官列表。
     */
    @Override
    public List<ItemStack> getDroppableOrgans() {
        if (droppableOrgans == null) {
            droppableOrgans = new LinkedList<>();
            for (int i = 0; i < defaultChestCavity.size(); i++) {
                ItemStack stack = defaultChestCavity.getStack(i);
                if (OrganManager.isTrueOrgan(stack)) {
                    droppableOrgans.add(stack.copy());
                }
            }
        }
        return Collections.unmodifiableList(droppableOrgans);
    }

    @Override
    public boolean isBossChestCavity() {
        return bossChestCavity;
    }

    public void setBossChestCavity(boolean bossChestCavity) {
        this.bossChestCavity = bossChestCavity;
    }

    @Override
    public boolean isPlayerChestCavity() {
        return playerChestCavity;
    }

    public void setPlayerChestCavity(boolean playerChestCavity) {
        this.playerChestCavity = playerChestCavity;
    }

    @Override
    public float getDropRateMultiplier() {
        return dropRateMultiplier;
    }

    public void setDropRateMultiplier(float dropRateMultiplier) {
        this.dropRateMultiplier = dropRateMultiplier;
    }

    /**
     * 清空根据默认布局推导出来的缓存数据。
     */
    public void clearDerivedCache() {
        defaultOrganScores = null;
        droppableOrgans = null;
    }

    /**
     * 返回特殊器官匹配规则的只读视图。
     *
     * @return 特殊器官规则列表。
     */
    public List<ExceptionalOrgan> getExceptionalOrgans() {
        return Collections.unmodifiableList(exceptionalOrgans);
    }

    /**
     * 整体设置特殊器官匹配规则。
     *
     * @param organs 特殊器官规则列表。
     */
    public void setExceptionalOrgans(List<ExceptionalOrgan> organs) {
        exceptionalOrgans.clear();
        if (organs != null) {
            exceptionalOrgans.addAll(organs);
        }
        clearDerivedCache();
    }

    /**
     * 添加一条特殊器官匹配规则。
     *
     * @param item 要匹配的具体物品，可为 `null`。
     * @param oreName 要匹配的矿辞名称，可为 `null`。
     * @param scores 匹配成功后附加的器官分数。
     */
    public void addExceptionalOrgan(Item item, String oreName, Map<String, Float> scores) {
        addExceptionalOrgan(item, OreDictionary.WILDCARD_VALUE, oreName, scores);
    }

    /**
     * 添加一条支持元数据的特殊器官匹配规则。
     *
     * @param item 要匹配的具体物品，可为 `null`。
     * @param metadata 匹配的元数据或通配符。
     * @param oreName 要匹配的矿辞名称，可为 `null`。
     * @param scores 匹配成功后附加的器官分数。
     */
    public void addExceptionalOrgan(Item item, int metadata, String oreName, Map<String, Float> scores) {
        exceptionalOrgans.removeIf(ex -> ex.item == item && ex.metadata == metadata
                && java.util.Objects.equals(ex.oreName, oreName));
        exceptionalOrgans.add(new ExceptionalOrgan(item, metadata, oreName, scores));
        clearDerivedCache();
    }

    /**
     * 清空全部特殊器官匹配规则。
     */
    public void clearExceptionalOrgans() {
        exceptionalOrgans.clear();
        clearDerivedCache();
    }

    /**
     * 将默认胸腔布局中的器官分数累加到目标字典中。
     *
     * @param scores 目标分数字典。
     * @param inventory 提供默认布局的胸腔物品栏。
     */
    private void addInventoryOrganScores(Map<String, Float> scores, ChestCavityInventory inventory) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty()) {
                continue;
            }

            OrganData data = OrganDataResolver.resolve(this, stack);
            if (data == null) {
                continue;
            }

            float stackRatio = Math.min((float) stack.getCount() / (float) stack.getMaxStackSize(), 1.0F);
            for (Map.Entry<String, Float> entry : data.getOrganScores().entrySet()) {
                Float old = scores.get(entry.getKey());
                float value = entry.getValue() * stackRatio;
                scores.put(entry.getKey(), old == null ? value : old + value);
            }
        }
    }

    /**
     * 判断一个物品是否属于门或活板门，从而可被视作特殊器官。
     *
     * @param stack 要检查的物品堆。
     * @return `true` 表示它是门类物品。
     */
    private boolean isDoorOrTrapdoor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item instanceof ItemDoor || Block.getBlockFromItem(item) instanceof BlockTrapDoor;
    }

    /**
     * 描述一条“普通物品可视作器官”的特殊匹配规则。
     */
    public static final class ExceptionalOrgan {
        private final Item item;
        private final int metadata;
        private final String oreName;
        private final Map<String, Float> scores;
        private final OrganData cachedOrganData;
        private int cachedOreId = -1;

        /**
         * 创建一条特殊器官匹配规则。
         *
         * @param item 要匹配的具体物品，可为 `null`。
         * @param oreName 要匹配的矿辞名称，可为 `null`。
         * @param scores 匹配成功后使用的器官分数。
         */
        public ExceptionalOrgan(Item item, String oreName, Map<String, Float> scores) {
            this(item, OreDictionary.WILDCARD_VALUE, oreName, scores);
        }

        /**
         * 创建一条支持元数据的特殊器官匹配规则。
         *
         * @param item 要匹配的具体物品，可为 `null`。
         * @param metadata 要匹配的元数据，使用 `OreDictionary.WILDCARD_VALUE` 表示任意元数据。
         * @param oreName 要匹配的矿辞名称，可为 `null`。
         * @param scores 匹配成功后使用的器官分数。
         */
        public ExceptionalOrgan(Item item, int metadata, String oreName, Map<String, Float> scores) {
            this.item = item;
            this.metadata = metadata;
            this.oreName = oreName;
            this.scores = new LinkedHashMap<>();
            if (scores != null) {
                this.scores.putAll(scores);
            }
            this.cachedOrganData = new OrganData();
            this.cachedOrganData.setPseudoOrgan(true);
            this.cachedOrganData.setOrganScores(this.scores);
        }

        public Item getItem() {
            return item;
        }

        public int getMetadata() {
            return metadata;
        }

        public String getOreName() {
            return oreName;
        }

        public Map<String, Float> getScores() {
            return Collections.unmodifiableMap(scores);
        }

        /**
         * 判断给定物品是否命中当前特殊器官规则（矿辞使用预缓存整数 ID 匹配）。
         *
         * @param stack 要检查的物品堆。
         * @return `true` 表示匹配成功。
         */
        private boolean matches(ItemStack stack) {
            if (stack == null || stack.isEmpty()) {
                return false;
            }
            if (item != null) {
                if (stack.getItem() == item) {
                    return metadata == OreDictionary.WILDCARD_VALUE || stack.getMetadata() == metadata;
                }
            }
            if (oreName == null || oreName.isEmpty()) {
                return false;
            }
            int targetId = cachedOreId;
            if (targetId < 0) {
                targetId = OreDictionary.getOreID(oreName);
                cachedOreId = targetId;
            }
            for (int id : OreDictionary.getOreIDs(stack)) {
                if (id == targetId) {
                    return true;
                }
            }
            return false;
        }
    }
}
