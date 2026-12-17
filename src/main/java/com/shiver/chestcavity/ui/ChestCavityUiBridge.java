package com.shiver.chestcavity.ui;

import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.shiver.chestcavity.capability.ChestCavityHelper;
import com.shiver.chestcavity.capability.IChestCavity;
import com.shiver.chestcavity.network.ChestCavityNetwork;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * 连接游戏逻辑与胸腔界面工厂的桥接层。
 */
public final class ChestCavityUiBridge {

    public static final String FACTORY_ID = com.shiver.chestcavity.Tags.MOD_ID + ":chest_cavity";
    public static final String PANEL_ID = "chest_cavity";
    public static final int DEFAULT_CHEST_CAVITY_SLOTS = 27;
    public static final int DEFAULT_SLOTS_PER_ROW = 9;
    public static final int DEFAULT_ROWS = 3;
    public static final int CHEST_CAVITY_SLOTS = DEFAULT_CHEST_CAVITY_SLOTS;
    public static final int SLOTS_PER_ROW = DEFAULT_SLOTS_PER_ROW;
    public static final double MAX_INTERACT_DISTANCE_SQ = 64.0D;

    private static final ThreadLocal<Integer> SLOT_CALLBACK_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final List<WeakReference<EntityLivingBase>> PENDING_CLOSE_TARGETS = new ArrayList<>();

    private ChestCavityUiBridge() {
    }

    public static void beginSlotCallback() {
        SLOT_CALLBACK_DEPTH.set(SLOT_CALLBACK_DEPTH.get() + 1);
    }

    public static void endSlotCallback() {
        int next = SLOT_CALLBACK_DEPTH.get() - 1;
        if (next <= 0) {
            SLOT_CALLBACK_DEPTH.remove();
        } else {
            SLOT_CALLBACK_DEPTH.set(next);
        }
    }

    /**
     * 在服务端 tick 末尾刷新延迟关闭队列（避免在槽位点击回调内同步关窗触发容器重入）。
     */
    public static void flushPendingCloses() {
        if (PENDING_CLOSE_TARGETS.isEmpty()) {
            return;
        }
        List<WeakReference<EntityLivingBase>> snapshot = new ArrayList<>(PENDING_CLOSE_TARGETS);
        PENDING_CLOSE_TARGETS.clear();
        for (WeakReference<EntityLivingBase> ref : snapshot) {
            EntityLivingBase target = ref.get();
            if (target != null) {
                closeViewersImmediately(target);
            }
        }
    }

    /**
     * 在服务端关闭当前正在查看指定目标实体的胸腔界面。
     * 若处于槽位回调重入期间，则安全延迟到本 tick 末尾关闭。
     *
     * @param target 目标实体。
     */
    public static void closeViewers(EntityLivingBase target) {
        if (target == null || target.world == null || target.world.isRemote) {
            return;
        }
        if (SLOT_CALLBACK_DEPTH.get() > 0) {
            PENDING_CLOSE_TARGETS.add(new WeakReference<>(target));
            return;
        }
        closeViewersImmediately(target);
    }

    private static void closeViewersImmediately(EntityLivingBase target) {
        if (target == null || target.world == null || target.world.isRemote) {
            return;
        }
        // 当前容器就是会话状态，正常关窗或离线后不再匹配。
        for (EntityPlayer player : new ArrayList<>(target.world.playerEntities)) {
            if (!(player.openContainer instanceof ModularContainer)) {
                continue;
            }
            GuiData data = ((ModularContainer) player.openContainer).getGuiData();
            if (data instanceof ChestCavityGuiData
                    && ((ChestCavityGuiData) data).getTargetEntityId() == target.getEntityId()) {
                player.closeScreen();
            }
        }
    }

    /**
     * 判断玩家是否仍满足保持胸腔界面开启的条件。
     *
     * @param player 交互玩家。
     * @param data 当前界面同步数据。
     * @return `true` 表示界面可以继续保持开启。
     */
    public static boolean canKeepOpen(EntityPlayer player, ChestCavityGuiData data) {
        if (player == null || data == null || !player.isEntityAlive() || player.isSpectator()) {
            return false;
        }
        EntityLivingBase target = data.getTarget();
        if (target == null || !target.isEntityAlive() || player.world != target.world) {
            return false;
        }
        if (player.getDistanceSq(target) > MAX_INTERACT_DISTANCE_SQ) {
            return false;
        }
        if (!target.getItemStackFromSlot(EntityEquipmentSlot.CHEST).isEmpty()) {
            return false;
        }
        IChestCavity chestCavity = ChestCavityHelper.getOrNull(target);
        if (chestCavity == null || !chestCavity.isOpened()) {
            return false;
        }
        if (data.getColumns() != chestCavity.getColumns() || data.getRows() != chestCavity.getRows()) {
            return false;
        }
        return ChestCavityHelper.hasAssignedChestCavityType(chestCavity) || chestCavity.hasCustomDimensions();
    }

    /**
     * 为指定玩家打开目标实体的胸腔界面。
     *
     * @param player 发起打开请求的玩家。
     * @param target 要查看的目标实体。
     * @return `true` 表示界面成功打开。
     */
    public static boolean open(EntityPlayerMP player, EntityLivingBase target) {
        if (player == null || target == null || player.world.isRemote) {
            return false;
        }

        IChestCavity chestCavity = ChestCavityHelper.getOrNull(target);
        int columns = chestCavity != null ? chestCavity.getColumns() : DEFAULT_SLOTS_PER_ROW;
        int rows = chestCavity != null ? chestCavity.getRows() : DEFAULT_ROWS;
        if (chestCavity != null) {
            chestCavity.ensureSlotCount(columns * rows);
        }

        ChestCavityGuiData data = new ChestCavityGuiData(player, target.getEntityId(), columns, rows);
        if (!canKeepOpen(player, data)) {
            return false;
        }

        // 开窗前向打开者下发目标最新胸腔数据，确保客户端维度与槽位一致
        ChestCavityNetwork.sendChestCavitySyncTo(target, player);
        ChestCavityGuiFactory.open(player, data);
        return true;
    }
}
