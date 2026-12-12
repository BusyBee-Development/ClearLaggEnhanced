package net.busybee.clearlaggenhanced.modules.moblimiter.models;

import net.busybee.clearlaggenhanced.ClearLaggEnhanced;
import net.busybee.clearlaggenhanced.core.Module;
import net.busybee.clearlaggenhanced.managers.EntityProtectionUtils;
import net.busybee.clearlaggenhanced.utils.ChunkUtils;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

public class LagPreventionManager {

    private final ClearLaggEnhanced plugin;
    private final int maxMobsPerChunk;
    private final boolean countKeptMobs;

    public LagPreventionManager(ClearLaggEnhanced plugin, Module module) {
        this.plugin = plugin;
        this.maxMobsPerChunk = module.getConfig().getInt("max-mobs-per-chunk", 50);
        this.countKeptMobs = module.getConfig().getBoolean("count-kept-mobs", true);
    }

    public boolean isMobLimitReached(@NotNull Location location) {
        ChunkCount count = countMobs(location, plugin.getEntityProtectionUtils().createProtectionContext(), null);
        return count != null && count.total() >= maxMobsPerChunk;
    }

    public boolean isCountable(@NotNull Entity entity, @Nullable EntityProtectionUtils.ProtectionContext protectionContext) {
        return entity instanceof LivingEntity
                && (protectionContext == null
                    || !plugin.getEntityProtectionUtils().isExemptFromMobLimits(entity, protectionContext, countKeptMobs));
    }

    /**
     * Counts the mobs in the chunk that count towards the limits, in one pass over its entities.
     *
     * @param type when not null, also counts how many of them are this type
     */
    public @NotNull ChunkCount countMobs(@NotNull Chunk chunk, @Nullable EntityProtectionUtils.ProtectionContext protectionContext,
                                         @Nullable EntityType type) {
        return count(Arrays.asList(chunk.getEntities()), protectionContext, type, Integer.MIN_VALUE, 0);
    }

    /**
     * Counts the mobs in the chunk at this location. A chunk that is still loading is not "loaded" to
     * Bukkit yet, but mobs can already spawn in it, so its column is counted from the world instead;
     * that never loads a chunk.
     *
     * @return null only when this thread may not read that chunk (another Folia region owns it)
     */
    public @Nullable ChunkCount countMobs(@NotNull Location location, @Nullable EntityProtectionUtils.ProtectionContext protectionContext,
                                          @Nullable EntityType type) {
        Chunk chunk = ChunkUtils.getChunkAtIfLoaded(location);
        if (chunk != null) {
            return countMobs(chunk, protectionContext, type);
        }

        World world = location.getWorld();
        if (world == null || !Bukkit.isOwnedByCurrentRegion(location)) {
            return null;
        }
        int chunkX = location.getBlockX() >> 4;
        int chunkZ = location.getBlockZ() >> 4;
        BoundingBox column = new BoundingBox(chunkX << 4, world.getMinHeight(), chunkZ << 4,
                (chunkX << 4) + 16, world.getMaxHeight(), (chunkZ << 4) + 16);
        return count(world.getNearbyEntities(column), protectionContext, type, chunkX, chunkZ);
    }

    // chunkX == Integer.MIN_VALUE: every entity is already in the chunk. Otherwise an entity counts only
    // when it stands in that chunk, since a box search also returns mobs just over the border.
    private @NotNull ChunkCount count(@NotNull Iterable<Entity> entities, @Nullable EntityProtectionUtils.ProtectionContext protectionContext,
                                      @Nullable EntityType type, int chunkX, int chunkZ) {
        int total = 0;
        int ofType = 0;
        for (Entity entity : entities) {
            if (chunkX != Integer.MIN_VALUE) {
                Location at = entity.getLocation();
                if (at.getBlockX() >> 4 != chunkX || at.getBlockZ() >> 4 != chunkZ) continue;
            }
            if (isCountable(entity, protectionContext)) {
                total++;
                if (entity.getType() == type) {
                    ofType++;
                }
            }
        }
        return new ChunkCount(total, ofType);
    }

    public int getMaxMobsPerChunk() {
        return maxMobsPerChunk;
    }

    public record ChunkCount(int total, int ofType) {
    }
}
