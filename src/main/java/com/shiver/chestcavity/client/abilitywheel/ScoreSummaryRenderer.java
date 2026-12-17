package com.shiver.chestcavity.client.abilitywheel;

import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.chest.types.ChestCavityType;
import com.shiver.chestcavity.data.DataLoaders;
import com.shiver.chestcavity.registry.CCOrganScores;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 在能力轮盘旁渲染当前胸腔分数摘要面板。
 */
final class ScoreSummaryRenderer {

    private static final Set<String> ACTIVE_ABILITIES = new HashSet<String>(Arrays.asList(AbilityWheelConstants.ABILITIES));
    private static final Map<String, Integer> SCORE_ORDER_INDEX = new HashMap<String, Integer>();
    private static final Comparator<DisplayScoreEntry> DISPLAY_ENTRY_COMPARATOR = new DisplayScoreComparator();

    static {
        int index = 0;
        for (java.lang.reflect.Field field : CCOrganScores.class.getDeclaredFields()) {
            if (field.getType() == String.class) {
                try {
                    String id = (String) field.get(null);
                    if (id != null && !SCORE_ORDER_INDEX.containsKey(id)) {
                        SCORE_ORDER_INDEX.put(id, index++);
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    private final List<DisplayScoreEntry> cachedEntries = new ArrayList<DisplayScoreEntry>();
    private final Map<String, Float> cachedScoresSnapshot = new HashMap<String, Float>();
    private IChestCavity cachedCavity;
    private ChestCavityType cachedType;
    private int cachedDataVersion = -1;
    private String cachedLanguage;
    private String cachedTitle = "";
    private int cachedColumnWidth;
    private final PanelLayout reusableLayout = new PanelLayout();

    /**
     * 绘制当前玩家的分数摘要面板。
     *
     * @param fontRenderer 字体渲染器。
     * @param centerX 轮盘中心 X。
     * @param centerY 轮盘中心 Y。
     * @param minecraft 客户端实例。
     * @param resolution 当前缩放分辨率。
     * @param alphaScale 当前透明度缩放。
     */
    void draw(FontRenderer fontRenderer, int centerX, int centerY,
              Minecraft minecraft, ScaledResolution resolution, double alphaScale) {
        IChestCavity chestCavity = ChestCavityHelper.getOrNull(minecraft.player);
        if (chestCavity == null) {
            return;
        }
        int alpha = (int) (255 * alphaScale);
        if (alpha <= 4) {
            return;
        }

        ChestCavityType type = ChestCavityHelper.getChestCavityType(chestCavity);
        ensureDisplayCache(fontRenderer, minecraft, chestCavity, type);
        if (cachedEntries.isEmpty()) {
            return;
        }

        int bgAlpha = (int) (140 * alphaScale);
        int padding = 10;
        int lineSpacing = 12;

        PanelLayout layout = fitPanel(reusableLayout, resolution, centerX, centerY, cachedEntries.size(), padding, lineSpacing, cachedColumnWidth);

        GlStateManager.pushMatrix();
        GlStateManager.scale(layout.scale, layout.scale, 1.0F);

        Gui.drawRect(layout.startX, layout.startY,
                layout.startX + layout.panelWidth, layout.startY + layout.panelHeight,
                (bgAlpha << 24) | 0x1A1A1E);

        AbilityWheelRenderer.drawCenteredStringWithAlpha(fontRenderer, cachedTitle,
                layout.startX + layout.panelWidth / 2, layout.startY + padding, 0xFFD700, alphaScale);

        int curX = layout.startX + padding;
        int curY = layout.startY + padding + layout.titleSpace;
        int rowCount = 0;

        for (int i = 0; i < cachedEntries.size(); i++) {
            DisplayScoreEntry entry = cachedEntries.get(i);
            AbilityWheelRenderer.drawStringWithAlpha(fontRenderer, entry.name, curX, curY, 0xCCCCCC, alphaScale);
            AbilityWheelRenderer.drawStringWithAlpha(fontRenderer, entry.formattedValue,
                    curX + cachedColumnWidth - entry.valueWidth - 10, curY, entry.colorValue, alphaScale);

            curY += lineSpacing;
            rowCount++;
            if (rowCount >= layout.maxRowsPerCol) {
                rowCount = 0;
                curX += cachedColumnWidth;
                curY = layout.startY + padding + layout.titleSpace;
            }
        }

        GlStateManager.popMatrix();
    }

    /**
     * 仅在胸腔分数、类型、数据版本或语言发生变化时重建展示列表与列宽缓存，避免每帧分配和格式化。
     */
    private void ensureDisplayCache(FontRenderer fontRenderer, Minecraft minecraft,
                                    IChestCavity chestCavity, ChestCavityType type) {
        int dataVersion = DataLoaders.getDataVersion();
        String language = minecraft.gameSettings != null ? minecraft.gameSettings.language : null;
        Map<String, Float> rawScores = chestCavity.getOrganScores();

        if (cachedCavity == chestCavity
                && cachedType == type
                && cachedDataVersion == dataVersion
                && Objects.equals(cachedLanguage, language)
                && cachedScoresSnapshot.equals(rawScores)) {
            return;
        }

        cachedCavity = chestCavity;
        cachedType = type;
        cachedDataVersion = dataVersion;
        cachedLanguage = language;
        cachedScoresSnapshot.clear();
        cachedScoresSnapshot.putAll(rawScores);

        cachedEntries.clear();
        Map<String, Float> merged = new LinkedHashMap<String, Float>();
        for (Map.Entry<String, Float> entry : rawScores.entrySet()) {
            float value = entry.getValue() == null ? 0.0F : entry.getValue();
            float baseline = type != null ? type.getDefaultOrganScore(entry.getKey()) : 0.0F;
            if (Math.abs(value) > 1e-4F || Math.abs(value - baseline) > 1e-4F) {
                merged.put(entry.getKey(), value);
            }
        }
        if (type != null) {
            for (Map.Entry<String, Float> defaultEntry : type.getDefaultOrganScores().entrySet()) {
                String id = defaultEntry.getKey();
                if (!merged.containsKey(id)) {
                    float current = chestCavity.getOrganScore(id);
                    float baseline = defaultEntry.getValue() == null ? 0.0F : defaultEntry.getValue();
                    if (Math.abs(current - baseline) > 1e-4F) {
                        merged.put(id, current);
                    }
                }
            }
        }

        cachedTitle = I18n.format("gui.chestcavity.score_summary");
        int maxNameWidth = 0;
        int maxValWidth = 0;
        for (Map.Entry<String, Float> entry : merged.entrySet()) {
            String id = entry.getKey();
            float value = entry.getValue();
            String name = AbilityWheelText.getScoreName(id);
            String formattedValue = String.format("%.1f", value);
            int nameWidth = fontRenderer.getStringWidth(name);
            int valueWidth = fontRenderer.getStringWidth(formattedValue);
            if (nameWidth > maxNameWidth) {
                maxNameWidth = nameWidth;
            }
            if (valueWidth > maxValWidth) {
                maxValWidth = valueWidth;
            }
            int colorValue = getScoreValueColor(id, value, type);
            cachedEntries.add(new DisplayScoreEntry(id, name, formattedValue, valueWidth, colorValue));
        }

        cachedEntries.sort(DISPLAY_ENTRY_COMPARATOR);
        int columnWidth = maxNameWidth + maxValWidth + 15;
        int minColumnWidth = fontRenderer.getStringWidth(cachedTitle) + 20;
        cachedColumnWidth = Math.max(columnWidth, minColumnWidth);
    }

    /**
     * 根据当前分值与胸腔类型默认基准分的差值决定显示颜色。
     *
     * @param scoreId 分数标识。
     * @param value 当前分数值。
     * @param type 当前胸腔类型。
     * @return RGB 颜色值。
     */
    private static int getScoreValueColor(String scoreId, float value, ChestCavityType type) {
        boolean isNegative = AbilityWheelText.isNegativeScore(scoreId);
        float baseline = type != null ? type.getDefaultOrganScore(scoreId) : 0.0F;
        float diff = value - baseline;
        if (diff > 1e-4F) {
            return isNegative ? 0xFF5555 : 0x55FF55;
        }
        if (diff < -1e-4F) {
            return isNegative ? 0x55FF55 : 0xFF5555;
        }
        return 0xFFFFFF;
    }

    /**
     * 根据屏幕大小寻找一个能容纳分数面板的位置与缩放。
     */
    private static PanelLayout fitPanel(PanelLayout layout, ScaledResolution resolution, int centerX, int centerY,
                                        int scoreCount, int padding, int lineSpacing, int columnWidth) {
        int titleSpace = 20;
        layout.titleSpace = titleSpace;

        for (float scale = 1.0F; scale >= 0.5F; scale -= 0.1F) {
            int scaledScreenW = (int) (resolution.getScaledWidth() / scale);
            int scaledScreenH = (int) (resolution.getScaledHeight() / scale);
            int scaledCenterX = (int) (centerX / scale);
            int scaledCenterY = (int) (centerY / scale);
            int scaledRadius = (int) (AbilityWheelConstants.RADIUS / scale);

            int maxPanelHeight = scaledScreenH - (int) (40 / scale);
            int maxRowsPerCol = (maxPanelHeight - titleSpace - padding * 2) / lineSpacing;
            if (maxRowsPerCol < 1) {
                maxRowsPerCol = 1;
            }

            int numCols = (int) Math.ceil((double) scoreCount / maxRowsPerCol);
            int rowsInFirstCol = Math.min(scoreCount, maxRowsPerCol);
            int panelWidth = padding * 2 + numCols * columnWidth;
            int panelHeight = padding * 2 + titleSpace + rowsInFirstCol * lineSpacing;

            int startX = scaledCenterX + scaledRadius + (int) (20 / scale);
            int startY = Math.max(5, Math.min(scaledCenterY - panelHeight / 2, scaledScreenH - panelHeight - 5));
            if (startX + panelWidth <= scaledScreenW - 5) {
                return layout.set(scale, panelWidth, panelHeight, startX, startY, maxRowsPerCol);
            }

            int leftStartX = scaledCenterX - scaledRadius - (int) (20 / scale) - panelWidth;
            if (leftStartX >= 5) {
                return layout.set(scale, panelWidth, panelHeight, leftStartX, startY, maxRowsPerCol);
            }

            if (scale <= 0.51F) {
                startX = scaledScreenW - panelWidth - 5;
                if (startX < 5) {
                    startX = 5;
                }
                return layout.set(scale, panelWidth, panelHeight, startX, startY, maxRowsPerCol);
            }
        }

        return layout;
    }

    private static final class DisplayScoreEntry {
        private final String id;
        private final String name;
        private final String formattedValue;
        private final int valueWidth;
        private final int colorValue;

        private DisplayScoreEntry(String id, String name, String formattedValue, int valueWidth, int colorValue) {
            this.id = id;
            this.name = name;
            this.formattedValue = formattedValue;
            this.valueWidth = valueWidth;
            this.colorValue = colorValue;
        }
    }

    /**
     * 负责决定分数摘要中各条目的排序顺序。
     */
    private static final class DisplayScoreComparator implements Comparator<DisplayScoreEntry> {
        @Override
        public int compare(DisplayScoreEntry a, DisplayScoreEntry b) {
            boolean activeA = ACTIVE_ABILITIES.contains(a.id);
            boolean activeB = ACTIVE_ABILITIES.contains(b.id);
            if (activeA != activeB) {
                return activeA ? 1 : -1;
            }

            Integer indexA = SCORE_ORDER_INDEX.get(a.id);
            Integer indexB = SCORE_ORDER_INDEX.get(b.id);
            int ordA = indexA == null ? 999 : indexA;
            int ordB = indexB == null ? 999 : indexB;
            if (ordA != ordB) {
                return Integer.compare(ordA, ordB);
            }

            return a.name.compareTo(b.name);
        }
    }

    /**
     * 表示一次分数面板的布局结果。
     */
    private static final class PanelLayout {
        private float scale = 1.0F;
        private int panelWidth;
        private int panelHeight;
        private int startX;
        private int startY;
        private int titleSpace;
        private int maxRowsPerCol = 1;

        private PanelLayout set(float scale, int panelWidth, int panelHeight, int startX, int startY, int maxRowsPerCol) {
            this.scale = scale;
            this.panelWidth = panelWidth;
            this.panelHeight = panelHeight;
            this.startX = startX;
            this.startY = startY;
            this.maxRowsPerCol = maxRowsPerCol;
            return this;
        }
    }
}
