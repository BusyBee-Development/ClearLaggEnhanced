package net.busybee.clearlaggenhanced.modules.moblimiter.models;

import net.busybee.clearlaggenhanced.ClearLaggEnhanced;
import net.busybee.clearlaggenhanced.core.Module;
import net.busybee.clearlaggenhanced.managers.EntityProtectionUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Pig;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A chunk that is still loading is not "loaded" to Bukkit, but the mob limiter must still count it. */
class LagPreventionManagerTest {

    private static Server server;

    @BeforeAll
    static void installServer() {
        server = mock(Server.class);
        when(server.getLogger()).thenReturn(Logger.getLogger("LagPreventionManagerTest"));
        when(server.getName()).thenReturn("test");
        when(server.getVersion()).thenReturn("test");
        when(server.getBukkitVersion()).thenReturn("test");
        if (Bukkit.getServer() == null) Bukkit.setServer(server);
        server = Bukkit.getServer();
    }

    private static LagPreventionManager manager() {
        Module module = mock(Module.class);
        YamlConfiguration config = new YamlConfiguration();
        config.set("max-mobs-per-chunk", 3);
        when(module.getConfig()).thenReturn(config);
        // createProtectionContext() answers null, and with no context every mob counts. (Mocking the
        // ProtectionContext record instead fails on some JDKs: records are final and can't be retransformed.)
        ClearLaggEnhanced plugin = mock(ClearLaggEnhanced.class);
        EntityProtectionUtils protection = mock(EntityProtectionUtils.class);
        when(plugin.getEntityProtectionUtils()).thenReturn(protection);
        return new LagPreventionManager(plugin, module);
    }

    private static <T extends Entity> T entity(Class<T> type, EntityType entityType, World world, double x, double z) {
        T entity = mock(type);
        when(entity.getLocation()).thenReturn(new Location(world, x, 70, z));
        when(entity.getType()).thenReturn(entityType);
        return entity;
    }

    // A world whose chunk at (0, 0) is not loaded: getChunkAtIfLoaded answers null, isChunkLoaded false.
    private static World loadingWorld() {
        World world = mock(World.class);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        return world;
    }

    @Test
    void aChunkStillLoadingIsCountedFromTheWorld() {
        World world = loadingWorld();
        when(server.isOwnedByCurrentRegion(any(Location.class))).thenReturn(true);
        List<Entity> nearby = List.of(
                entity(Cow.class, EntityType.COW, world, 2.5, 3.5),
                entity(Cow.class, EntityType.COW, world, 15.9, 8.5),
                entity(Pig.class, EntityType.PIG, world, 7.5, 7.5),
                // A box search also returns this cow, which stands just over the border in chunk (1, 0).
                entity(Cow.class, EntityType.COW, world, 16.1, 8.5),
                // Not a mob, so it never counts.
                entity(Item.class, EntityType.DROPPED_ITEM, world, 4.5, 4.5));
        when(world.getNearbyEntities(any(BoundingBox.class))).thenReturn(nearby);

        LagPreventionManager.ChunkCount count = manager().countMobs(new Location(world, 5, 70, 5), null, EntityType.COW);

        assertNotNull(count, "a chunk this thread owns must be counted even while it is loading");
        assertEquals(3, count.total());
        assertEquals(2, count.ofType());
    }

    @Test
    void theLimitHoldsInAChunkStillLoading() {
        World world = loadingWorld();
        when(server.isOwnedByCurrentRegion(any(Location.class))).thenReturn(true);
        List<Entity> nearby = List.of(
                entity(Cow.class, EntityType.COW, world, 1.5, 1.5),
                entity(Cow.class, EntityType.COW, world, 2.5, 2.5),
                entity(Cow.class, EntityType.COW, world, 3.5, 3.5));
        when(world.getNearbyEntities(any(BoundingBox.class))).thenReturn(nearby);

        assertEquals(true, manager().isMobLimitReached(new Location(world, 5, 70, 5)));
    }

    @Test
    void aChunkAnotherRegionOwnsIsLeftAlone() {
        World world = loadingWorld();
        when(server.isOwnedByCurrentRegion(any(Location.class))).thenReturn(false);

        assertNull(manager().countMobs(new Location(world, 5, 70, 5), null, null));
        assertEquals(false, manager().isMobLimitReached(new Location(world, 5, 70, 5)));
    }
}
