package com.shiver.chestcavity.client.abilitywheel;

import com.shiver.chestcavity.client.CCKeyBindings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * 负责能力轮盘的整体输入状态与 HUD 渲染流程。
 */
@SideOnly(Side.CLIENT)
public final class CCAbilityWheel {

    private static final AbilityWheelState STATE = new AbilityWheelState();

    private final AbilityWheelRenderer wheelRenderer = new AbilityWheelRenderer();
    private final ScoreSummaryRenderer scoreSummaryRenderer = new ScoreSummaryRenderer();

    /**
     * 返回当前轮盘选中的能力标识（自动同步当前可用技能列表与默认选中项）。
     *
     * @return 当前选中的能力标识；若玩家当前无可用主动能力则返回 `null`。
     */
    public static String getSelectedAbility() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null && minecraft.player != null) {
            List<String> availableAbilities = AbilityWheelAbilities.getAvailableAbilities(minecraft);
            STATE.ensureSelectedAbilityAvailable(availableAbilities);
        }
        return STATE.getSelectedAbility();
    }

    /**
     * 在客户端断开连接或切换世界时彻底重置轮盘状态，避免状态泄漏与鼠标脱焦。
     */
    public static void resetState() {
        STATE.reset(Minecraft.getMinecraft());
    }

    /**
     * 在游戏 HUD 渲染阶段绘制能力轮盘和分数摘要。
     *
     * @param event Forge HUD 渲染事件。
     */
    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }

        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.player == null || minecraft.currentScreen != null || minecraft.gameSettings.showDebugInfo) {
            STATE.close(minecraft);
            return;
        }

        if (!CCKeyBindings.abilityWheel.isKeyDown()) {
            STATE.close(minecraft);
            return;
        }

        ScaledResolution resolution = event.getResolution();
        int centerX = resolution.getScaledWidth() / 2;
        int centerY = resolution.getScaledHeight() / 2;
        List<String> availableAbilities = AbilityWheelAbilities.getAvailableAbilities(minecraft);
        STATE.ensureSelectedAbilityAvailable(availableAbilities);

        if (!STATE.wasOpenLastFrame()) {
            if (minecraft.currentScreen == null) {
                minecraft.mouseHelper.ungrabMouseCursor();
                minecraft.inGameHasFocus = false;
            }
            STATE.open(availableAbilities);
        } else {
            AbilityWheelLayout.updatePointerAbsolute(STATE, minecraft, resolution, centerX, centerY);
        }

        STATE.updateAnimations(availableAbilities);
        double alphaScale = STATE.getAlphaScale();

        if (availableAbilities.isEmpty()) {
            STATE.setSelectedAbility(null);
            wheelRenderer.drawEmpty(minecraft, centerX, centerY, alphaScale);
            scoreSummaryRenderer.draw(minecraft.fontRenderer, centerX, centerY, minecraft, resolution, alphaScale);
            return;
        }

        STATE.setHoveredAbility(AbilityWheelLayout.getAbilityAtPointer(STATE, availableAbilities));
        STATE.selectHoveredAbilityOnClick();

        wheelRenderer.drawAbilities(minecraft, centerX, centerY, availableAbilities, STATE, alphaScale);
        scoreSummaryRenderer.draw(minecraft.fontRenderer, centerX, centerY, minecraft, resolution, alphaScale);
    }
}
