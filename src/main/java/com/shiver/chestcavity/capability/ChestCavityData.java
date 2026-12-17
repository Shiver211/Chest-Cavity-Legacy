package com.shiver.chestcavity.capability;

import com.shiver.chestcavity.chest.types.ChestCavityType;
import com.shiver.chestcavity.data.DataLoaders;
import com.shiver.chestcavity.network.ChestCavityNetwork;
import com.shiver.chestcavity.organ.OrganLifecycleController;
import com.shiver.chestcavity.ui.ChestCavityUiBridge;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;

/**
 * 胸腔能力的默认数据实现，负责保存器官槽位、器官分数和运行期状态。
 */
public class ChestCavityData implements IChestCavity {

    public static final int DEFAULT_SLOT_COUNT = 27;
    public static final int MAX_COLUMNS = 18;
    public static final int MAX_ROWS = 12;
    public static final int MAX_SLOT_COUNT = MAX_COLUMNS * MAX_ROWS;
    public static final int MAX_PROJECTILE_QUEUE_SIZE = 32;

    private EntityLivingBase owner;
    private boolean opened;
    private UUID compatibilityId = UUID.randomUUID();
    private NonNullList<ItemStack> organs = NonNullList.withSize(DEFAULT_SLOT_COUNT, ItemStack.EMPTY);
    private NonNullList<ItemStack> unmodifiableOrgans = new UnmodifiableNonNullList<>(organs, ItemStack.EMPTY);
    private final Map<String, Float> organScores = new HashMap<>();
    private final Map<String, Float> unmodifiableOrganScores = java.util.Collections.unmodifiableMap(organScores);
    private final Map<String, Float> oldOrganScores = new HashMap<>();
    private final Map<String, Float> unmodifiableOldOrganScores = java.util.Collections.unmodifiableMap(oldOrganScores);
    private final IItemHandlerModifiable organInventory = new OrganItemHandler();

    private int customColumns = -1;
    private int customRows = -1;
    private int heartBleedTimer;
    private int bloodPoisonTimer;
    private int liverTimer;
    private float metabolismRemainder;
    private float lungRemainder;
    private float exhaleRemainder;
    private int furnaceProgress;
    private int photosynthesisProgress;
    private int connectedCrystalId = -1;
    private transient int connectedCrystalDimension = Integer.MIN_VALUE;
    private transient BlockPos connectedCrystalPos;
    private transient WeakReference<EntityEnderCrystal> connectedCrystalRef;
    private transient final List<ItemStack> pendingRespawnReturns = new ArrayList<>();
    private final Queue<String> projectileQueue = new LinkedList<>();
    private final Map<String, Integer> abilityCooldowns = new HashMap<>();
    private boolean scoresDirty = true;
    private boolean scoreChanges = true;
    private int cleanDataVersion = -1;
    private boolean attributeModifiersDirty = true;
    private int lastAttributeRefreshTick = Integer.MIN_VALUE;
    private transient ChestCavityType cachedAssignedType;
    private transient ChestCavityType cachedType;
    private transient String cachedDefaultTypeId;
    private transient int cachedTypeVersion = -1;

    @Override
    public EntityLivingBase getOwner() {
        return owner;
    }

    @Override
    public void setOwner(EntityLivingBase owner) {
        if (this.owner == owner) {
            return;
        }
        this.owner = owner;
        invalidateTypeCache();
        if (owner != null) {
            if (compatibilityId == null) {
                compatibilityId = owner.getUniqueID();
            }
            if (!hasCustomDimensions()) {
                ChestCavityType type = ChestCavityHelper.getChestCavityType(this);
                if (type != null) {
                    ensureSlotCount(type.getSlotCount());
                }
            }
        }
    }

    public void invalidateTypeCache() {
        cachedTypeVersion = -1;
        cachedAssignedType = null;
        cachedType = null;
        cachedDefaultTypeId = null;
    }

    public boolean hasTypeCacheForVersion(int dataVersion) {
        return cachedTypeVersion == dataVersion;
    }

    public ChestCavityType getCachedAssignedType(int dataVersion) {
        return cachedTypeVersion == dataVersion ? cachedAssignedType : null;
    }

    public ChestCavityType getCachedType(int dataVersion, String defaultTypeId) {
        if (cachedTypeVersion == dataVersion
                && (cachedAssignedType != null || java.util.Objects.equals(cachedDefaultTypeId, defaultTypeId))) {
            return cachedType;
        }
        return null;
    }

    public void updateTypeCache(int dataVersion, String defaultTypeId, ChestCavityType assignedType, ChestCavityType resolvedType) {
        this.cachedTypeVersion = dataVersion;
        this.cachedDefaultTypeId = defaultTypeId;
        this.cachedAssignedType = assignedType;
        this.cachedType = resolvedType;
    }

    /**
     * 调整胸腔槽位容量。扩容时填充空物品，缩容时保留前序物品（已打开胸腔时或持有者为玩家时，若存在多余物品且处于服务端则安全掉落）。
     *
     * @param newSize 目标槽位数量。
     */
    @Override
    public void setSlotCount(int newSize) {
        newSize = clampSlotCount(newSize);
        if (organs.size() == newSize) {
            return;
        }
        ChestCavityUiBridge.closeViewers(owner);
        NonNullList<ItemStack> newOrgans = NonNullList.withSize(newSize, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(organs.size(), newSize); i++) {
            newOrgans.set(i, organs.get(i));
        }
        if (newSize < organs.size() && (opened || owner instanceof net.minecraft.entity.player.EntityPlayer) && owner != null && owner.world != null && !owner.world.isRemote) {
            for (int i = newSize; i < organs.size(); i++) {
                ItemStack overflow = organs.get(i);
                if (!overflow.isEmpty()) {
                    owner.entityDropItem(overflow.copy(), 0.0F);
                }
            }
        }
        this.organs = newOrgans;
        this.unmodifiableOrgans = new UnmodifiableNonNullList<>(this.organs, ItemStack.EMPTY);
        markScoresDirty();
    }

    /**
     * 静默对齐槽位容量（用于反序列化或客户端打开动态胸腔时对齐容量），不触发掉落也不关闭界面。
     *
     * @param newSize 目标槽位数量。
     * @param preserveExisting 是否保留原有槽位物品。
     */
    public void alignSlotCountSilently(int newSize, boolean preserveExisting) {
        newSize = clampSlotCount(newSize);
        if (organs.size() == newSize) {
            if (!preserveExisting) {
                organs.clear();
            }
            return;
        }
        NonNullList<ItemStack> newOrgans = NonNullList.withSize(newSize, ItemStack.EMPTY);
        if (preserveExisting) {
            for (int i = 0; i < Math.min(organs.size(), newSize); i++) {
                newOrgans.set(i, organs.get(i));
            }
        }
        this.organs = newOrgans;
        this.unmodifiableOrgans = new UnmodifiableNonNullList<>(this.organs, ItemStack.EMPTY);
    }

    private static int clampSlotCount(int newSize) {
        if (newSize <= 0) {
            return DEFAULT_SLOT_COUNT;
        }
        return Math.min(newSize, MAX_SLOT_COUNT);
    }

    @Override
    public int getColumns() {
        if (customColumns > 0) {
            return customColumns;
        }
        ChestCavityType type = ChestCavityHelper.getChestCavityType(this);
        return type != null ? type.getColumns() : 9;
    }

    @Override
    public int getRows() {
        if (customRows > 0) {
            return customRows;
        }
        ChestCavityType type = ChestCavityHelper.getChestCavityType(this);
        return type != null ? type.getRows() : 3;
    }

    @Override
    public boolean hasCustomDimensions() {
        return customColumns > 0 && customRows > 0;
    }

    @Override
    public void setDimensions(int columns, int rows) {
        if (columns <= 0 || rows <= 0) {
            resetDimensions();
            return;
        }
        int oldColumns = getColumns();
        int oldRows = getRows();
        int clampedColumns = Math.min(columns, MAX_COLUMNS);
        int clampedRows = Math.min(rows, MAX_ROWS);
        boolean dimensionsChanged = oldColumns != clampedColumns || oldRows != clampedRows
                || this.customColumns != clampedColumns || this.customRows != clampedRows;
        this.customColumns = clampedColumns;
        this.customRows = clampedRows;
        setSlotCount(clampedColumns * clampedRows);
        if (dimensionsChanged) {
            if (oldColumns != clampedColumns || oldRows != clampedRows) {
                ChestCavityUiBridge.closeViewers(owner);
            }
            markScoresDirty();
            if (owner != null && owner.world != null && !owner.world.isRemote) {
                ChestCavityHelper.recalculateOrganScores(this);
                if (!OrganLifecycleController.applyAndSyncScoreChangesAndReport(this)) {
                    ChestCavityNetwork.sendChestCavitySync(owner);
                }
            }
        }
    }

    @Override
    public void resetDimensions() {
        boolean hadCustom = hasCustomDimensions();
        int oldColumns = getColumns();
        int oldRows = getRows();
        this.customColumns = -1;
        this.customRows = -1;
        ChestCavityType type = ChestCavityHelper.getChestCavityType(this);
        int targetSize = type != null ? type.getSlotCount() : DEFAULT_SLOT_COUNT;
        setSlotCount(targetSize);
        int newColumns = getColumns();
        int newRows = getRows();
        if (hadCustom || oldColumns != newColumns || oldRows != newRows) {
            if (oldColumns != newColumns || oldRows != newRows) {
                ChestCavityUiBridge.closeViewers(owner);
            }
            markScoresDirty();
            if (owner != null && owner.world != null && !owner.world.isRemote) {
                ChestCavityHelper.recalculateOrganScores(this);
                if (!OrganLifecycleController.applyAndSyncScoreChangesAndReport(this)) {
                    ChestCavityNetwork.sendChestCavitySync(owner);
                }
            }
        }
    }

    /**
     * 确保当前槽位容量至少为目标大小，或与指定胸腔类型大小一致。
     *
     * @param targetSize 目标槽位数量。
     */
    public void ensureSlotCount(int targetSize) {
        if (targetSize > 0 && targetSize != organs.size()) {
            setSlotCount(targetSize);
        }
    }

    @Override
    public boolean isOpened() {
        return opened;
    }

    @Override
    public void setOpened(boolean opened) {
        this.opened = opened;
    }

    @Override
    public UUID getCompatibilityId() {
        if (compatibilityId == null) {
            compatibilityId = owner == null ? UUID.randomUUID() : owner.getUniqueID();
        }
        return compatibilityId;
    }

    @Override
    public void setCompatibilityId(UUID compatibilityId) {
        this.compatibilityId = compatibilityId;
    }

    @Override
    public int getSlotCount() {
        return organs.size();
    }

    @Override
    public NonNullList<ItemStack> getOrgans() {
        return unmodifiableOrgans;
    }

    @Override
    public IItemHandlerModifiable getOrganInventory() {
        return organInventory;
    }

    @Override
    public ItemStack getOrgan(int slot) {
        if (slot < 0 || slot >= organs.size()) {
            return ItemStack.EMPTY;
        }
        return organs.get(slot);
    }

    @Override
    public void setOrgan(int slot, ItemStack stack) {
        setOrganInternal(slot, stack, true);
    }

    @Override
    public void setOrganRaw(int slot, ItemStack stack) {
        setOrganInternal(slot, stack, false);
    }

    /**
     * 返回当前生效的全部器官分数的只读视图。
     *
     * @return 只读器官分数字典。
     */
    @Override
    public Map<String, Float> getOrganScores() {
        return unmodifiableOrganScores;
    }

    @Override
    public Map<String, Float> getOrganScoresView() {
        return unmodifiableOrganScores;
    }

    /**
     * 返回上一次同步或结算时保存的器官分数的只读视图。
     *
     * @return 旧器官分数字典只读视图。
     */
    @Override
    public Map<String, Float> getOldOrganScores() {
        return unmodifiableOldOrganScores;
    }

    @Override
    public Map<String, Float> getOldOrganScoresView() {
        return unmodifiableOldOrganScores;
    }

    /**
     * 返回指定分数项当前的器官分值。
     *
     * @param id 分数标识。
     * @return 当前分值。
     */
    @Override
    public float getOrganScore(String id) {
        if (id == null) {
            return 0.0F;
        }
        Float value = organScores.get(id);
        return value == null ? 0.0F : value;
    }

    /**
     * 返回指定分数项旧快照中的器官分值。
     *
     * @param id 分数标识。
     * @return 旧分值。
     */
    @Override
    public float getOldOrganScore(String id) {
        if (id == null) {
            return 0.0F;
        }
        Float value = oldOrganScores.get(id);
        return value == null ? 0.0F : value;
    }

    /**
     * 直接设置指定分数项的器官分值（不会标脏触发下一 tick 从槽位重算覆盖）。
     *
     * @param id 分数标识。
     * @param value 要写入的分值。
     */
    @Override
    public void setOrganScore(String id, float value) {
        if (id == null || Float.isNaN(value) || Float.isInfinite(value)) {
            return;
        }
        if (owner != null && needsScoreRecalculation(DataLoaders.getDataVersion())) {
            ChestCavityHelper.recalculateOrganScores(this);
        }
        organScores.put(id, value);
        scoreChanges = true;
        attributeModifiersDirty = true;
        scoresDirty = false;
        cleanDataVersion = DataLoaders.getDataVersion();
    }

    /**
     * 为指定分数项累加器官分值。
     *
     * @param id 分数标识。
     * @param value 要累加的分值。
     */
    @Override
    public void addOrganScore(String id, float value) {
        if (id == null || Float.isNaN(value) || Float.isInfinite(value)) {
            return;
        }
        if (owner != null && needsScoreRecalculation(DataLoaders.getDataVersion())) {
            ChestCavityHelper.recalculateOrganScores(this);
        }
        setOrganScore(id, getOrganScore(id) + value);
    }

    /**
     * 清空当前已计算的全部器官分数。
     */
    @Override
    public void clearOrganScores() {
        organScores.clear();
        scoreChanges = !oldOrganScores.isEmpty();
        attributeModifiersDirty = true;
        scoresDirty = false;
        cleanDataVersion = DataLoaders.getDataVersion();
    }

    /**
     * 用新的分数字典整体替换当前器官分数。
     *
     * @param scores 新的器官分数字典。
     */
    @Override
    public void replaceOrganScores(Map<String, Float> scores) {
        organScores.clear();
        if (scores != null && !scores.isEmpty()) {
            organScores.putAll(scores);
        }
        scoreChanges = !oldOrganScores.equals(organScores);
        attributeModifiersDirty = true;
    }

    /**
     * 将当前器官分数复制到旧分数快照中。
     */
    @Override
    public void copyCurrentScoresToOld() {
        oldOrganScores.clear();
        oldOrganScores.putAll(organScores);
        scoreChanges = false;
    }

    /**
     * 判断当前器官分数是否相对于旧快照发生了变化。
     *
     * @return `true` 表示分数已变化。
     */
    @Override
    public boolean hasScoreChanges() {
        return scoreChanges;
    }

    /**
     * 返回无心脏出血效果使用的累计计时器。
     *
     * @return 心脏出血计时器。
     */
    @Override
    public int getHeartBleedTimer() {
        return heartBleedTimer;
    }

    /**
     * 设置无心脏出血效果使用的累计计时器。
     *
     * @param value 新的计时值。
     */
    @Override
    public void setHeartBleedTimer(int value) {
        heartBleedTimer = value;
    }

    /**
     * 返回过滤不足导致血液中毒的累计计时器。
     *
     * @return 血液中毒计时器。
     */
    @Override
    public int getBloodPoisonTimer() {
        return bloodPoisonTimer;
    }

    /**
     * 设置过滤不足导致血液中毒的累计计时器。
     *
     * @param value 新的计时值。
     */
    @Override
    public void setBloodPoisonTimer(int value) {
        bloodPoisonTimer = value;
    }

    /**
     * 返回与肝脏逻辑共用的计时器。
     *
     * @return 肝脏计时器。
     */
    @Override
    public int getLiverTimer() {
        return liverTimer;
    }

    /**
     * 设置与肝脏逻辑共用的计时器。
     *
     * @param value 新的计时值。
     */
    @Override
    public void setLiverTimer(int value) {
        liverTimer = value;
    }

    /**
     * 返回代谢计算中保留下来的小数余量。
     *
     * @return 代谢余量。
     */
    @Override
    public float getMetabolismRemainder() {
        return metabolismRemainder;
    }

    /**
     * 设置代谢计算中保留下来的小数余量。
     *
     * @param value 代谢余量。
     */
    @Override
    public void setMetabolismRemainder(float value) {
        metabolismRemainder = value;
    }

    /**
     * 返回呼吸计算中保留下来的小数余量。
     *
     * @return 呼吸余量。
     */
    @Override
    public float getLungRemainder() {
        return lungRemainder;
    }

    /**
     * 设置呼吸计算中保留下来的小数余量。
     *
     * @param value 呼吸余量。
     */
    @Override
    public void setLungRemainder(float value) {
        lungRemainder = value;
    }

    @Override
    public float getExhaleRemainder() {
        return exhaleRemainder;
    }

    @Override
    public void setExhaleRemainder(float value) {
        exhaleRemainder = value;
    }

    /**
     * 返回内置熔炉能力当前累计的进度。
     *
     * @return 熔炉进度。
     */
    @Override
    public int getFurnaceProgress() {
        return furnaceProgress;
    }

    /**
     * 设置内置熔炉能力当前累计的进度。
     *
     * @param value 熔炉进度。
     */
    @Override
    public void setFurnaceProgress(int value) {
        furnaceProgress = value;
    }

    /**
     * 返回光合作用能力当前累计的进度。
     *
     * @return 光合作用进度。
     */
    @Override
    public int getPhotosynthesisProgress() {
        return photosynthesisProgress;
    }

    /**
     * 设置光合作用能力当前累计的进度。
     *
     * @param value 光合作用进度。
     */
    @Override
    public void setPhotosynthesisProgress(int value) {
        photosynthesisProgress = value;
    }

    /**
     * 返回当前连接的末地水晶实体 ID。
     *
     * @return 末地水晶实体 ID。
     */
    @Override
    public int getConnectedCrystalId() {
        return connectedCrystalId;
    }

    /**
     * 设置当前连接的末地水晶实体 ID。
     *
     * @param entityId 末地水晶实体 ID。
     */
    @Override
    public void setConnectedCrystalId(int entityId) {
        connectedCrystalId = entityId;
        if (entityId < 0) {
            connectedCrystalDimension = Integer.MIN_VALUE;
            connectedCrystalPos = null;
            connectedCrystalRef = null;
        }
    }

    /**
     * 记录当前连接的末地水晶实体引用、所属维度及坐标，用于区分水晶被毁与卸载/跨维度。
     *
     * @param crystal 当前连接的末地水晶；传入 `null` 表示断开连接。
     */
    public void setConnectedCrystal(EntityEnderCrystal crystal) {
        if (crystal == null) {
            setConnectedCrystalId(-1);
            return;
        }
        this.connectedCrystalId = crystal.getEntityId();
        this.connectedCrystalDimension = crystal.dimension;
        this.connectedCrystalPos = crystal.getPosition();
        this.connectedCrystalRef = new WeakReference<>(crystal);
    }

    public int getConnectedCrystalDimension() {
        return connectedCrystalDimension;
    }

    public BlockPos getConnectedCrystalPos() {
        return connectedCrystalPos;
    }

    public EntityEnderCrystal getConnectedCrystalRef() {
        return connectedCrystalRef == null ? null : connectedCrystalRef.get();
    }

    public void addPendingRespawnReturn(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) {
            pendingRespawnReturns.add(stack.copy());
        }
    }

    public boolean hasPendingRespawnReturns() {
        return !pendingRespawnReturns.isEmpty();
    }

    public List<ItemStack> drainPendingRespawnReturns() {
        if (pendingRespawnReturns.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<ItemStack> result = new ArrayList<>(pendingRespawnReturns);
        pendingRespawnReturns.clear();
        return result;
    }

    /**
     * 将等待发射的投射物能力加入队列。
     *
     * @param abilityId 能力标识。
     */
    @Override
    public void enqueueProjectileAbility(String abilityId) {
        if (abilityId != null && projectileQueue.size() < MAX_PROJECTILE_QUEUE_SIZE) {
            projectileQueue.add(abilityId);
        }
    }

    /**
     * 取出一个等待发射的投射物能力标识。
     *
     * @return 队列头部的能力标识；如果没有则返回 `null`。
     */
    @Override
    public String pollProjectileAbility() {
        return projectileQueue.poll();
    }

    /**
     * 清空等待发射的投射物能力队列。
     */
    @Override
    public void clearProjectileQueue() {
        projectileQueue.clear();
    }

    public boolean hasProjectileQueue() {
        return !projectileQueue.isEmpty();
    }

    public boolean hasAbilityCooldowns() {
        return !abilityCooldowns.isEmpty();
    }

    public boolean isAttributeModifiersDirty() {
        return attributeModifiersDirty;
    }

    @Override
    public int getAbilityCooldown(String abilityId) {
        if (abilityId == null || abilityCooldowns.isEmpty()) {
            return 0;
        }
        Integer remaining = abilityCooldowns.get(abilityId);
        return remaining == null || remaining <= 0 ? 0 : remaining;
    }

    @Override
    public void setAbilityCooldown(String abilityId, int ticks) {
        if (abilityId == null || abilityId.isEmpty()) {
            return;
        }
        if (ticks <= 0) {
            abilityCooldowns.remove(abilityId);
        } else {
            abilityCooldowns.put(abilityId, ticks);
        }
    }

    @Override
    public void tickAbilityCooldowns() {
        if (abilityCooldowns.isEmpty()) {
            return;
        }
        java.util.Iterator<Map.Entry<String, Integer>> it = abilityCooldowns.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Integer> entry = it.next();
            int next = entry.getValue() - 1;
            if (next <= 0) {
                it.remove();
            } else {
                entry.setValue(next);
            }
        }
    }

    /**
     * 从另一个胸腔数据实例复制全部状态。
     *
     * @param other 用作数据源的胸腔实例。
     */
    @Override
    public void copyFrom(IChestCavity other) {
        deserializeNBT(other.serializeNBT());
    }

    /**
     * 将当前胸腔数据序列化为 NBT。
     *
     * @return 序列化后的 NBT 数据。
     */
    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("Opened", opened);
        tag.setUniqueId("CompatibilityId", getCompatibilityId());
        tag.setInteger("HeartTimer", heartBleedTimer);
        tag.setInteger("KidneyTimer", bloodPoisonTimer);
        tag.setInteger("LiverTimer", liverTimer);
        tag.setFloat("MetabolismRemainder", metabolismRemainder);
        tag.setFloat("LungRemainder", lungRemainder);
        tag.setFloat("ExhaleRemainder", exhaleRemainder);
        tag.setInteger("FurnaceProgress", furnaceProgress);
        tag.setInteger("PhotosynthesisProgress", photosynthesisProgress);
        tag.setInteger("SlotCount", getSlotCount());
        if (hasCustomDimensions()) {
            tag.setInteger("CustomColumns", customColumns);
            tag.setInteger("CustomRows", customRows);
        }
        tag.setTag("Inventory", writeInventory());
        tag.setTag("OrganScores", writeScores(organScores));
        if (!abilityCooldowns.isEmpty()) {
            NBTTagCompound cooldownsTag = new NBTTagCompound();
            for (Map.Entry<String, Integer> entry : abilityCooldowns.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                    cooldownsTag.setInteger(entry.getKey(), entry.getValue());
                }
            }
            tag.setTag("AbilityCooldowns", cooldownsTag);
        }
        return tag;
    }

    /**
     * 仅序列化追踪客户端所需的轻量摘要字段（省略完整 27~54 格物品栏），用于广播同步与开始追踪。
     *
     * @return 轻量同步 NBT。
     */
    public NBTTagCompound serializeSummaryForTracking() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("SummaryOnly", true);
        tag.setBoolean("Opened", opened);
        tag.setUniqueId("CompatibilityId", getCompatibilityId());
        tag.setInteger("SlotCount", getSlotCount());
        if (hasCustomDimensions()) {
            tag.setInteger("CustomColumns", customColumns);
            tag.setInteger("CustomRows", customRows);
        }
        tag.setTag("OrganScores", writeScores(organScores));
        return tag;
    }

    /**
     * 从 NBT 中恢复当前胸腔数据。
     *
     * @param tag 序列化后的 NBT 数据。
     */
    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        deserializeInternal(tag, true);
    }

    /**
     * 从服务端同步包恢复胸腔数据，信任服务端下发的器官分数，避免客户端下一 tick 覆盖手动修改的分数。
     *
     * @param tag 服务端下发的 NBT 数据。
     */
    public void deserializeFromSync(NBTTagCompound tag) {
        deserializeInternal(tag, false);
    }

    private void deserializeInternal(NBTTagCompound tag, boolean markDirtyForRecalculation) {
        opened = tag.getBoolean("Opened");
        if (tag.hasKey("opened", Constants.NBT.TAG_BYTE)) {
            opened = tag.getBoolean("opened");
        }

        if (tag.hasKey("CompatibilityIdMost", Constants.NBT.TAG_LONG) && tag.hasKey("CompatibilityIdLeast", Constants.NBT.TAG_LONG)) {
            compatibilityId = tag.getUniqueId("CompatibilityId");
        } else if (tag.hasKey("compatibility_idMost", Constants.NBT.TAG_LONG) && tag.hasKey("compatibility_idLeast", Constants.NBT.TAG_LONG)) {
            compatibilityId = tag.getUniqueId("compatibility_id");
        }

        heartBleedTimer = readInt(tag, "HeartTimer", 0);
        bloodPoisonTimer = readInt(tag, "KidneyTimer", 0);
        liverTimer = readInt(tag, "LiverTimer", 0);
        metabolismRemainder = readFloat(tag, "MetabolismRemainder", 0.0F);
        lungRemainder = readFloat(tag, "LungRemainder", 0.0F);
        exhaleRemainder = readFloat(tag, "ExhaleRemainder", 0.0F);
        furnaceProgress = readInt(tag, "FurnaceProgress", 0);
        photosynthesisProgress = readInt(tag, "PhotosynthesisProgress", 0);

        int targetSlots = -1;
        if (tag.hasKey("CustomColumns", Constants.NBT.TAG_INT) && tag.hasKey("CustomRows", Constants.NBT.TAG_INT)) {
            int cols = tag.getInteger("CustomColumns");
            int rows = tag.getInteger("CustomRows");
            if (cols > 0 && rows > 0 && cols <= MAX_COLUMNS && rows <= MAX_ROWS) {
                customColumns = cols;
                customRows = rows;
                targetSlots = cols * rows;
            } else {
                customColumns = -1;
                customRows = -1;
            }
        } else {
            customColumns = -1;
            customRows = -1;
        }
        if (targetSlots <= 0) {
            if (tag.hasKey("SlotCount", Constants.NBT.TAG_INT)) {
                int savedSlots = tag.getInteger("SlotCount");
                if (savedSlots > 0 && savedSlots <= MAX_SLOT_COUNT) {
                    targetSlots = savedSlots;
                }
            }
            ChestCavityType type = owner != null ? ChestCavityHelper.getChestCavityType(this) : null;
            if (type != null) {
                targetSlots = type.getSlotCount();
            }
        }
        if (targetSlots <= 0) {
            targetSlots = DEFAULT_SLOT_COUNT;
        }
        boolean summaryOnly = tag.getBoolean("SummaryOnly");
        alignSlotCountSilently(targetSlots, summaryOnly);

        if (!summaryOnly) {
            // 按当前容量恢复，超出容量的存档器官直接丢弃。
            if (tag.hasKey("Inventory", Constants.NBT.TAG_LIST)) {
                readInventory(tag.getTagList("Inventory", Constants.NBT.TAG_COMPOUND));
            } else {
                organs.clear();
            }
        }

        organScores.clear();
        if (tag.hasKey("OrganScores", Constants.NBT.TAG_LIST)) {
            readScores(tag.getTagList("OrganScores", Constants.NBT.TAG_COMPOUND), organScores);
        }
        abilityCooldowns.clear();
        if (tag.hasKey("AbilityCooldowns", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound cooldownsTag = tag.getCompoundTag("AbilityCooldowns");
            for (String key : cooldownsTag.getKeySet()) {
                int remaining = cooldownsTag.getInteger(key);
                if (remaining > 0) {
                    abilityCooldowns.put(key, remaining);
                }
            }
        }
        copyCurrentScoresToOld();
        if (markDirtyForRecalculation) {
            markScoresDirty();
        } else {
            markScoresClean(DataLoaders.getDataVersion());
        }
    }

    /**
     * 判断当前器官分数是否需要按指定数据版本重新计算。
     *
     * @param dataVersion 当前已加载的数据版本。
     * @return `true` 表示需要重新计算。
     */
    public boolean needsScoreRecalculation(int dataVersion) {
        return scoresDirty || cleanDataVersion != dataVersion;
    }

    /**
     * 将器官分数和属性修正标记为脏状态。
     */
    public void markScoresDirty() {
        scoresDirty = true;
        attributeModifiersDirty = true;
        scoreChanges = true;
    }

    /**
     * 将器官分数标记为已清洁，并记录当前数据版本。
     *
     * @param dataVersion 本次分数对应的数据版本。
     */
    public void markScoresClean(int dataVersion) {
        scoresDirty = false;
        cleanDataVersion = dataVersion;
        attributeModifiersDirty = true;
    }

    /**
     * 强制标记属性修正需要重新刷新。
     */
    public void markAttributeModifiersDirty() {
        attributeModifiersDirty = true;
    }

    /**
     * 判断本 tick 是否应该刷新属性修正器。
     *
     * @param ticksExisted 实体当前已存在的 tick 数。
     * @param intervalTicks 两次强制刷新之间允许的最大间隔。
     * @return `true` 表示本次应刷新属性修正器。
     */
    public boolean shouldRefreshAttributeModifiers(int ticksExisted, int intervalTicks) {
        if (attributeModifiersDirty || lastAttributeRefreshTick == Integer.MIN_VALUE
                || ticksExisted < lastAttributeRefreshTick
                || ticksExisted - lastAttributeRefreshTick >= intervalTicks) {
            attributeModifiersDirty = false;
            lastAttributeRefreshTick = ticksExisted;
            return true;
        }
        return false;
    }

    /**
     * 从 NBT 中读取整数值，不存在时返回默认值。
     *
     * @param tag 来源 NBT。
     * @param key 键名。
     * @param fallback 默认值。
     * @return 读取到的整数值。
     */
    private int readInt(NBTTagCompound tag, String key, int fallback) {
        return tag.hasKey(key, Constants.NBT.TAG_INT) ? tag.getInteger(key) : fallback;
    }

    /**
     * 从 NBT 中读取浮点值，不存在时返回默认值。
     *
     * @param tag 来源 NBT。
     * @param key 键名。
     * @param fallback 默认值。
     * @return 读取到的浮点值。
     */
    private float readFloat(NBTTagCompound tag, String key, float fallback) {
        return tag.hasKey(key, Constants.NBT.TAG_FLOAT) ? tag.getFloat(key) : fallback;
    }

    /**
     * 将当前器官槽位写出为 NBT 列表。
     *
     * @return 序列化后的器官物品列表。
     */
    private NBTTagList writeInventory() {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < organs.size(); i++) {
            ItemStack stack = organs.get(i);
            if (!stack.isEmpty()) {
                NBTTagCompound stackTag = new NBTTagCompound();
                stackTag.setInteger("Slot", i);
                stack.writeToNBT(stackTag);
                list.appendTag(stackTag);
            }
        }
        return list;
    }

    /**
     * 从 NBT 列表恢复器官槽位内容。
     *
     * @param list 序列化后的器官物品列表。
     */
    private void readInventory(NBTTagList list) {
        organs.clear();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound stackTag = list.getCompoundTagAt(i);
            int slot = stackTag.hasKey("Slot", 99) ? stackTag.getInteger("Slot") : (stackTag.getByte("Slot") & 255);
            if (slot >= 0 && slot < organs.size()) {
                organs.set(slot, new ItemStack(stackTag));
            }
        }
    }

    /**
     * 将器官分数字典写出为 NBT 列表。
     *
     * @param scores 要写出的分数字典。
     * @return 序列化后的分数列表。
     */
    private NBTTagList writeScores(Map<String, Float> scores) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, Float> entry : scores.entrySet()) {
            NBTTagCompound scoreTag = new NBTTagCompound();
            scoreTag.setString("Id", entry.getKey());
            scoreTag.setFloat("Value", entry.getValue());
            list.appendTag(scoreTag);
        }
        return list;
    }

    /**
     * 从 NBT 列表恢复器官分数字典。
     *
     * @param list 序列化后的分数列表。
     * @param scores 要写入的分数字典。
     */
    private void readScores(NBTTagList list, Map<String, Float> scores) {
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound scoreTag = list.getCompoundTagAt(i);
            scores.put(scoreTag.getString("Id"), scoreTag.getFloat("Value"));
        }
    }

    /**
     * 在内部设置指定槽位中的器官，并按需触发重算。
     *
     * @param slot 槽位索引。
     * @param stack 要放入的器官物品。
     * @param recalculate 是否立刻重算器官分数。
     */
    private void setOrganInternal(int slot, ItemStack stack, boolean recalculate) {
        validateSlot(slot);
        organs.set(slot, stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        markScoresDirty();
        if (recalculate) {
            ChestCavityHelper.recalculateOrganScores(this);
            markScoresClean(DataLoaders.getDataVersion());
        }
    }

    /**
     * 校验槽位索引是否位于合法范围内。
     *
     * @param slot 要校验的槽位索引。
     */
    private void validateSlot(int slot) {
        if (slot < 0 || slot >= organs.size()) {
            throw new IndexOutOfBoundsException("Organ slot " + slot + " outside 0-" + (organs.size() - 1));
        }
    }

    /**
     * 将胸腔槽位包装为 Forge 物品栏接口，便于统一插入和提取器官。
     */
    private final class OrganItemHandler implements IItemHandlerModifiable {

        /**
         * 直接设置指定槽位中的物品，并触发胸腔分数刷新。
         *
         * @param slot 槽位索引。
         * @param stack 要放入的物品。
         */
        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            if (slot < 0 || slot >= organs.size()) {
                return;
            }
            if (ChestCavityHelper.isSlotForbidden(ChestCavityData.this, slot) && stack != null && !stack.isEmpty()) {
                return;
            }
            ChestCavityUiBridge.beginSlotCallback();
            try {
                ChestCavityHelper.setOrganAndRecalculate(ChestCavityData.this, slot, stack);
            } finally {
                ChestCavityUiBridge.endSlotCallback();
            }
        }

        /**
         * 返回该物品栏暴露出的槽位数量。
         *
         * @return 槽位数量。
         */
        @Override
        public int getSlots() {
            return getSlotCount();
        }

        /**
         * 返回指定槽位中的物品引用（遵循 Forge IItemHandler 契约）。
         *
         * @param slot 槽位索引。
         * @return 槽位中的物品。
         */
        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot < 0 || slot >= organs.size()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = organs.get(slot);
            return stack.isEmpty() ? ItemStack.EMPTY : stack;
        }

        /**
         * 尝试向指定槽位插入物品。
         *
         * @param slot 槽位索引。
         * @param stack 要插入的物品。
         * @param simulate 是否仅模拟插入。
         * @return 插入后剩余的物品。
         */
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot < 0 || slot >= organs.size()) {
                return stack;
            }
            if (stack == null || stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            if (!isItemValid(slot, stack)) {
                return stack;
            }

            ItemStack existing = organs.get(slot);
            int limit = Math.min(getSlotLimit(slot), stack.getMaxStackSize());
            if (!existing.isEmpty()) {
                if (!ItemStack.areItemsEqual(existing, stack) || !ItemStack.areItemStackTagsEqual(existing, stack)) {
                    return stack;
                }
                limit -= existing.getCount();
            }

            if (limit <= 0) {
                return stack;
            }

            int inserted = Math.min(limit, stack.getCount());
            if (!simulate) {
                ItemStack result = existing.isEmpty() ? stack.copy() : existing.copy();
                result.setCount(existing.isEmpty() ? inserted : existing.getCount() + inserted);
                ChestCavityUiBridge.beginSlotCallback();
                try {
                    ChestCavityHelper.setOrganAndRecalculate(ChestCavityData.this, slot, result);
                } finally {
                    ChestCavityUiBridge.endSlotCallback();
                }
            }

            if (inserted >= stack.getCount()) {
                return ItemStack.EMPTY;
            }

            ItemStack remainder = stack.copy();
            remainder.shrink(inserted);
            return remainder;
        }

        /**
         * 尝试从指定槽位提取物品。
         *
         * @param slot 槽位索引。
         * @param amount 希望提取的数量。
         * @param simulate 是否仅模拟提取。
         * @return 实际提取出的物品。
         */
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot < 0 || slot >= organs.size()) {
                return ItemStack.EMPTY;
            }
            if (amount <= 0) {
                return ItemStack.EMPTY;
            }

            ItemStack existing = organs.get(slot);
            if (existing.isEmpty()) {
                return ItemStack.EMPTY;
            }

            int extracted = Math.min(amount, existing.getCount());
            ItemStack result = existing.copy();
            result.setCount(extracted);

            if (!simulate) {
                ItemStack remaining = existing.copy();
                remaining.shrink(extracted);
                ChestCavityUiBridge.beginSlotCallback();
                try {
                    ChestCavityHelper.setOrganAndRecalculate(ChestCavityData.this, slot, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
                } finally {
                    ChestCavityUiBridge.endSlotCallback();
                }
            }

            return result;
        }

        /**
         * 返回指定槽位允许存放的最大物品数量。
         *
         * @param slot 槽位索引。
         * @return 最大堆叠数量。
         */
        @Override
        public int getSlotLimit(int slot) {
            if (slot < 0 || slot >= organs.size()) {
                return 0;
            }
            if (ChestCavityHelper.isSlotForbidden(ChestCavityData.this, slot)) {
                return 0;
            }
            return 64;
        }

        /**
         * 判断指定物品是否允许放入该槽位。
         *
         * @param slot 槽位索引。
         * @param stack 要检查的物品。
         * @return `true` 表示该物品可放入。
         */
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (slot < 0 || slot >= organs.size()) {
                return false;
            }
            return !ChestCavityHelper.isSlotForbidden(ChestCavityData.this, slot);
        }
    }
}
