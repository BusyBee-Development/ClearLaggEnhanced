package net.busybee.clearlaggenhanced.modules.miscentitylimiter.tasks;

import net.busybee.clearlaggenhanced.ClearLaggEnhanced;
import net.busybee.clearlaggenhanced.core.scheduler.PluginScheduler;
import net.busybee.clearlaggenhanced.core.Module;
import net.busybee.clearlaggenhanced.managers.EntityProtectionUtils;
import net.busybee.clearlaggenhanced.managers.ModuleManager;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.busybee.clearlaggenhanced.utils.ChunkUtils;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class MiscEntitySweepService {

    private final ClearLaggEnhanced plugin;
    private final Module module;
    private ScheduledTask sweepTask;
    private final Map<EntityType, Integer> caps = new EnumMap<>(EntityType.class);
    private final Set<String> worldFilter = new HashSet<>();
    private final int maxChunksPerTick;
    private final boolean protectNamed;
    private final boolean protectCitizens;
    private final Set<String> protectedTags = new HashSet<>();
    private final List<ChunkRef> pendingChunks = new ArrayList<>();
    private int chunkCursor;
    private boolean warnedSettingsOutOfDate;

    public MiscEntitySweepService(@NotNull ClearLaggEnhanced plugin, @NotNull Module module) {
        this.plugin = plugin;
        this.module = module;

        loadCaps(module.getConfig().getConfigurationSection("limits-per-chunk"));
        worldFilter.addAll(module.getConfig().getStringList("worlds"));
        maxChunksPerTick = Math.max(1, module.getConfig().getInt("sweep.max-chunks-per-tick", 20));
        protectNamed = module.getConfig().getBoolean("protect.named", true);
        protectCitizens = module.getConfig().getBoolean("protect.citizens", true);
        protectedTags.addAll(module.getConfig().getStringList("protect.tags"));
    }

    private void loadCaps(@Nullable ConfigurationSection sec) {
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                EntityType type = EntityType.valueOf(key.toUpperCase(Locale.ROOT));
                int cap = sec.getInt(key, -1);
                if (cap >= 0) caps.put(type, cap);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    public void start() {
        int intervalTicks = module.getConfig().getInt("sweep.interval-ticks", 100);
        if (intervalTicks > 0) {
            sweepTask = ClearLaggEnhanced.scheduler().runTimer(this::runSweepTick, intervalTicks, intervalTicks);
        }
    }

    private void runSweepTick() {
        if (caps.isEmpty() || settingsOutOfDate()) {
            return;
        }

        if (chunkCursor >= pendingChunks.size()) {
            rebuildPendingChunks();
        }

        int processedChunks = 0;
        while (processedChunks < maxChunksPerTick && chunkCursor < pendingChunks.size()) {
            ChunkRef chunkRef = pendingChunks.get(chunkCursor++);
            World world = Bukkit.getWorld(chunkRef.worldName());

            if (world == null || !world.isChunkLoaded(chunkRef.x(), chunkRef.z())) {
                continue;
            }

            Location loc = new Location(world, chunkRef.x() << 4, 64, chunkRef.z() << 4);
            ClearLaggEnhanced.scheduler().runAtLocation(loc, task -> {
                Chunk chunk = ChunkUtils.getChunkAtIfLoaded(world, chunkRef.x(), chunkRef.z());
                if (chunk != null) {
                    processChunk(chunk);
                }
            });

            processedChunks++;
        }

        if (chunkCursor >= pendingChunks.size()) {
            pendingChunks.clear();
            chunkCursor = 0;
        }
    }

    // The sweep removes entities on its own, so it holds while the caps or the Entity Clearing
    // whitelist it works from are not what the owner's files currently say.
    private boolean settingsOutOfDate() {
        String brokenFile = null;
        if (module.isConfigOnWorkingCopy()) {
            brokenFile = "module/" + module.getFolderName() + "/config.yml";
        } else {
            ModuleManager moduleManager = plugin.getModuleManager();
            Module clearingModule = moduleManager == null ? null : moduleManager.getModule("entity-clearing");
            if (clearingModule != null && (!clearingModule.isConfigValid() || clearingModule.isConfigOnWorkingCopy())) {
                brokenFile = "module/entity-clearing/config.yml";
            }
        }

        if (brokenFile == null) {
            return false;
        }

        if (!warnedSettingsOutOfDate) {
            warnedSettingsOutOfDate = true;
            plugin.getLogger().severe("Misc Entity Limiter sweep is on hold until " + brokenFile + " is fixed and /lagg reload is run. Caps still block new placements.");
        }
        return true;
    }

    private void rebuildPendingChunks() {
        pendingChunks.clear();
        chunkCursor = 0;

        for (World world : Bukkit.getWorlds()) {
            if (!worldFilter.isEmpty() && !worldFilter.contains(world.getName())) {
                continue;
            }

            for (Chunk chunk : world.getLoadedChunks()) {
                pendingChunks.add(new ChunkRef(world.getName(), chunk.getX(), chunk.getZ()));
            }
        }
    }

    private void processChunk(Chunk chunk) {
        if (caps.isEmpty()) return;

        Entity[] entities = chunk.getEntities();
        EntityProtectionUtils.ProtectionContext clearingProtections = resolveClearingProtections();
        Map<EntityType, Integer> countsByType = new EnumMap<>(EntityType.class);
        for (Entity entity : entities) {
            if (caps.containsKey(entity.getType()) && !isExempt(entity, clearingProtections)) {
                countsByType.merge(entity.getType(), 1, Integer::sum);
            }
        }

        Map<EntityType, Integer> removalsByType = new EnumMap<>(EntityType.class);
        for (Map.Entry<EntityType, Integer> entry : countsByType.entrySet()) {
            int cap = caps.getOrDefault(entry.getKey(), -1);
            int toRemove = entry.getValue() - cap;
            if (toRemove > 0) {
                removalsByType.put(entry.getKey(), toRemove);
            }
        }

        if (removalsByType.isEmpty()) {
            return;
        }

        Map<EntityType, Integer> removedByType = new EnumMap<>(EntityType.class);
        for (Entity entity : entities) {
            EntityType type = entity.getType();
            Integer remaining = removalsByType.get(type);
            if (remaining == null || remaining <= 0 || isExempt(entity, clearingProtections)) {
                continue;
            }

            removedByType.merge(type, 1, Integer::sum);
            removalsByType.put(type, remaining - 1);
            ClearLaggEnhanced.scheduler().runAtEntity(entity, task -> entity.remove());
        }

        for (Map.Entry<EntityType, Integer> entry : removedByType.entrySet()) {
            notifyAdmins(chunk, entry.getKey(), entry.getValue(), false);
        }
    }

    // The sweep removes entities that already exist, so anything Entity Clearing would keep
    // (whitelist included) is kept here too. Only applies while that module is enabled.
    private @Nullable EntityProtectionUtils.ProtectionContext resolveClearingProtections() {
        ModuleManager moduleManager = plugin.getModuleManager();
        if (moduleManager == null) return null;

        Module clearingModule = moduleManager.getModule("entity-clearing");
        if (clearingModule == null || !clearingModule.isEnabled()) return null;

        return plugin.getEntityProtectionUtils().createProtectionContext();
    }

    private boolean isExempt(Entity entity, @Nullable EntityProtectionUtils.ProtectionContext clearingProtections) {
        if (clearingProtections != null && plugin.getEntityProtectionUtils().isProtected(entity, clearingProtections)) {
            return true;
        }
        // Checked on its own because the clearing protections above only apply while Entity Clearing is on.
        if (plugin.getApi().getProtections().isProtected(entity)) {
            return true;
        }
        if (plugin.getEntityProtectionUtils().isMarkedByPlugin(entity)) {
            return true;
        }
        if (protectNamed) {
            if (entity.customName() != null) return true;
            if (entity instanceof Item item) {
                ItemStack stack = item.getItemStack();
                if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) return true;
            }
        }
        if (protectCitizens && entity.hasMetadata("NPC")) {
            return true;
        }
        if (!protectedTags.isEmpty()) {
            for (String tag : protectedTags) {
                if (entity.getScoreboardTags().contains(tag)) return true;
            }
        }
        return false;
    }

    public void shutdown() {
        if (sweepTask != null) {
            PluginScheduler.cancelTask(sweepTask);
            sweepTask = null;
        }
    }

    public void notifyAdmins(@NotNull Chunk chunk, @NotNull EntityType type, int removed, boolean prevented) {
    }

    private record ChunkRef(@NotNull String worldName, int x, int z) {
    }
}
