package net.busybee.clearlaggenhanced.modules.miscentitylimiter.listeners;

import net.busybee.clearlaggenhanced.ClearLaggEnhanced;
import net.busybee.clearlaggenhanced.core.Module;
import net.busybee.clearlaggenhanced.modules.miscentitylimiter.tasks.MiscEntitySweepService;
import net.busybee.clearlaggenhanced.core.scheduler.PluginScheduler;
import net.busybee.clearlaggenhanced.utils.ChunkUtils;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public class MiscEntityLimiterListener implements Listener {

    private final ClearLaggEnhanced plugin;
    private final PluginScheduler scheduler;
    private final Map<EntityType, Integer> caps;
    private final Set<String> worldFilter;
    private final boolean protectNamed;
    private final Set<String> protectedTags;
    private final MiscEntitySweepService notifier;

    public MiscEntityLimiterListener(ClearLaggEnhanced plugin, MiscEntitySweepService notifier, Module module) {
        this.plugin = plugin;
        this.scheduler = ClearLaggEnhanced.scheduler();
        this.notifier = notifier;

        protectNamed = module.getConfig().getBoolean("protect.named", true);
        protectedTags = new HashSet<>(module.getConfig().getStringList("protect.tags"));
        worldFilter = new HashSet<>(module.getConfig().getStringList("worlds"));

        caps = new EnumMap<>(EntityType.class);
        loadCaps(module.getConfig().getConfigurationSection("limits-per-chunk"));
    }

    private void loadCaps(@Nullable ConfigurationSection sec) {
        if (sec == null) {
            return;
        }

        for (String key : sec.getKeys(false)) {
            try {
                EntityType type = EntityType.valueOf(key.toUpperCase(Locale.ROOT));
                int cap = sec.getInt(key, -1);
                if (cap >= 0) caps.put(type, cap);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private boolean isWorldAllowed(@NotNull World world) {
        return worldFilter.isEmpty() || worldFilter.contains(world.getName());
    }

    private boolean exempt(@NotNull Entity entity) {
        if (isApiProtected(entity)) {
            return true;
        }
        if (protectNamed) {
            if (entity.customName() != null) return true;

            if (entity instanceof Item item) {
                ItemStack stack = item.getItemStack();
                if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
                    return true;
                }
            }
        }
        if (!protectedTags.isEmpty()) {
            for (String tags : protectedTags) {
                if (entity.getScoreboardTags().contains(tags)) {
                    return true;
                }
            }
        }

        return false;
    }

    // Only sees what the entity already carries when it is created, so the owning plugin has to mark it before spawning it.
    private boolean isApiProtected(@NotNull Entity entity) {
        return plugin.getApi().getProtections().isProtected(entity)
                || plugin.getEntityProtectionUtils().isMarkedByPlugin(entity);
    }

    private boolean overCapIfAdded(@NotNull Chunk chunk, @NotNull EntityType type) {
        Integer cap = caps.get(type);
        if (cap == null || cap < 0) {
            return false;
        }

        AtomicInteger count = new AtomicInteger(0);
        for (Entity entity : chunk.getEntities()) {
            // Another plugin's protected entities do not use up the players' cap.
            if (entity.getType() == type && !isApiProtected(entity)) {
                count.incrementAndGet();
            }
        }

        return count.get() >= cap;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntitySpawn(@NotNull EntitySpawnEvent event) {
        Entity entity = event.getEntity();
        if (!caps.containsKey(entity.getType())) {
            return;
        }

        if (!isWorldAllowed(entity.getWorld())) {
            return;
        }

        if (exempt(entity)) {
            return;
        }

        Chunk chunk = ChunkUtils.getChunkAtIfLoaded(entity.getLocation());
        if (chunk != null && overCapIfAdded(chunk, entity.getType())) {
            event.setCancelled(true);
            if (notifier != null) {
                notifier.notifyAdmins(chunk, entity.getType(), 0, true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingPlace(@NotNull HangingPlaceEvent event) {
        Hanging hanging = event.getEntity();
        if (!caps.containsKey(hanging.getType())) {
            return;
        }

        if (!isWorldAllowed(hanging.getWorld())) {
            return;
        }

        if (exempt(hanging)) {
            return;
        }

        Chunk chunk = ChunkUtils.getChunkAtIfLoaded(hanging.getLocation());
        if (chunk != null && overCapIfAdded(chunk, hanging.getType())) {
            event.setCancelled(true);
            if (notifier != null) {
                notifier.notifyAdmins(chunk, hanging.getType(), 0, true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleCreate(@NotNull VehicleCreateEvent event) {
        Entity entity = event.getVehicle();
        if (!caps.containsKey(entity.getType())) {
            return;
        }

        if (!isWorldAllowed(entity.getWorld())) {
            return;
        }

        if (exempt(entity)) {
            return;
        }

        Chunk chunk = ChunkUtils.getChunkAtIfLoaded(entity.getLocation());
        if (chunk != null && overCapIfAdded(chunk, entity.getType())) {
            scheduler.runAtEntity(entity, task -> entity.remove());
            if (notifier != null) {
                notifier.notifyAdmins(chunk, entity.getType(), 1, false);
            }
        }
    }
}
