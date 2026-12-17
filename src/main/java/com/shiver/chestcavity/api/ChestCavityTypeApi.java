package com.shiver.chestcavity.api;

import com.shiver.chestcavity.chest.types.ChestCavityType;
import com.shiver.chestcavity.chest.types.GeneratedChestCavityType;
import com.shiver.chestcavity.data.DataLoaders;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 对外暴露胸腔类型的注册、修改和查询接口。
 */
public final class ChestCavityTypeApi {

    ChestCavityTypeApi() {
    }

    /**
     * 注册一个新的可生成胸腔类型。
     *
     * @param typeId 类型标识。
     */
    public void register(String typeId) {
        final String targetTypeId = typeId;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "def"), () -> registerNow(targetTypeId));
    }

    /**
     * 注销一个已注册的胸腔类型。
     *
     * @param typeId 类型标识。
     */
    public void remove(String typeId) {
        final String targetTypeId = typeId;
        DataLoaders.removeRuntimeOverridesWithPrefix(typePrefix(targetTypeId));
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "def"), () -> DataLoaders.unregisterType(targetTypeId));
    }

    /**
     * 为指定胸腔类型添加一项基础器官分数。
     *
     * @param typeId 类型标识。
     * @param scoreId 分数标识。
     * @param value 分数值。
     */
    public void addBaseScore(String typeId, String scoreId, float value) {
        final String targetTypeId = typeId;
        final String targetScoreId = scoreId;
        final float targetValue = value;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "base:" + targetScoreId), () -> addBaseScoreNow(targetTypeId, targetScoreId, targetValue));
    }

    /**
     * 移除指定胸腔类型中的一项基础器官分数。
     *
     * @param typeId 类型标识。
     * @param scoreId 分数标识。
     */
    public void removeBaseScore(String typeId, String scoreId) {
        final String targetTypeId = typeId;
        final String targetScoreId = scoreId;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "base:" + targetScoreId), () -> removeBaseScoreNow(targetTypeId, targetScoreId));
    }

    /**
     * 设置指定胸腔类型中某个默认槽位的物品。
     *
     * @param typeId 类型标识。
     * @param index 槽位索引。
     * @param stack 要放入的物品。
     */
    public void setSlot(String typeId, int index, ItemStack stack) {
        final String targetTypeId = typeId;
        final int targetIndex = index;
        final ItemStack targetStack = stack == null ? ItemStack.EMPTY : stack.copy();
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "slot:" + targetIndex), () -> setSlotNow(targetTypeId, targetIndex, targetStack));
    }

    /**
     * 清空指定胸腔类型的默认器官槽位。
     *
     * @param typeId 类型标识。
     */
    public void clearSlots(String typeId) {
        final String targetTypeId = typeId;
        DataLoaders.removeRuntimeOverridesWithPrefix(typePrefix(targetTypeId) + "slot:");
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "clear_slots"), () -> clearSlotsNow(targetTypeId));
    }

    /**
     * 设置指定胸腔类型的网格尺寸（列数与行数）。
     *
     * @param typeId 类型标识。
     * @param columns 网格列数。
     * @param rows 网格行数。
     */
    public void setSize(String typeId, int columns, int rows) {
        final String targetTypeId = typeId;
        final int targetColumns = columns;
        final int targetRows = rows;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "size"), () -> setSizeNow(targetTypeId, targetColumns, targetRows));
    }

    /**
     * 设置指定胸腔类型的总槽位数（默认以 9 列排列）。
     *
     * @param typeId 类型标识。
     * @param slots 槽位总数。
     */
    public void setSize(String typeId, int slots) {
        final String targetTypeId = typeId;
        final int targetSlots = slots;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "size"), () -> setSizeNow(targetTypeId, targetSlots));
    }

    /**
     * 返回指定胸腔类型的界面列数。
     *
     * @param typeId 类型标识。
     * @return 列数。
     */
    public int getColumns(String typeId) {
        return DataLoaders.getType(typeId).getColumns();
    }

    /**
     * 返回指定胸腔类型的界面行数。
     *
     * @param typeId 类型标识。
     * @return 行数。
     */
    public int getRows(String typeId) {
        return DataLoaders.getType(typeId).getRows();
    }

    /**
     * 返回指定胸腔类型的槽位总数。
     *
     * @param typeId 类型标识。
     * @return 槽位总数。
     */
    public int getSlotCount(String typeId) {
        return DataLoaders.getType(typeId).getSlotCount();
    }

    /**
     * 为指定胸腔类型新增一个禁用槽位。
     *
     * @param typeId 类型标识。
     * @param slot 槽位索引。
     */
    public void addForbiddenSlot(String typeId, int slot) {
        final String targetTypeId = typeId;
        final int targetSlot = slot;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "forbidden:" + targetSlot), () -> addForbiddenSlotNow(targetTypeId, targetSlot));
    }

    /**
     * 从指定胸腔类型中移除一个禁用槽位。
     *
     * @param typeId 类型标识。
     * @param slot 槽位索引。
     */
    public void removeForbiddenSlot(String typeId, int slot) {
        final String targetTypeId = typeId;
        final int targetSlot = slot;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "forbidden:" + targetSlot), () -> removeForbiddenSlotNow(targetTypeId, targetSlot));
    }

    /**
     * 设置指定胸腔类型的器官掉率倍率。
     *
     * @param typeId 类型标识。
     * @param value 新的掉率倍率。
     */
    public void setDropRateMultiplier(String typeId, float value) {
        final String targetTypeId = typeId;
        final float targetValue = value;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "drop_rate"), () -> setDropRateMultiplierNow(targetTypeId, targetValue));
    }

    /**
     * 设置指定胸腔类型是否视为 Boss 胸腔。
     *
     * @param typeId 类型标识。
     * @param value 是否为 Boss 胸腔。
     */
    public void setBossChestCavity(String typeId, boolean value) {
        final String targetTypeId = typeId;
        final boolean targetValue = value;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "boss"), () -> setBossChestCavityNow(targetTypeId, targetValue));
    }

    /**
     * 设置指定胸腔类型是否视为玩家胸腔。
     *
     * @param typeId 类型标识。
     * @param value 是否为玩家胸腔。
     */
    public void setPlayerChestCavity(String typeId, boolean value) {
        final String targetTypeId = typeId;
        final boolean targetValue = value;
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "player"), () -> setPlayerChestCavityNow(targetTypeId, targetValue));
    }

    /**
     * 为指定类型添加一条按具体物品匹配的特殊器官规则。
     *
     * @param typeId 类型标识。
     * @param item 要匹配的物品。
     * @param scores 命中后使用的器官分数。
     */
    public void addExceptionalOrgan(String typeId, Item item, Map<String, Float> scores) {
        addExceptionalOrgan(typeId, item, OreDictionary.WILDCARD_VALUE, scores);
    }

    /**
     * 为指定类型添加一条按具体物品及元数据匹配的特殊器官规则。
     *
     * @param typeId 类型标识。
     * @param item 要匹配的物品。
     * @param metadata 要匹配的物品元数据或通配符。
     * @param scores 命中后使用的器官分数。
     */
    public void addExceptionalOrgan(String typeId, Item item, int metadata, Map<String, Float> scores) {
        final String targetTypeId = typeId;
        final Item targetItem = item;
        final int targetMetadata = metadata;
        final Map<String, Float> targetScores = copyScores(scores);
        String itemKey = targetItem == null || targetItem.getRegistryName() == null ? "null" : targetItem.getRegistryName().toString();
        DataLoaders.applyRuntimeOverride(
                typeKey(targetTypeId, "exceptional:item:" + itemKey + ":" + targetMetadata),
                () -> addExceptionalOrganNow(targetTypeId, targetItem, targetMetadata, targetScores));
    }

    /**
     * 为指定类型添加一条按物品堆（包含元数据）匹配的特殊器官规则。
     *
     * @param typeId 类型标识。
     * @param stack 要匹配的物品堆。
     * @param scores 命中后使用的器官分数。
     */
    public void addExceptionalOrgan(String typeId, ItemStack stack, Map<String, Float> scores) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        addExceptionalOrgan(typeId, stack.getItem(), stack.getMetadata(), scores);
    }

    /**
     * 为指定类型添加一条按矿辞匹配的特殊器官规则。
     *
     * @param typeId 类型标识。
     * @param oreName 要匹配的矿辞名称。
     * @param scores 命中后使用的器官分数。
     */
    public void addExceptionalOrganByOre(String typeId, String oreName, Map<String, Float> scores) {
        final String targetTypeId = typeId;
        final String targetOreName = oreName;
        final Map<String, Float> targetScores = copyScores(scores);
        DataLoaders.applyRuntimeOverride(
                typeKey(targetTypeId, "exceptional:ore:" + targetOreName),
                () -> addExceptionalOrganByOreNow(targetTypeId, targetOreName, targetScores));
    }

    /**
     * 清空指定类型下的全部特殊器官规则。
     *
     * @param typeId 类型标识。
     */
    public void clearExceptionalOrgans(String typeId) {
        final String targetTypeId = typeId;
        DataLoaders.removeRuntimeOverridesWithPrefix(typePrefix(targetTypeId) + "exceptional:");
        DataLoaders.applyRuntimeOverride(typeKey(targetTypeId, "clear_exceptional"), () -> clearExceptionalOrgansNow(targetTypeId));
    }

    private static String typePrefix(String typeId) {
        return typeId == null ? null : "type:" + typeId + ":";
    }

    private static String typeKey(String typeId, String suffix) {
        return typeId == null ? null : "type:" + typeId + ":" + suffix;
    }

    /**
     * 判断指定类型是否被标记为 Boss 胸腔。
     *
     * @param typeId 类型标识。
     * @return `true` 表示是 Boss 胸腔。
     */
    public boolean isBossChestCavity(String typeId) {
        return DataLoaders.getType(typeId).isBossChestCavity();
    }

    /**
     * 判断指定类型是否被标记为玩家胸腔。
     *
     * @param typeId 类型标识。
     * @return `true` 表示是玩家胸腔。
     */
    public boolean isPlayerChestCavity(String typeId) {
        return DataLoaders.getType(typeId).isPlayerChestCavity();
    }

    /**
     * 返回指定类型的器官掉率倍率。
     *
     * @param typeId 类型标识。
     * @return 器官掉率倍率。
     */
    public float getDropRateMultiplier(String typeId) {
        return DataLoaders.getType(typeId).getDropRateMultiplier();
    }

    /**
     * 返回指定类型当前对应的胸腔类型对象。
     *
     * @param typeId 类型标识。
     * @return 胸腔类型对象。
     */
    public ChestCavityType get(String typeId) {
        return DataLoaders.getType(typeId);
    }

    /**
     * 在当前数据环境中立即注册一个新的生成式胸腔类型。
     *
     * @param typeId 类型标识。
     */
    private void registerNow(String typeId) {
        if (typeId != null && !DataLoaders.FALLBACK_ID.equals(typeId)) {
            DataLoaders.registerType(typeId, new GeneratedChestCavityType());
        }
    }

    /**
     * 立即为指定类型添加一项基础器官分数。
     *
     * @param typeId 类型标识。
     * @param scoreId 分数标识。
     * @param value 分数值。
     */
    private void addBaseScoreNow(String typeId, String scoreId, float value) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.addBaseOrganScore(scoreId, value);
        }
    }

    /**
     * 立即移除指定类型中的一项基础器官分数。
     *
     * @param typeId 类型标识。
     * @param scoreId 分数标识。
     */
    private void removeBaseScoreNow(String typeId, String scoreId) {
        GeneratedChestCavityType type = getGeneratedType(typeId);
        if (type != null) {
            type.removeBaseOrganScore(scoreId);
        }
    }

    /**
     * 立即设置指定类型中的默认槽位内容。
     *
     * @param typeId 类型标识。
     * @param index 槽位索引。
     * @param stack 要放入的物品。
     */
    private void setSlotNow(String typeId, int index, ItemStack stack) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.setSlot(index, stack);
        }
    }

    /**
     * 立即清空指定类型的默认槽位布局。
     *
     * @param typeId 类型标识。
     */
    private void clearSlotsNow(String typeId) {
        GeneratedChestCavityType type = getGeneratedType(typeId);
        if (type != null) {
            type.clearSlots();
        }
    }

    /**
     * 立即设置指定类型的网格尺寸。
     *
     * @param typeId 类型标识。
     * @param columns 网格列数。
     * @param rows 网格行数。
     */
    private void setSizeNow(String typeId, int columns, int rows) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.setDimensions(columns, rows);
        }
    }

    /**
     * 立即设置指定类型的总槽位数。
     *
     * @param typeId 类型标识。
     * @param slots 槽位总数。
     */
    private void setSizeNow(String typeId, int slots) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.setSize(slots);
        }
    }

    /**
     * 立即为指定类型增加一个禁用槽位。
     *
     * @param typeId 类型标识。
     * @param slot 槽位索引。
     */
    private void addForbiddenSlotNow(String typeId, int slot) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.addForbiddenSlot(slot);
        }
    }

    /**
     * 立即为指定类型移除一个禁用槽位。
     *
     * @param typeId 类型标识。
     * @param slot 槽位索引。
     */
    private void removeForbiddenSlotNow(String typeId, int slot) {
        GeneratedChestCavityType type = getGeneratedType(typeId);
        if (type != null) {
            type.removeForbiddenSlot(slot);
        }
    }

    /**
     * 立即设置指定类型的掉率倍率。
     *
     * @param typeId 类型标识。
     * @param value 新的掉率倍率。
     */
    private void setDropRateMultiplierNow(String typeId, float value) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.setDropRateMultiplier(value);
        }
    }

    /**
     * 立即设置指定类型的 Boss 标记。
     *
     * @param typeId 类型标识。
     * @param value 是否为 Boss 胸腔。
     */
    private void setBossChestCavityNow(String typeId, boolean value) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.setBossChestCavity(value);
        }
    }

    /**
     * 立即设置指定类型的玩家标记。
     *
     * @param typeId 类型标识。
     * @param value 是否为玩家胸腔。
     */
    private void setPlayerChestCavityNow(String typeId, boolean value) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.setPlayerChestCavity(value);
        }
    }

    /**
     * 立即增加一条按具体物品匹配的特殊器官规则。
     *
     * @param typeId 类型标识。
     * @param item 要匹配的物品。
     * @param scores 命中后使用的器官分数。
     */
    private void addExceptionalOrganNow(String typeId, Item item, Map<String, Float> scores) {
        addExceptionalOrganNow(typeId, item, OreDictionary.WILDCARD_VALUE, scores);
    }

    /**
     * 立即增加一条按具体物品及元数据匹配的特殊器官规则。
     *
     * @param typeId 类型标识。
     * @param item 要匹配的物品。
     * @param metadata 要匹配的物品元数据或通配符。
     * @param scores 命中后使用的器官分数。
     */
    private void addExceptionalOrganNow(String typeId, Item item, int metadata, Map<String, Float> scores) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.addExceptionalOrgan(item, metadata, null, copyScores(scores));
        }
    }

    /**
     * 立即增加一条按矿辞匹配的特殊器官规则。
     *
     * @param typeId 类型标识。
     * @param oreName 要匹配的矿辞名称。
     * @param scores 命中后使用的器官分数。
     */
    private void addExceptionalOrganByOreNow(String typeId, String oreName, Map<String, Float> scores) {
        GeneratedChestCavityType type = getOrCreateGeneratedType(typeId);
        if (type != null) {
            type.addExceptionalOrgan(null, oreName, copyScores(scores));
        }
    }

    /**
     * 立即清空指定类型下的全部特殊器官规则。
     *
     * @param typeId 类型标识。
     */
    private void clearExceptionalOrgansNow(String typeId) {
        GeneratedChestCavityType type = getGeneratedType(typeId);
        if (type != null) {
            type.clearExceptionalOrgans();
        }
    }

    /**
     * 返回一个可写的生成式胸腔类型；如果不存在则自动创建。
     *
     * @param typeId 类型标识。
     * @return 生成式胸腔类型；如果类型标识为空则返回 `null`。
     */
    private GeneratedChestCavityType getOrCreateGeneratedType(String typeId) {
        if (typeId == null || DataLoaders.FALLBACK_ID.equals(typeId)) {
            return null;
        }
        ChestCavityType existing = DataLoaders.getTypes().get(typeId);
        if (existing instanceof GeneratedChestCavityType && existing != DataLoaders.getFallbackType()) {
            return (GeneratedChestCavityType) existing;
        }
        GeneratedChestCavityType type = new GeneratedChestCavityType();
        DataLoaders.registerType(typeId, type);
        return type;
    }

    /**
     * 返回一个已存在的生成式胸腔类型。
     *
     * @param typeId 类型标识。
     * @return 已存在的生成式胸腔类型；如果不存在或类型不匹配则返回 `null`。
     */
    private GeneratedChestCavityType getGeneratedType(String typeId) {
        if (typeId == null || DataLoaders.FALLBACK_ID.equals(typeId)) {
            return null;
        }
        ChestCavityType type = DataLoaders.getTypes().get(typeId);
        return type instanceof GeneratedChestCavityType && type != DataLoaders.getFallbackType()
                ? (GeneratedChestCavityType) type
                : null;
    }

    /**
     * 复制一份分数字典，避免外部修改内部状态。
     *
     * @param scores 原始分数字典。
     * @return 复制后的分数字典。
     */
    private Map<String, Float> copyScores(Map<String, Float> scores) {
        Map<String, Float> copy = new LinkedHashMap<String, Float>();
        if (scores != null) {
            copy.putAll(scores);
        }
        return copy;
    }
}
