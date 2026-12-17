package com.shiver.chestcavity.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 维护器官分数标识到显示名称的映射关系（支持服务端到客户端同步覆盖与断线还原）。
 */
public final class ScoreApi {

    private final Map<String, String> localDisplayNames = new LinkedHashMap<String, String>();
    private Map<String, String> syncedDisplayNames;

    ScoreApi() {
    }

    /**
     * 注册一个分数标识对应的显示名称。
     *
     * @param scoreId 分数标识。
     * @param displayName 显示名称。
     */
    public void addScore(String scoreId, String displayName) {
        if (scoreId != null && displayName != null) {
            localDisplayNames.put(scoreId, displayName);
        }
    }

    /**
     * 返回指定分数标识的显示名称。
     *
     * @param scoreId 分数标识。
     * @return 显示名称；如果不存在则返回 `null`。
     */
    public String getDisplayName(String scoreId) {
        if (scoreId == null) {
            return null;
        }
        Map<String, String> active = syncedDisplayNames != null ? syncedDisplayNames : localDisplayNames;
        return active.get(scoreId);
    }

    /**
     * 返回全部显示名称映射的只读视图。
     *
     * @return 分数显示名映射。
     */
    public Map<String, String> getDisplayNames() {
        Map<String, String> active = syncedDisplayNames != null ? syncedDisplayNames : localDisplayNames;
        return Collections.unmodifiableMap(active);
    }

    /**
     * 在客户端应用服务端同步下发的分数显示名映射。
     *
     * @param names 服务端同步的显示名映射。
     */
    public void applySyncedDisplayNames(Map<String, String> names) {
        Map<String, String> copy = new LinkedHashMap<String, String>();
        if (names != null) {
            for (Map.Entry<String, String> entry : names.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
        }
        this.syncedDisplayNames = copy;
    }

    /**
     * 在客户端断开服务器时恢复本地显示名映射。
     */
    public void clearSyncedDisplayNames() {
        this.syncedDisplayNames = null;
    }
}
