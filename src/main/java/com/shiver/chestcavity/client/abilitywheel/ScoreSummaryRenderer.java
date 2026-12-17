package com.shiver.chestcavity.client.abilitywheel;

import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.chest.types.ChestCavityType;
import com.shiver.chestcavity.registry.CCOrganScores;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 在能力轮盘旁渲染当前胸腔分数摘要面板。
 */
final class ScoreSummaryRenderer {

    private static final List<String> ACTIVE_ABILITIES = Arrays.asList(AbilityWheelConstants.ABILITIES);
    private static final List<String> SCORE_ORDER = new ArrayList<String>();

    static {
        for (java.lang.reflect.Field field : CCOrganScores.class.getDeclaredFields()) {
            if (field.getType() == String.class) {
                try {
                    SCORE_ORDER.add((String) field.get(null));
                } catch (Exception ignored) {
                }
            }
        }
    }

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
        ChestCavityType type = ChestCavityHelper.getChestCavityType(chestCavity);

        List<Map.Entry<String, Float>> validScores = getValidScores(chestCavity, type);
        if (validScores.isEmpty()) {
            return;
        }
        validScores.sort(new ScoreEntryComparator());

        int alpha = (int) (255 * alphaScale);
        if (alpha <= 4) {
            return;
        }

        int bgAlpha = (int) (140 * alphaScale);
        String title = I18n.format("gui.chestcavity.score_summary");
        int padding = 10;
        int lineSpacing = 12;

        int maxNameWidth = 0;
        int maxValWidth = 0;
        for (Map.Entry<String, Float> entry : validScores) {
            int nameWidth = fontRenderer.getStringWidth(AbilityWheelText.getScoreName(entry.getKey()));
            int valueWidth = fontRenderer.getStringWidth(String.format("%.1f", entry.getValue()));
            if (nameWidth > maxNameWidth) {
                maxNameWidth = nameWidth;
            }
            if (valueWidth > maxValWidth) {
                maxValWidth = valueWidth;
            }
        }

        int columnWidth = maxNameWidth + maxValWidth + 15;
        int minColumnWidth = fontRenderer.getStringWidth(title) + 20;
        if (columnWidth < minColumnWidth) {
            columnWidth = minColumnWidth;
        }

        PanelLayout layout = fitPanel(resolution, centerX, centerY, validScores.size(), padding, lineSpacing, columnWidth);

        GlStateManager.pushMatrix();
        GlStateManager.scale(layout.scale, layout.scale, 1.0F);

        Gui.drawRect(layout.startX, layout.startY,
                layout.startX + layout.panelWidth, layout.startY + layout.panelHeight,
                (bgAlpha << 24) | 0x1A1A1E);

        AbilityWheelRenderer.drawCenteredStringWithAlpha(fontRenderer, title,
                layout.startX + layout.panelWidth / 2, layout.startY + padding, 0xFFD700, alphaScale);

        int curX = layout.startX + padding;
        int curY = layout.startY + padding + layout.titleSpace;
        int rowCount = 0;

        for (Map.Entry<String, Float> entry : validScores) {
            String name = AbilityWheelText.getScoreName(entry.getKey());
            String value = String.format("%.1f", entry.getValue());

            int colorName = 0xCCCCCC;
            int colorValue = getScoreValueColor(entry.getKey(), entry.getValue(), type);

            AbilityWheelRenderer.drawStringWithAlpha(fontRenderer, name, curX, curY, colorName, alphaScale);
            AbilityWheelRenderer.drawStringWithAlpha(fontRenderer, value,
                    curX + columnWidth - fontRenderer.getStringWidth(value) - 10, curY, colorValue, alphaScale);

            curY += lineSpacing;
            rowCount++;
            if (rowCount >= layout.maxRowsPerCol) {
                rowCount = 0;
                curX += columnWidth;
                curY = layout.startY + padding + layout.titleSpace;
            }
        }

        GlStateManager.popMatrix();
    }

    /**
     * 过滤出非零或与默认基准存在差异的有效分数项（保留负分及缺失的默认 vital 分数）。
     *
     * @param chestCavity 当前胸腔数据。
     * @param type 当前胸腔类型。
     * @return 可展示的分数列表。
     */
    private static List<Map.Entry<String, Float>> getValidScores(IChestCavity chestCavity, ChestCavityType type) {
        Map<String, Float> rawScores = chestCavity.getOrganScores();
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
        List<Map.Entry<String, Float>> validScores = new ArrayList<Map.Entry<String, Float>>(merged.size());
        for (Map.Entry<String, Float> entry : merged.entrySet()) {
            validScores.add(new AbstractMap.SimpleImmutableEntry<String, Float>(entry.getKey(), entry.getValue()));
        }
        return validScores;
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
     *
     * @param resolution 当前缩放分辨率。
     * @param centerX 轮盘中心 X。
     * @param centerY 轮盘中心 Y。
     * @param scoreCount 分数条目数量。
     * @param padding 面板内边距。
     * @param lineSpacing 行间距。
     * @param columnWidth 列宽。
     * @return 计算好的面板布局。
     */
    private static PanelLayout fitPanel(ScaledResolution resolution, int centerX, int centerY,
                                        int scoreCount, int padding, int lineSpacing, int columnWidth) {
        int titleSpace = 20;
        PanelLayout layout = new PanelLayout();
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

    /**
     * 负责决定分数摘要中各条目的排序顺序。
     */
    private static final class ScoreEntryComparator implements Comparator<Map.Entry<String, Float>> {
        /**
         * 比较两个分数项的显示顺序。
         *
         * @param a 分数项 A。
         * @param b 分数项 B。
         * @return 排序结果。
         */
        @Override
        public int compare(Map.Entry<String, Float> a, Map.Entry<String, Float> b) {
            boolean activeA = ACTIVE_ABILITIES.contains(a.getKey());
            boolean activeB = ACTIVE_ABILITIES.contains(b.getKey());
            if (activeA != activeB) {
                return activeA ? 1 : -1;
            }

            int indexA = SCORE_ORDER.indexOf(a.getKey());
            int indexB = SCORE_ORDER.indexOf(b.getKey());
            if (indexA == -1) {
                indexA = 999;
            }
            if (indexB == -1) {
                indexB = 999;
            }
            if (indexA != indexB) {
                return Integer.compare(indexA, indexB);
            }

            return AbilityWheelText.getScoreName(a.getKey()).compareTo(AbilityWheelText.getScoreName(b.getKey()));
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

        /**
         * 写入布局结果并返回当前对象，便于链式返回。
         *
         * @param scale 缩放比例。
         * @param panelWidth 面板宽度。
         * @param panelHeight 面板高度。
         * @param startX 面板起始 X。
         * @param startY 面板起始 Y。
         * @param maxRowsPerCol 每列最大行数。
         * @return 当前布局对象。
         */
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
