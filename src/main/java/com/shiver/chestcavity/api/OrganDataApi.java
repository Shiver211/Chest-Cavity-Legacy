package com.shiver.chestcavity.api;

import com.shiver.chestcavity.chest.organs.OrganData;
import com.shiver.chestcavity.data.DataLoaders;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 对外暴露器官数据的注册、修改和查询接口（支持物品元数据）。
 */
public final class OrganDataApi {

    OrganDataApi() {
    }

    /**
     * 注册一个普通器官数据定义（通配元数据）。
     *
     * @param itemId 物品注册名。
     * @param scores 器官分数字典。
     */
    public void register(ResourceLocation itemId, Map<String, Float> scores) {
        register(itemId, OreDictionary.WILDCARD_VALUE, scores);
    }

    /**
     * 注册一个支持元数据的普通器官数据定义。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据或 `OreDictionary.WILDCARD_VALUE`。
     * @param scores 器官分数字典。
     */
    public void register(ResourceLocation itemId, int metadata, Map<String, Float> scores) {
        final ResourceLocation targetItemId = itemId;
        final int targetMeta = metadata;
        final Map<String, Float> targetScores = copyScores(scores);
        String prefix = organPrefix(targetItemId, targetMeta);
        DataLoaders.removeRuntimeOverridesWithPrefix(prefix);
        DataLoaders.applyRuntimeOverride(prefix + "def", () -> registerNow(targetItemId, targetMeta, targetScores, false));
    }

    /**
     * 注册一个伪器官数据定义（通配元数据）。
     *
     * @param itemId 物品注册名。
     * @param scores 器官分数字典。
     */
    public void registerPseudo(ResourceLocation itemId, Map<String, Float> scores) {
        registerPseudo(itemId, OreDictionary.WILDCARD_VALUE, scores);
    }

    /**
     * 注册一个支持元数据的伪器官数据定义。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据或 `OreDictionary.WILDCARD_VALUE`。
     * @param scores 器官分数字典。
     */
    public void registerPseudo(ResourceLocation itemId, int metadata, Map<String, Float> scores) {
        final ResourceLocation targetItemId = itemId;
        final int targetMeta = metadata;
        final Map<String, Float> targetScores = copyScores(scores);
        String prefix = organPrefix(targetItemId, targetMeta);
        DataLoaders.removeRuntimeOverridesWithPrefix(prefix);
        DataLoaders.applyRuntimeOverride(prefix + "def", () -> registerNow(targetItemId, targetMeta, targetScores, true));
    }

    /**
     * 为指定器官数据添加或覆盖一项分数（通配元数据）。
     *
     * @param itemId 物品注册名。
     * @param scoreId 分数标识。
     * @param value 分数值。
     */
    public void addScore(ResourceLocation itemId, String scoreId, float value) {
        addScore(itemId, OreDictionary.WILDCARD_VALUE, scoreId, value);
    }

    /**
     * 为指定物品及元数据的器官数据添加或覆盖一项分数。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据或 `OreDictionary.WILDCARD_VALUE`。
     * @param scoreId 分数标识。
     * @param value 分数值。
     */
    public void addScore(ResourceLocation itemId, int metadata, String scoreId, float value) {
        final ResourceLocation targetItemId = itemId;
        final int targetMeta = metadata;
        final String targetScoreId = scoreId;
        final float targetValue = value;
        String key = targetItemId == null || targetScoreId == null ? null : organPrefix(targetItemId, targetMeta) + "score:" + targetScoreId;
        DataLoaders.applyRuntimeOverride(key, () -> addScoreNow(targetItemId, targetMeta, targetScoreId, targetValue));
    }

    /**
     * 移除指定器官数据中的一项分数（通配元数据）。
     *
     * @param itemId 物品注册名。
     * @param scoreId 分数标识。
     */
    public void removeScore(ResourceLocation itemId, String scoreId) {
        removeScore(itemId, OreDictionary.WILDCARD_VALUE, scoreId);
    }

    /**
     * 移除指定物品及元数据器官数据中的一项分数。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据或 `OreDictionary.WILDCARD_VALUE`。
     * @param scoreId 分数标识。
     */
    public void removeScore(ResourceLocation itemId, int metadata, String scoreId) {
        final ResourceLocation targetItemId = itemId;
        final int targetMeta = metadata;
        final String targetScoreId = scoreId;
        String key = targetItemId == null || targetScoreId == null ? null : organPrefix(targetItemId, targetMeta) + "score:" + targetScoreId;
        DataLoaders.applyRuntimeOverride(key, () -> removeScoreNow(targetItemId, targetMeta, targetScoreId));
    }

    /**
     * 删除一个器官数据定义（通配元数据）。
     *
     * @param itemId 物品注册名。
     */
    public void remove(ResourceLocation itemId) {
        remove(itemId, OreDictionary.WILDCARD_VALUE);
    }

    /**
     * 删除指定物品及元数据的器官数据定义。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据或 `OreDictionary.WILDCARD_VALUE`。
     */
    public void remove(ResourceLocation itemId, int metadata) {
        final ResourceLocation targetItemId = itemId;
        final int targetMeta = metadata;
        String prefix = organPrefix(targetItemId, targetMeta);
        DataLoaders.removeRuntimeOverridesWithPrefix(prefix);
        DataLoaders.applyRuntimeOverride(prefix + "def", () -> OrganData.unregister(targetItemId, targetMeta));
    }

    /**
     * 设置一个器官定义是否视为伪器官（通配元数据）。
     *
     * @param itemId 物品注册名。
     * @param value 是否为伪器官。
     */
    public void setPseudo(ResourceLocation itemId, boolean value) {
        setPseudo(itemId, OreDictionary.WILDCARD_VALUE, value);
    }

    /**
     * 设置指定物品及元数据的器官定义是否视为伪器官。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据或 `OreDictionary.WILDCARD_VALUE`。
     * @param value 是否为伪器官。
     */
    public void setPseudo(ResourceLocation itemId, int metadata, boolean value) {
        final ResourceLocation targetItemId = itemId;
        final int targetMeta = metadata;
        final boolean targetValue = value;
        String key = targetItemId == null ? null : organPrefix(targetItemId, targetMeta) + "pseudo";
        DataLoaders.applyRuntimeOverride(key, () -> setPseudoNow(targetItemId, targetMeta, targetValue));
    }

    private static String organPrefix(ResourceLocation itemId, int metadata) {
        return itemId == null ? null : "organ:" + itemId + ":" + metadata + ":";
    }

    /**
     * 查询指定物品对应的器官数据视图（通配元数据）。
     *
     * @param itemId 物品注册名。
     * @return 器官数据视图；如果不存在则返回 `null`。
     */
    public OrganDataView get(ResourceLocation itemId) {
        return get(itemId, OreDictionary.WILDCARD_VALUE);
    }

    /**
     * 查询指定物品及元数据对应的器官数据视图（未命中精确元数据时回退到通配）。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据或 `OreDictionary.WILDCARD_VALUE`。
     * @return 器官数据视图；如果不存在则返回 `null`。
     */
    public OrganDataView get(ResourceLocation itemId, int metadata) {
        DataLoaders.ensureLoaded();
        OrganData data = OrganData.get(itemId, metadata);
        return data == null ? null : new OrganDataView(data);
    }

    private void registerNow(ResourceLocation itemId, int metadata, Map<String, Float> scores, boolean pseudo) {
        if (itemId == null) {
            return;
        }
        OrganData data = new OrganData();
        data.setPseudoOrgan(pseudo);
        data.setOrganScores(copyScores(scores));
        OrganData.register(itemId, metadata, data);
    }

    private void addScoreNow(ResourceLocation itemId, int metadata, String scoreId, float value) {
        if (itemId == null || scoreId == null || Float.isNaN(value) || Float.isInfinite(value)) {
            return;
        }
        OrganData data = getOrCreate(itemId, metadata);
        data.getOrganScores().put(scoreId, value);
    }

    private void removeScoreNow(ResourceLocation itemId, int metadata, String scoreId) {
        if (itemId == null || scoreId == null) {
            return;
        }
        OrganData data = OrganData.getExact(itemId, metadata);
        if (data == null && metadata != OreDictionary.WILDCARD_VALUE && metadata >= 0) {
            OrganData wildcard = OrganData.get(itemId);
            if (wildcard != null && wildcard.getOrganScores().containsKey(scoreId)) {
                data = cloneOrganData(wildcard);
                OrganData.register(itemId, metadata, data);
            }
        }
        if (data != null) {
            data.getOrganScores().remove(scoreId);
        }
    }

    private void setPseudoNow(ResourceLocation itemId, int metadata, boolean value) {
        if (itemId != null) {
            getOrCreate(itemId, metadata).setPseudoOrgan(value);
        }
    }

    private OrganData getOrCreate(ResourceLocation itemId, int metadata) {
        OrganData data = OrganData.getExact(itemId, metadata);
        if (data == null) {
            if (metadata != OreDictionary.WILDCARD_VALUE && metadata >= 0) {
                OrganData wildcard = OrganData.get(itemId);
                data = wildcard != null ? cloneOrganData(wildcard) : new OrganData();
            } else {
                data = new OrganData();
            }
            OrganData.register(itemId, metadata, data);
        }
        return data;
    }

    private OrganData cloneOrganData(OrganData source) {
        OrganData copy = new OrganData();
        copy.setPseudoOrgan(source.isPseudoOrgan());
        copy.setOrganScores(copyScores(source.getOrganScores()));
        return copy;
    }

    private Map<String, Float> copyScores(Map<String, Float> scores) {
        Map<String, Float> copy = new LinkedHashMap<String, Float>();
        if (scores != null) {
            for (Map.Entry<String, Float> entry : scores.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                        && !Float.isNaN(entry.getValue()) && !Float.isInfinite(entry.getValue())) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return copy;
    }
}
