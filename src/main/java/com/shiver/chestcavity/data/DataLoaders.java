package com.shiver.chestcavity.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.shiver.chestcavity.ChestCavityLegacy;
import com.shiver.chestcavity.Tags;
import com.shiver.chestcavity.api.AbilityApi;
import com.shiver.chestcavity.api.ChestCavityApis;
import com.shiver.chestcavity.chest.ChestCavityInventory;
import com.shiver.chestcavity.chest.organs.OrganData;
import com.shiver.chestcavity.chest.organs.OrganManager;
import com.shiver.chestcavity.chest.types.ChestCavityType;
import com.shiver.chestcavity.chest.types.FallbackChestCavityType;
import com.shiver.chestcavity.chest.types.GeneratedChestCavityType;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Loads builtin chest-cavity JSON from this mod and reapplies CraftTweaker overrides.
 */
public final class DataLoaders {

    public static final String DATA_ROOT = "chestcavity_data";
    public static final String ASSET_DATA_PATH = "assets/" + Tags.MOD_ID + "/" + DATA_ROOT;
    public static final String FALLBACK_ID = "fallback";

    private static final ChestCavityType FALLBACK_TYPE = new FallbackChestCavityType();
    private static final Map<String, ChestCavityType> CHEST_CAVITY_TYPES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, String> ENTITY_ASSIGNMENTS = new LinkedHashMap<>();
    private static final Map<String, Runnable> RUNTIME_OVERRIDES = new LinkedHashMap<>();
    private static long anonymousOverrideSequence;
    private static boolean replayingRuntimeOverrides;
    private static boolean baseLoaded;
    private static boolean loading;
    private static boolean syncedFromServer;
    private static final ResourceLocation PLAYER_ENTITY_ID = new ResourceLocation("minecraft", "player");
    private static int dataVersion;

    private DataLoaders() {
    }

    /**
     * 确保内置基础数据至少加载过一次（避免 CraftTweaker 脚本在 init 早期查询到空表）。
     */
    public static void ensureLoaded() {
        if (!baseLoaded && !loading) {
            reload();
        }
    }

    /**
     * Reloads builtin chest-cavity data from this mod's classpath.
     * Pack customization goes through CraftTweaker runtime overrides, not extra JSON.
     */
    public static void reload() {
        loading = true;
        syncedFromServer = false;
        try {
            CHEST_CAVITY_TYPES.clear();
            ENTITY_ASSIGNMENTS.clear();
            OrganManager.clear();
            CHEST_CAVITY_TYPES.put(FALLBACK_ID, FALLBACK_TYPE);

            loadClasspathAssets();
            replayRuntimeOverrides();
            invalidateAllTypeDerivedCaches();
            baseLoaded = true;
            dataVersion++;
        } finally {
            loading = false;
        }

        ChestCavityLegacy.LOGGER.info(
                "Loaded chest cavity data. organs={}, types={}, entityAssignments={}",
                OrganData.getTotalRegistrySize(),
                Math.max(0, CHEST_CAVITY_TYPES.size() - 1),
                ENTITY_ASSIGNMENTS.size());
    }

    /**
     * 失效所有胸腔类型的派生缓存（默认器官分数与可掉落器官缓存）。
     */
    public static void invalidateAllTypeDerivedCaches() {
        for (ChestCavityType type : CHEST_CAVITY_TYPES.values()) {
            if (type instanceof GeneratedChestCavityType) {
                ((GeneratedChestCavityType) type).clearDerivedCache();
            }
        }
    }

    /**
     * 在器官数据发生变更或客户端接收同步数据后，失效全部派生缓存并递增数据版本号。
     */
    public static void notifyOrganDataChanged() {
        invalidateAllTypeDerivedCaches();
        dataVersion++;
    }

    /**
     * 应用一条运行时覆盖逻辑，并在重载后自动重放。
     *
     * @param override 运行时覆盖逻辑。
     */
    public static void applyRuntimeOverride(Runnable override) {
        applyRuntimeOverride(null, override);
    }

    /**
     * 按去重键应用一条运行时覆盖逻辑，相同键仅保留最新一条并维持时间顺序，防止运行期闭包无限累积。
     *
     * @param dedupeKey 可选的去重键；为 `null` 时按匿名条目追加。
     * @param override 运行时覆盖逻辑。
     */
    public static void applyRuntimeOverride(String dedupeKey, Runnable override) {
        if (override == null) {
            return;
        }
        if (!replayingRuntimeOverrides && !loading) {
            ensureLoaded();
            String key = (dedupeKey == null || dedupeKey.isEmpty())
                    ? ("anon:" + (++anonymousOverrideSequence))
                    : dedupeKey;
            RUNTIME_OVERRIDES.remove(key);
            RUNTIME_OVERRIDES.put(key, override);
        }
        override.run();
        if (!replayingRuntimeOverrides) {
            invalidateAllTypeDerivedCaches();
            dataVersion++;
        }
    }

    /**
     * 移除指定前缀对应的全部历史运行时覆盖条目（例如在整体清空或重新注册前清理失效旧条目）。
     *
     * @param keyPrefix 去重键前缀。
     */
    public static void removeRuntimeOverridesWithPrefix(String keyPrefix) {
        if (keyPrefix == null || keyPrefix.isEmpty() || replayingRuntimeOverrides || loading) {
            return;
        }
        RUNTIME_OVERRIDES.keySet().removeIf(k -> k.startsWith(keyPrefix));
    }

    /**
     * 在基础数据加载完成后重放全部运行时覆盖。
     */
    private static void replayRuntimeOverrides() {
        if (RUNTIME_OVERRIDES.isEmpty()) {
            return;
        }

        replayingRuntimeOverrides = true;
        try {
            for (Runnable override : RUNTIME_OVERRIDES.values()) {
                override.run();
            }
        } finally {
            replayingRuntimeOverrides = false;
        }
    }

    /**
     * 注册一个胸腔类型。
     *
     * @param id 类型标识。
     * @param type 胸腔类型对象。
     */
    public static void registerType(String id, ChestCavityType type) {
        if (id != null && type != null && !FALLBACK_ID.equals(id)) {
            CHEST_CAVITY_TYPES.put(id, type);
            dataVersion++;
        }
    }

    /**
     * 注销一个胸腔类型。
     *
     * @param id 类型标识。
     */
    public static void unregisterType(String id) {
        if (id != null && !FALLBACK_ID.equals(id)) {
            CHEST_CAVITY_TYPES.remove(id);
            dataVersion++;
        }
    }

    /**
     * 注册一个实体到胸腔类型的分配关系。
     *
     * @param entityId 实体注册名。
     * @param typeId 胸腔类型标识。
     */
    public static void registerEntityAssignment(ResourceLocation entityId, String typeId) {
        if (entityId != null && typeId != null) {
            ENTITY_ASSIGNMENTS.put(entityId, typeId);
            dataVersion++;
        }
    }

    /**
     * 注销一个实体到胸腔类型的分配关系。
     *
     * @param entityId 实体注册名。
     */
    public static void unregisterEntityAssignment(ResourceLocation entityId) {
        if (entityId != null) {
            ENTITY_ASSIGNMENTS.remove(entityId);
            dataVersion++;
        }
    }

    /**
     * 返回当前数据版本号。
     *
     * @return 数据版本号。
     */
    public static int getDataVersion() {
        return dataVersion;
    }

    /**
     * 按类型标识返回胸腔类型；找不到时回退到保底类型。
     *
     * @param id 类型标识。
     * @return 对应的胸腔类型。
     */
    public static ChestCavityType getType(String id) {
        ensureLoaded();
        ChestCavityType type = CHEST_CAVITY_TYPES.get(id);
        return type == null ? FALLBACK_TYPE : type;
    }

    /**
     * 返回保底胸腔类型。
     *
     * @return 保底胸腔类型。
     */
    public static ChestCavityType getFallbackType() {
        return FALLBACK_TYPE;
    }

    /**
     * 返回指定实体被分配到的胸腔类型标识。
     *
     * @param entityId 实体注册名。
     * @return 胸腔类型标识。
     */
    public static String getAssignedTypeId(ResourceLocation entityId) {
        ensureLoaded();
        return ENTITY_ASSIGNMENTS.get(entityId);
    }

    /**
     * 返回全部胸腔类型的只读视图。
     *
     * @return 胸腔类型映射。
     */
    public static Map<String, ChestCavityType> getTypes() {
        ensureLoaded();
        return Collections.unmodifiableMap(CHEST_CAVITY_TYPES);
    }

    /**
     * 返回全部实体分配关系的只读视图。
     *
     * @return 实体分配映射。
     */
    public static Map<ResourceLocation, String> getEntityAssignments() {
        ensureLoaded();
        return Collections.unmodifiableMap(ENTITY_ASSIGNMENTS);
    }

    /**
     * 将服务端当前的胸腔类型、实体分配、分数显示名和能力轮盘配置序列化为可网络同步的 NBT。
     *
     * @return 序列化后的服务端数据 NBT。
     */
    public static NBTTagCompound writeServerSyncData() {
        ensureLoaded();
        NBTTagCompound root = new NBTTagCompound();

        NBTTagList typesList = new NBTTagList();
        for (Map.Entry<String, ChestCavityType> entry : CHEST_CAVITY_TYPES.entrySet()) {
            String typeId = entry.getKey();
            ChestCavityType rawType = entry.getValue();
            if (FALLBACK_ID.equals(typeId) || !(rawType instanceof GeneratedChestCavityType) || rawType == FALLBACK_TYPE) {
                continue;
            }
            GeneratedChestCavityType type = (GeneratedChestCavityType) rawType;
            NBTTagCompound typeTag = new NBTTagCompound();
            typeTag.setString("Id", typeId);
            typeTag.setInteger("Columns", type.getColumns());
            typeTag.setInteger("Rows", type.getRows());
            typeTag.setBoolean("Boss", type.isBossChestCavity());
            typeTag.setBoolean("Player", type.isPlayerChestCavity());
            typeTag.setFloat("DropRate", type.getDropRateMultiplier());

            List<Integer> forbidden = type.getForbiddenSlots();
            int[] forbiddenArr = new int[forbidden.size()];
            for (int i = 0; i < forbidden.size(); i++) {
                forbiddenArr[i] = forbidden.get(i);
            }
            typeTag.setIntArray("ForbiddenSlots", forbiddenArr);

            NBTTagCompound baseScoresTag = new NBTTagCompound();
            for (Map.Entry<String, Float> scoreEntry : type.getBaseOrganScores().entrySet()) {
                if (scoreEntry.getKey() != null && scoreEntry.getValue() != null) {
                    baseScoresTag.setFloat(scoreEntry.getKey(), scoreEntry.getValue());
                }
            }
            typeTag.setTag("BaseScores", baseScoresTag);

            NBTTagList defaultInvList = new NBTTagList();
            ChestCavityInventory defaultInv = type.getDefaultChestCavity();
            for (int i = 0; i < defaultInv.size(); i++) {
                ItemStack stack = defaultInv.getStack(i);
                if (!stack.isEmpty()) {
                    NBTTagCompound slotTag = new NBTTagCompound();
                    slotTag.setInteger("Slot", i);
                    stack.writeToNBT(slotTag);
                    defaultInvList.appendTag(slotTag);
                }
            }
            typeTag.setTag("DefaultInventory", defaultInvList);

            NBTTagList exceptionalList = new NBTTagList();
            for (GeneratedChestCavityType.ExceptionalOrgan ex : type.getExceptionalOrgans()) {
                NBTTagCompound exTag = new NBTTagCompound();
                if (ex.getItem() != null && ex.getItem().getRegistryName() != null) {
                    exTag.setString("Item", ex.getItem().getRegistryName().toString());
                    exTag.setInteger("Meta", ex.getMetadata());
                }
                if (ex.getOreName() != null && !ex.getOreName().isEmpty()) {
                    exTag.setString("Ore", ex.getOreName());
                }
                NBTTagCompound exScoresTag = new NBTTagCompound();
                for (Map.Entry<String, Float> scoreEntry : ex.getScores().entrySet()) {
                    if (scoreEntry.getKey() != null && scoreEntry.getValue() != null) {
                        exScoresTag.setFloat(scoreEntry.getKey(), scoreEntry.getValue());
                    }
                }
                exTag.setTag("Scores", exScoresTag);
                exceptionalList.appendTag(exTag);
            }
            typeTag.setTag("ExceptionalOrgans", exceptionalList);

            typesList.appendTag(typeTag);
        }
        root.setTag("Types", typesList);

        NBTTagList assignmentsList = new NBTTagList();
        for (Map.Entry<ResourceLocation, String> entry : ENTITY_ASSIGNMENTS.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                NBTTagCompound assignTag = new NBTTagCompound();
                assignTag.setString("Entity", entry.getKey().toString());
                assignTag.setString("Type", entry.getValue());
                assignmentsList.appendTag(assignTag);
            }
        }
        root.setTag("Assignments", assignmentsList);

        NBTTagCompound scoreNamesTag = new NBTTagCompound();
        for (Map.Entry<String, String> entry : ChestCavityApis.SCORES.getDisplayNames().entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                scoreNamesTag.setString(entry.getKey(), entry.getValue());
            }
        }
        root.setTag("ScoreNames", scoreNamesTag);

        NBTTagList abilityList = new NBTTagList();
        for (AbilityApi.AbilityWheelEntry entry : ChestCavityApis.ABILITIES.getWheelEntries().values()) {
            NBTTagCompound abilityTag = new NBTTagCompound();
            abilityTag.setString("Id", entry.getScoreId());
            abilityTag.setInteger("Cooldown", entry.getCooldownTicks());
            abilityList.appendTag(abilityTag);
        }
        root.setTag("AbilityWheel", abilityList);

        return root;
    }

    /**
     * 在客户端应用服务端下发的胸腔类型、实体分配、分数显示名和能力轮盘配置。
     *
     * @param root 服务端同步的 NBT 数据。
     */
    public static void readServerSyncData(NBTTagCompound root) {
        if (root == null) {
            return;
        }
        loading = true;
        try {
            CHEST_CAVITY_TYPES.clear();
            CHEST_CAVITY_TYPES.put(FALLBACK_ID, FALLBACK_TYPE);
            ENTITY_ASSIGNMENTS.clear();

            if (root.hasKey("Types", Constants.NBT.TAG_LIST)) {
                NBTTagList typesList = root.getTagList("Types", Constants.NBT.TAG_COMPOUND);
                for (int i = 0; i < typesList.tagCount(); i++) {
                    NBTTagCompound typeTag = typesList.getCompoundTagAt(i);
                    String typeId = typeTag.getString("Id");
                    if (typeId == null || typeId.isEmpty() || FALLBACK_ID.equals(typeId)) {
                        continue;
                    }
                    GeneratedChestCavityType type = new GeneratedChestCavityType();
                    int cols = typeTag.getInteger("Columns");
                    int rows = typeTag.getInteger("Rows");
                    if (cols > 0 && rows > 0) {
                        type.setDimensions(cols, rows);
                    }
                    type.setBossChestCavity(typeTag.getBoolean("Boss"));
                    type.setPlayerChestCavity(typeTag.getBoolean("Player"));
                    if (typeTag.hasKey("DropRate", Constants.NBT.TAG_FLOAT)) {
                        type.setDropRateMultiplier(typeTag.getFloat("DropRate"));
                    }
                    int[] forbiddenArr = typeTag.getIntArray("ForbiddenSlots");
                    List<Integer> forbidden = new ArrayList<Integer>(forbiddenArr.length);
                    for (int slot : forbiddenArr) {
                        forbidden.add(slot);
                    }
                    type.setForbiddenSlots(forbidden);

                    if (typeTag.hasKey("BaseScores", Constants.NBT.TAG_COMPOUND)) {
                        NBTTagCompound baseScoresTag = typeTag.getCompoundTag("BaseScores");
                        Map<String, Float> baseScores = new LinkedHashMap<String, Float>();
                        for (String key : baseScoresTag.getKeySet()) {
                            baseScores.put(key, baseScoresTag.getFloat(key));
                        }
                        type.setBaseOrganScores(baseScores);
                    }

                    if (typeTag.hasKey("DefaultInventory", Constants.NBT.TAG_LIST)) {
                        NBTTagList defaultInvList = typeTag.getTagList("DefaultInventory", Constants.NBT.TAG_COMPOUND);
                        ChestCavityInventory inv = new ChestCavityInventory(type.getSlotCount());
                        for (int j = 0; j < defaultInvList.tagCount(); j++) {
                            NBTTagCompound slotTag = defaultInvList.getCompoundTagAt(j);
                            int slot = slotTag.getInteger("Slot");
                            if (slot >= 0 && slot < inv.size()) {
                                inv.setStack(slot, new ItemStack(slotTag));
                            }
                        }
                        type.setDefaultChestCavity(inv);
                    }

                    if (typeTag.hasKey("ExceptionalOrgans", Constants.NBT.TAG_LIST)) {
                        NBTTagList exList = typeTag.getTagList("ExceptionalOrgans", Constants.NBT.TAG_COMPOUND);
                        List<GeneratedChestCavityType.ExceptionalOrgan> exOrgans = new ArrayList<GeneratedChestCavityType.ExceptionalOrgan>();
                        for (int j = 0; j < exList.tagCount(); j++) {
                            NBTTagCompound exTag = exList.getCompoundTagAt(j);
                            Item item = null;
                            int meta = OreDictionary.WILDCARD_VALUE;
                            if (exTag.hasKey("Item", Constants.NBT.TAG_STRING)) {
                                item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(exTag.getString("Item")));
                                meta = exTag.hasKey("Meta", Constants.NBT.TAG_INT) ? exTag.getInteger("Meta") : OreDictionary.WILDCARD_VALUE;
                            }
                            String ore = exTag.hasKey("Ore", Constants.NBT.TAG_STRING) ? exTag.getString("Ore") : null;
                            if (item == null && (ore == null || ore.isEmpty())) {
                                continue;
                            }
                            Map<String, Float> exScores = new LinkedHashMap<String, Float>();
                            if (exTag.hasKey("Scores", Constants.NBT.TAG_COMPOUND)) {
                                NBTTagCompound exScoresTag = exTag.getCompoundTag("Scores");
                                for (String key : exScoresTag.getKeySet()) {
                                    exScores.put(key, exScoresTag.getFloat(key));
                                }
                            }
                            exOrgans.add(new GeneratedChestCavityType.ExceptionalOrgan(item, meta, ore, exScores));
                        }
                        type.setExceptionalOrgans(exOrgans);
                    }

                    CHEST_CAVITY_TYPES.put(typeId, type);
                }
            }

            if (root.hasKey("Assignments", Constants.NBT.TAG_LIST)) {
                NBTTagList assignmentsList = root.getTagList("Assignments", Constants.NBT.TAG_COMPOUND);
                for (int i = 0; i < assignmentsList.tagCount(); i++) {
                    NBTTagCompound assignTag = assignmentsList.getCompoundTagAt(i);
                    String entityStr = assignTag.getString("Entity");
                    String typeId = assignTag.getString("Type");
                    if (entityStr != null && !entityStr.isEmpty() && typeId != null && !typeId.isEmpty()) {
                        ENTITY_ASSIGNMENTS.put(new ResourceLocation(entityStr), typeId);
                    }
                }
            }

            Map<String, String> syncedScoreNames = new LinkedHashMap<String, String>();
            if (root.hasKey("ScoreNames", Constants.NBT.TAG_COMPOUND)) {
                NBTTagCompound scoreNamesTag = root.getCompoundTag("ScoreNames");
                for (String key : scoreNamesTag.getKeySet()) {
                    syncedScoreNames.put(key, scoreNamesTag.getString(key));
                }
            }
            ChestCavityApis.SCORES.applySyncedDisplayNames(syncedScoreNames);

            Map<String, Integer> syncedAbilities = new LinkedHashMap<String, Integer>();
            if (root.hasKey("AbilityWheel", Constants.NBT.TAG_LIST)) {
                NBTTagList abilityList = root.getTagList("AbilityWheel", Constants.NBT.TAG_COMPOUND);
                for (int i = 0; i < abilityList.tagCount(); i++) {
                    NBTTagCompound abilityTag = abilityList.getCompoundTagAt(i);
                    String abilityId = abilityTag.getString("Id");
                    if (abilityId != null && !abilityId.isEmpty()) {
                        syncedAbilities.put(abilityId, abilityTag.getInteger("Cooldown"));
                    }
                }
            }
            ChestCavityApis.ABILITIES.applySyncedWheelEntries(syncedAbilities);

            baseLoaded = true;
            syncedFromServer = true;
            invalidateAllTypeDerivedCaches();
            dataVersion++;
        } finally {
            loading = false;
        }
    }

    /**
     * 在客户端断开服务器时清理同步状态并还原本地数据。
     */
    public static void restoreLocalDataOnDisconnect() {
        ChestCavityApis.SCORES.clearSyncedDisplayNames();
        ChestCavityApis.ABILITIES.clearSyncedWheelEntries();
        if (syncedFromServer) {
            reload();
        }
    }

    private static void loadClasspathAssets() {
        URL resource = DataLoaders.class.getClassLoader().getResource(ASSET_DATA_PATH);
        if (resource == null) {
            ChestCavityLegacy.LOGGER.warn("Missing builtin chest cavity data at {}", ASSET_DATA_PATH);
            return;
        }
        if ("file".equals(resource.getProtocol())) {
            try {
                loadDirectory(new File(resource.toURI()), "classpath asset data");
            } catch (URISyntaxException e) {
                ChestCavityLegacy.LOGGER.warn("Unable to scan classpath chest cavity data at {}", resource, e);
            }
            return;
        }
        if ("jar".equals(resource.getProtocol())) {
            loadJarAssets(resource);
        }
    }

    /**
     * 从 jar 内部读取打包后的胸腔数据资源。
     *
     * @param resource 指向数据根目录的 jar 资源 URL。
     */
    private static void loadJarAssets(URL resource) {
        try {
            JarURLConnection connection = (JarURLConnection) resource.openConnection();
            String rootEntryName = connection.getEntryName();
            if (rootEntryName == null) {
                return;
            }

            JarFile jarFile = connection.getJarFile();
            Enumeration<JarEntry> entries = jarFile.entries();
            List<JarEntry> matchingEntries = new ArrayList<>();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith(rootEntryName + "/") || !name.endsWith(".json")) {
                    continue;
                }
                matchingEntries.add(entry);
            }
            matchingEntries.sort(Comparator.comparing(JarEntry::getName));
            for (JarEntry entry : matchingEntries) {
                String name = entry.getName();
                String relativePath = name.substring(rootEntryName.length() + 1);
                try (Reader reader = new BufferedReader(new InputStreamReader(jarFile.getInputStream(entry), StandardCharsets.UTF_8))) {
                    loadJson(relativePath, reader);
                } catch (Exception e) {
                    ResourceLocation id = new ResourceLocation(Tags.MOD_ID, relativePath);
                    ChestCavityLegacy.LOGGER.warn("Unable to load chest cavity data {}", id, e);
                }
            }
        } catch (IOException e) {
            ChestCavityLegacy.LOGGER.warn("Unable to scan jar chest cavity data at {}", resource, e);
        }
    }

    /**
     * 扫描一个目录并加载其中的全部 JSON 数据。
     *
     * @param root 要扫描的目录。
     * @param sourceName 日志中使用的数据来源名称。
     */
    private static void loadDirectory(File root, String sourceName) {
        if (root == null || !root.isDirectory()) {
            return;
        }

        Path rootPath = root.toPath();
        ChestCavityLegacy.LOGGER.info("Loading chest cavity {} from {}", sourceName, root.getPath());
        try (Stream<Path> paths = Files.walk(rootPath)) {
            paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> loadJsonFile(rootPath, path));
        } catch (IOException e) {
            ChestCavityLegacy.LOGGER.warn("Unable to scan chest cavity data directory {}", root.getPath(), e);
        }
    }

    /**
     * 加载单个 JSON 文件。
     *
     * @param rootPath 根目录路径。
     * @param jsonPath JSON 文件路径。
     */
    private static void loadJsonFile(Path rootPath, Path jsonPath) {
        String relativePath = rootPath.relativize(jsonPath).toString().replace(File.separatorChar, '/');
        try (Reader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(jsonPath), StandardCharsets.UTF_8))) {
            loadJson(relativePath, reader);
        } catch (Exception e) {
            ResourceLocation id = new ResourceLocation(Tags.MOD_ID, relativePath);
            ChestCavityLegacy.LOGGER.warn("Unable to load chest cavity data {}", id, e);
        }
    }

    /**
     * 根据相对路径分发一份 JSON 数据到对应加载器。
     *
     * @param relativePath 相对数据路径。
     * @param reader JSON 读取器。
     */
    public static void loadJsonDirect(String relativePath, Reader reader) {
        loadJson(relativePath, reader);
    }

    private static void loadJson(String relativePath, Reader reader) {
        ResourceLocation id = new ResourceLocation(Tags.MOD_ID, relativePath);
        JsonElement root = new JsonParser().parse(reader);
        if (root == null || !root.isJsonObject()) {
            ChestCavityLegacy.LOGGER.warn("Skipping chest cavity data {} because it is not a JSON object.", id);
            return;
        }
        JsonObject json = root.getAsJsonObject();
        if (relativePath.startsWith("organs/")) {
            OrganManager.load(id, json);
        } else if (relativePath.startsWith("types/")) {
            loadType(typeIdFromPath(relativePath), id, json);
        } else if (relativePath.startsWith("entity_assignment/")) {
            loadEntityAssignment(id, json);
        }
    }

    /**
     * 从类型数据路径中提取胸腔类型标识。
     *
     * @param relativePath 相对数据路径。
     * @return 类型标识。
     */
    private static String typeIdFromPath(String relativePath) {
        String fileName = relativePath.substring(relativePath.lastIndexOf('/') + 1);
        return fileName.endsWith(".json") ? fileName.substring(0, fileName.length() - 5) : fileName;
    }

    /**
     * 从 JSON 中读取一个胸腔类型定义。
     *
     * @param typeId 类型标识。
     * @param id 数据文件资源标识。
     * @param json 解析后的 JSON 对象。
     */
    private static void loadType(String typeId, ResourceLocation id, JsonObject json) {
        GeneratedChestCavityType type = new GeneratedChestCavityType();
        if (json.has("columns") && json.has("rows")) {
            type.setDimensions(json.get("columns").getAsInt(), json.get("rows").getAsInt());
        } else if (json.has("size")) {
            type.setSize(json.get("size").getAsInt());
        } else if (json.has("slotCount")) {
            type.setSize(json.get("slotCount").getAsInt());
        }
        List<Integer> forbiddenSlots = readForbiddenSlots(id, json.get("forbiddenSlots"));
        type.setForbiddenSlots(forbiddenSlots);
        if (json.has("defaultChestCavity")) {
            type.setDefaultChestCavity(readDefaultChestCavity(id, json.get("defaultChestCavity"), forbiddenSlots, type.getSlotCount()));
        }
        if (json.has("baseOrganScores")) {
            type.setBaseOrganScores(readOrganScores(id, json.get("baseOrganScores")));
        }
        if (json.has("exceptionalOrgans")) {
            type.setExceptionalOrgans(readExceptionalOrgans(id, json.get("exceptionalOrgans")));
        }
        if (json.has("bossChestCavity")) {
            type.setBossChestCavity(json.get("bossChestCavity").getAsBoolean());
        }
        if (json.has("playerChestCavity")) {
            type.setPlayerChestCavity(json.get("playerChestCavity").getAsBoolean());
        }
        if (json.has("dropRateMultiplier")) {
            type.setDropRateMultiplier(json.get("dropRateMultiplier").getAsFloat());
        }
        if (FALLBACK_ID.equals(typeId)) {
            ChestCavityLegacy.LOGGER.warn("Ignoring chest cavity type definition '{}' from {} because '{}' is reserved.", typeId, id, FALLBACK_ID);
            return;
        }
        if (CHEST_CAVITY_TYPES.containsKey(typeId)) {
            ChestCavityLegacy.LOGGER.warn("Duplicate chest cavity type id '{}' from {}; overriding previous definition.", typeId, id);
        }
        registerType(typeId, type);
    }

    /**
     * 从 JSON 中读取实体到胸腔类型的分配定义。
     *
     * @param id 数据文件资源标识。
     * @param json 解析后的 JSON 对象。
     */
    private static void loadEntityAssignment(ResourceLocation id, JsonObject json) {
        if (!json.has("chestcavity") || !json.has("entities")) {
            ChestCavityLegacy.LOGGER.warn("Skipping entity assignment {} because chestcavity or entities is missing.", id);
            return;
        }

        String typeId = json.get("chestcavity").getAsString();
        JsonElement entitiesElement = json.get("entities");
        if (!entitiesElement.isJsonArray()) {
            ChestCavityLegacy.LOGGER.warn("Skipping entity assignment {} because entities is not an array.", id);
            return;
        }

        for (JsonElement entityElement : entitiesElement.getAsJsonArray()) {
            try {
                ResourceLocation entityId = new ResourceLocation(entityElement.getAsString());
                if (isEntityPresent(entityId)) {
                    registerEntityAssignment(entityId, typeId);
                } else {
                    ChestCavityLegacy.LOGGER.info("Skipping entity assignment {} -> {} because the entity is not registered in 1.12.2.", entityId, typeId);
                }
            } catch (Exception e) {
                ChestCavityLegacy.LOGGER.warn("Skipping invalid entity entry in {}.", id, e);
            }
        }
    }

    /**
     * 从 JSON 中读取默认胸腔布局。
     *
     * @param id 数据文件资源标识。
     * @param element 默认布局对应的 JSON 元素。
     * @param forbiddenSlots 禁用槽位列表。
     * @param slotCount 目标槽位总数。
     * @return 解析出的默认胸腔布局。
     */
    private static ChestCavityInventory readDefaultChestCavity(ResourceLocation id, JsonElement element, List<Integer> forbiddenSlots, int slotCount) {
        ChestCavityInventory inventory = new ChestCavityInventory(slotCount > 0 ? slotCount : ChestCavityInventory.DEFAULT_SIZE);
        if (element == null || !element.isJsonArray()) {
            ChestCavityLegacy.LOGGER.warn("Skipping defaultChestCavity in {} because it is not an array.", id);
            return inventory;
        }

        int index = 0;
        for (JsonElement entry : element.getAsJsonArray()) {
            index++;
            try {
                if (!entry.isJsonObject()) {
                    ChestCavityLegacy.LOGGER.warn("Skipping defaultChestCavity entry {} in {} because it is not an object.", index, id);
                    continue;
                }
                JsonObject object = entry.getAsJsonObject();
                if (!object.has("item") || !object.has("position")) {
                    ChestCavityLegacy.LOGGER.warn("Skipping defaultChestCavity entry {} in {} because item or position is missing.", index, id);
                    continue;
                }

                ResourceLocation itemId = new ResourceLocation(object.get("item").getAsString());
                Item item = ForgeRegistries.ITEMS.getValue(itemId);
                int meta = 0;
                boolean metaSpecified = false;
                if (item == null) {
                    if ("minecraft:charcoal".equals(itemId.toString())) {
                        item = Items.COAL;
                        meta = 1;
                        metaSpecified = true;
                    } else if ("minecraft:snow_block".equals(itemId.toString())) {
                        item = Item.getItemFromBlock(Blocks.SNOW);
                    } else {
                        ChestCavityLegacy.LOGGER.info("Skipping defaultChestCavity entry {} in {} because item {} is not registered in 1.12.2.", index, id, itemId);
                        continue;
                    }
                }

                int position = object.get("position").getAsInt();
                if (position < 0 || position >= inventory.size()) {
                    ChestCavityLegacy.LOGGER.warn("Skipping defaultChestCavity entry {} in {} because position {} is out of bounds.", index, id, position);
                    continue;
                }
                if (forbiddenSlots.contains(position)) {
                    ChestCavityLegacy.LOGGER.warn("Skipping defaultChestCavity entry {} in {} because position {} is forbidden.", index, id, position);
                    continue;
                }

                if (!metaSpecified) {
                    if (object.has("meta")) {
                        try {
                            meta = object.get("meta").getAsInt();
                            metaSpecified = true;
                        } catch (Exception ignored) {
                        }
                    }
                    if (!metaSpecified && object.has("damage")) {
                        try {
                            meta = object.get("damage").getAsInt();
                        } catch (Exception ignored) {
                        }
                    }
                }
                int safeMeta = Math.max(0, meta);
                ItemStack probe = new ItemStack(item, 1, safeMeta);
                int maxStack = Math.max(1, probe.getMaxStackSize());
                int rawCount = object.has("count") ? object.get("count").getAsInt() : maxStack;
                int count = Math.max(1, Math.min(rawCount, maxStack));
                inventory.setStack(position, new ItemStack(item, count, safeMeta));
            } catch (Exception e) {
                ChestCavityLegacy.LOGGER.warn("Unable to parse defaultChestCavity entry {} in {}.", index, id, e);
            }
        }
        return inventory;
    }

    /**
     * 从 JSON 数组中读取器官分数字典。
     *
     * @param id 数据文件资源标识。
     * @param element 记录器官分数的 JSON 元素。
     * @return 器官分数字典。
     */
    private static Map<String, Float> readOrganScores(ResourceLocation id, JsonElement element) {
        Map<String, Float> scores = new LinkedHashMap<>();
        if (element == null || !element.isJsonArray()) {
            ChestCavityLegacy.LOGGER.warn("Skipping organ scores in {} because they are not an array.", id);
            return scores;
        }

        for (JsonElement entry : element.getAsJsonArray()) {
            try {
                if (!entry.isJsonObject()) {
                    continue;
                }
                JsonObject object = entry.getAsJsonObject();
                if (!object.has("id") || !object.has("value")) {
                    ChestCavityLegacy.LOGGER.warn("Skipping organ score entry in {} because id or value is missing.", id);
                    continue;
                }
                scores.put(object.get("id").getAsString(), object.get("value").getAsFloat());
            } catch (Exception e) {
                ChestCavityLegacy.LOGGER.warn("Unable to parse organ score entry in {}.", id, e);
            }
        }
        return scores;
    }

    /**
     * 从 JSON 中读取特殊器官匹配规则列表。
     *
     * @param id 数据文件资源标识。
     * @param element 记录特殊器官的 JSON 元素。
     * @return 特殊器官规则列表。
     */
    private static List<GeneratedChestCavityType.ExceptionalOrgan> readExceptionalOrgans(ResourceLocation id, JsonElement element) {
        List<GeneratedChestCavityType.ExceptionalOrgan> organs = new ArrayList<>();
        if (element == null || !element.isJsonArray()) {
            ChestCavityLegacy.LOGGER.warn("Skipping exceptional organs in {} because they are not an array.", id);
            return organs;
        }

        int index = 0;
        for (JsonElement entry : element.getAsJsonArray()) {
            index++;
            try {
                if (!entry.isJsonObject()) {
                    continue;
                }
                JsonObject object = entry.getAsJsonObject();
                if (!object.has("ingredient") || !object.has("value")) {
                    ChestCavityLegacy.LOGGER.warn("Skipping exceptional organ entry {} in {} because ingredient or value is missing.", index, id);
                    continue;
                }

                JsonObject ingredient = object.getAsJsonObject("ingredient");
                Item item = null;
                int metadata = OreDictionary.WILDCARD_VALUE;
                String oreName = null;
                if (ingredient.has("item")) {
                    ResourceLocation itemId = new ResourceLocation(ingredient.get("item").getAsString());
                    item = ForgeRegistries.ITEMS.getValue(itemId);
                    boolean metaSpecified = false;
                    if (item == null) {
                        if ("minecraft:charcoal".equals(itemId.toString())) {
                            item = Items.COAL;
                            metadata = 1;
                            metaSpecified = true;
                        } else if ("minecraft:snow_block".equals(itemId.toString())) {
                            item = Item.getItemFromBlock(Blocks.SNOW);
                        } else {
                            ChestCavityLegacy.LOGGER.info("Skipping exceptional organ entry {} in {} because item {} is not registered in 1.12.2.", index, id, itemId);
                            continue;
                        }
                    }
                    if (!metaSpecified) {
                        if (ingredient.has("meta")) {
                            try {
                                metadata = ingredient.get("meta").getAsInt();
                                metaSpecified = true;
                            } catch (Exception ignored) {
                            }
                        }
                        if (!metaSpecified && ingredient.has("damage")) {
                            try {
                                metadata = ingredient.get("damage").getAsInt();
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
                if (ingredient.has("ore")) {
                    oreName = ingredient.get("ore").getAsString();
                } else if (ingredient.has("tag")) {
                    String tag = ingredient.get("tag").getAsString();
                    if ("minecraft:coals".equals(tag) || "coals".equals(tag)) {
                        Map<String, Float> scores = readOrganScores(id, object.get("value"));
                        organs.add(new GeneratedChestCavityType.ExceptionalOrgan(Items.COAL, OreDictionary.WILDCARD_VALUE, "coal", scores));
                        organs.add(new GeneratedChestCavityType.ExceptionalOrgan(null, OreDictionary.WILDCARD_VALUE, "charcoal", scores));
                        continue;
                    }
                    oreName = mapTagToOreName(tag);
                }
                if (item == null && (oreName == null || oreName.isEmpty())) {
                    ChestCavityLegacy.LOGGER.warn("Skipping exceptional organ entry {} in {} because ingredient has no supported item, ore, or tag.", index, id);
                    continue;
                }
                organs.add(new GeneratedChestCavityType.ExceptionalOrgan(item, metadata, oreName, readOrganScores(id, object.get("value"))));
            } catch (Exception e) {
                ChestCavityLegacy.LOGGER.warn("Unable to parse exceptional organ entry {} in {}.", index, id, e);
            }
        }
        return organs;
    }

    /**
     * 把部分标签名称映射成 1.12.2 可用的矿辞名称。
     *
     * @param tag 标签名称。
     * @return 对应的矿辞名称；如果不支持则返回 `null`。
     */
    private static String mapTagToOreName(String tag) {
        if ("minecraft:logs".equals(tag)) {
            return "logWood";
        }
        if ("minecraft:leaves".equals(tag)) {
            return "treeLeaves";
        }
        if ("c:charcoal".equals(tag) || "minecraft:charcoals".equals(tag)) {
            return "charcoal";
        }
        return null;
    }

    /**
     * 从 JSON 中读取禁用槽位列表。
     *
     * @param id 数据文件资源标识。
     * @param element 记录禁用槽位的 JSON 元素。
     * @return 禁用槽位列表。
     */
    private static List<Integer> readForbiddenSlots(ResourceLocation id, JsonElement element) {
        List<Integer> slots = new ArrayList<>();
        if (element == null) {
            return slots;
        }
        if (!element.isJsonArray()) {
            ChestCavityLegacy.LOGGER.warn("Skipping forbiddenSlots in {} because it is not an array.", id);
            return slots;
        }

        for (JsonElement entry : element.getAsJsonArray()) {
            try {
                slots.add(entry.getAsInt());
            } catch (Exception e) {
                ChestCavityLegacy.LOGGER.warn("Unable to parse forbidden slot in {}.", id, e);
            }
        }
        return slots;
    }

    /**
     * 判断一个实体在当前 1.12.2 环境中是否已注册。
     *
     * @param entityId 实体注册名。
     * @return `true` 表示该实体存在。
     */
    public static boolean isEntityPresent(ResourceLocation entityId) {
        return PLAYER_ENTITY_ID.equals(entityId) || ForgeRegistries.ENTITIES.getValue(entityId) != null;
    }
}
