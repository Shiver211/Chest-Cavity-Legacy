package com.shiver.chestcavity.chest.organs;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 描述一个器官物品对应的器官属性数据，以及其在内存中的注册表（支持按 metadata 区分与通配回退）。
 */
public class OrganData {

    public static final String ORGAN_TAG = "ChestCavityOrganData";
    private static final String PSEUDO_TAG = "PseudoOrgan";
    private static final String SCORES_TAG = "OrganScores";
    private static final Map<ResourceLocation, OrganData> ORGAN_DATA = new LinkedHashMap<>();
    private static final Map<OrganKey, OrganData> META_ORGAN_DATA = new LinkedHashMap<>();

    private boolean pseudoOrgan;
    private Map<String, Float> organScores = new LinkedHashMap<>();

    /**
     * 清空当前已加载的器官数据注册表。
     */
    public static void clearRegistry() {
        ORGAN_DATA.clear();
        META_ORGAN_DATA.clear();
    }

    /**
     * 向注册表中登记一种器官物品的通配数据定义。
     *
     * @param itemId 物品注册名。
     * @param data 对应的器官数据。
     */
    public static void register(ResourceLocation itemId, OrganData data) {
        register(itemId, OreDictionary.WILDCARD_VALUE, data);
    }

    /**
     * 向注册表中登记一种支持元数据的器官物品数据定义。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据；`OreDictionary.WILDCARD_VALUE` 或负值表示通配。
     * @param data 对应的器官数据。
     */
    public static void register(ResourceLocation itemId, int metadata, OrganData data) {
        if (itemId == null || data == null) {
            return;
        }
        if (isWildcard(metadata)) {
            ORGAN_DATA.put(itemId, data);
        } else {
            META_ORGAN_DATA.put(new OrganKey(itemId, metadata), data);
        }
    }

    /**
     * 从注册表中移除一种器官物品的通配数据定义。
     *
     * @param itemId 物品注册名。
     */
    public static void unregister(ResourceLocation itemId) {
        unregister(itemId, OreDictionary.WILDCARD_VALUE);
    }

    /**
     * 从注册表中移除指定物品与元数据的器官定义。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据；`OreDictionary.WILDCARD_VALUE` 或负值表示移除通配定义。
     */
    public static void unregister(ResourceLocation itemId, int metadata) {
        if (itemId == null) {
            return;
        }
        if (isWildcard(metadata)) {
            ORGAN_DATA.remove(itemId);
        } else {
            META_ORGAN_DATA.remove(new OrganKey(itemId, metadata));
        }
    }

    /**
     * 按物品注册名查询通配器官数据。
     *
     * @param itemId 物品注册名。
     * @return 对应的器官数据；如果不存在则返回 `null`。
     */
    public static OrganData get(ResourceLocation itemId) {
        return itemId == null ? null : ORGAN_DATA.get(itemId);
    }

    /**
     * 按物品注册名与元数据查询器官数据，未命中精确元数据时回退到通配定义。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据。
     * @return 对应的器官数据；如果不存在则返回 `null`。
     */
    public static OrganData get(ResourceLocation itemId, int metadata) {
        if (itemId == null) {
            return null;
        }
        if (!isWildcard(metadata)) {
            OrganData exact = META_ORGAN_DATA.get(new OrganKey(itemId, metadata));
            if (exact != null) {
                return exact;
            }
        }
        return ORGAN_DATA.get(itemId);
    }

    /**
     * 精确查询指定物品注册名与元数据的器官数据，不做通配回退。
     *
     * @param itemId 物品注册名。
     * @param metadata 物品元数据。
     * @return 精确匹配到的器官数据；如果不存在则返回 `null`。
     */
    public static OrganData getExact(ResourceLocation itemId, int metadata) {
        if (itemId == null) {
            return null;
        }
        if (isWildcard(metadata)) {
            return ORGAN_DATA.get(itemId);
        }
        return META_ORGAN_DATA.get(new OrganKey(itemId, metadata));
    }

    /**
     * 根据物品堆在注册表中查找对应的器官数据（优先匹配精确元数据，未命中时回退到通配）。
     *
     * @param stack 要查询的物品堆。
     * @return 对应的器官数据；如果物品无效则返回 `null`。
     */
    public static OrganData fromRegistry(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() == null) {
            return null;
        }
        return get(stack.getItem().getRegistryName(), stack.getMetadata());
    }

    /**
     * 返回通配器官数据注册表的只读视图。
     *
     * @return 通配器官数据注册表。
     */
    public static Map<ResourceLocation, OrganData> getRegistry() {
        return Collections.unmodifiableMap(ORGAN_DATA);
    }

    /**
     * 返回带元数据器官数据注册表的只读视图。
     *
     * @return 带元数据器官数据注册表。
     */
    public static Map<OrganKey, OrganData> getMetaRegistry() {
        return Collections.unmodifiableMap(META_ORGAN_DATA);
    }

    /**
     * 返回全部已注册器官条目总数（含通配与精确元数据条目）。
     *
     * @return 注册条目总数。
     */
    public static int getTotalRegistrySize() {
        return ORGAN_DATA.size() + META_ORGAN_DATA.size();
    }

    private static boolean isWildcard(int metadata) {
        return metadata < 0 || metadata == OreDictionary.WILDCARD_VALUE;
    }

    /**
     * 描述带元数据的器官注册键。
     */
    public static final class OrganKey {
        private final ResourceLocation itemId;
        private final int metadata;

        public OrganKey(ResourceLocation itemId, int metadata) {
            this.itemId = itemId;
            this.metadata = metadata;
        }

        public ResourceLocation getItemId() {
            return itemId;
        }

        public int getMetadata() {
            return metadata;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof OrganKey)) {
                return false;
            }
            OrganKey other = (OrganKey) o;
            return metadata == other.metadata && Objects.equals(itemId, other.itemId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(itemId, metadata);
        }
    }

    /**
     * 判断该数据是否描述伪器官。
     *
     * @return `true` 表示这是伪器官数据。
     */
    public boolean isPseudoOrgan() {
        return pseudoOrgan;
    }

    /**
     * 设置该数据是否描述伪器官。
     *
     * @param pseudoOrgan 是否为伪器官。
     */
    public void setPseudoOrgan(boolean pseudoOrgan) {
        this.pseudoOrgan = pseudoOrgan;
    }

    /**
     * 返回当前器官分数字典。
     *
     * @return 器官分数字典。
     */
    public Map<String, Float> getOrganScores() {
        return organScores;
    }

    /**
     * 用新的分数字典整体替换当前器官分数。
     *
     * @param organScores 新的器官分数字典。
     */
    public void setOrganScores(Map<String, Float> organScores) {
        this.organScores = new LinkedHashMap<>();
        if (organScores != null) {
            this.organScores.putAll(organScores);
        }
    }

    /**
     * 返回只读的器官分数字典视图。
     *
     * @return 器官分数字典视图。
     */
    public Map<String, Float> getOrganScoresView() {
        return Collections.unmodifiableMap(organScores);
    }

    /**
     * 将当前器官数据写入物品堆的 NBT。
     *
     * @param stack 要写入数据的物品堆。
     */
    public void writeToStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            stack.setTagCompound(root);
        }
        root.setTag(ORGAN_TAG, toNbt());
    }

    /**
     * 将当前器官数据转换为 NBT。
     *
     * @return 序列化后的 NBT 数据。
     */
    public NBTTagCompound toNbt() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean(PSEUDO_TAG, pseudoOrgan);
        NBTTagCompound scoresTag = new NBTTagCompound();
        for (Map.Entry<String, Float> entry : organScores.entrySet()) {
            scoresTag.setFloat(entry.getKey().toString(), entry.getValue());
        }
        tag.setTag(SCORES_TAG, scoresTag);
        return tag;
    }

    /**
     * 从物品堆的 NBT 中读取器官数据。
     *
     * @param stack 要读取的物品堆。
     * @return 读取出的器官数据；如果物品不含数据则返回 `null`。
     */
    public static OrganData fromStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root == null || !root.hasKey(ORGAN_TAG, 10)) {
            return null;
        }
        return fromNbt(root.getCompoundTag(ORGAN_TAG));
    }

    /**
     * 从 NBT 中创建一个器官数据实例。
     *
     * @param tag 序列化后的器官数据。
     * @return 新创建的器官数据实例。
     */
    public static OrganData fromNbt(NBTTagCompound tag) {
        OrganData data = new OrganData();
        data.pseudoOrgan = tag.getBoolean(PSEUDO_TAG);
        NBTTagCompound scoresTag = tag.getCompoundTag(SCORES_TAG);
        for (String key : scoresTag.getKeySet()) {
            data.organScores.put(key, scoresTag.getFloat(key));
        }
        return data;
    }
}
