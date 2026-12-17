package com.shiver.chestcavity.organ;

import com.shiver.chestcavity.chest.organs.OrganData;
import com.shiver.chestcavity.chest.organs.OrganManager;
import com.shiver.chestcavity.chest.types.ChestCavityType;
import net.minecraft.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 负责按胸腔类型和物品内容解析器官数据。
 */
public final class OrganDataResolver {

    private OrganDataResolver() {
    }

    /**
     * 按优先级解析器官数据：
     * 1. 物品自身 NBT 携带的器官数据（最高优先级，允许物品实例覆写）；
     * 2. 注册表中的器官定义与胸腔类型特殊器官规则（若同时命中，保留注册表的伪器官标记并合并分数，避免特殊规则吞掉真实器官属性）。
     *
     * @param type 当前胸腔类型。
     * @param stack 要解析的物品堆。
     * @return 解析出的器官数据；如果无法解析则返回 `null`。
     */
    public static OrganData resolve(ChestCavityType type, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        OrganData nbtData = OrganData.fromStack(stack);
        if (nbtData != null) {
            return nbtData;
        }
        OrganData registered = OrganManager.get(stack);
        OrganData exceptional = type == null ? null : type.catchExceptionalOrgan(stack);
        if (registered == null) {
            return exceptional;
        }
        if (exceptional == null) {
            return registered;
        }

        OrganData merged = new OrganData();
        merged.setPseudoOrgan(registered.isPseudoOrgan());
        Map<String, Float> scores = new LinkedHashMap<String, Float>(registered.getOrganScores());
        scores.putAll(exceptional.getOrganScores());
        merged.setOrganScores(scores);
        return merged;
    }
}
