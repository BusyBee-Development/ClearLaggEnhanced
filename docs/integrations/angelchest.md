---
id: angelchest
title: AngelChest
sidebar_position: 6
---

If [AngelChest](https://www.spigotmc.org/resources/88214/) is installed, ClearLaggEnhanced can keep the
holograms it shows over death chests. Clears leave them alone, and the
[Misc Entity Limiter](../features-modules/misc-entity-limiter.md) neither removes them nor counts them
towards an `ARMOR_STAND` cap.

## Turning it on

The protection is off by default. Enable it in `module/entity-clearing/config.yml`:

```yaml
extra-protections:
  angelchest: true
```

Then run `/lagg reload`. The toggle is read even while the Entity Clearing module is turned off.

## How it works

AngelChest puts an `angelchest:ishologram` key in the plugin data of every hologram armor stand.
ClearLaggEnhanced keeps any entity that carries that key. Nothing else about the entity matters, so
the holograms are kept even if `ARMOR_STAND` is not on the `whitelist` and the hologram has no name.

## Armor stand caps

AngelChest spawns a hologram's armor stand first and adds the key a moment later. If
`limits-per-chunk.ARMOR_STAND` in `module/misc-entity-limiter/config.yml` is set and the chunk is at
its cap, the new armor stand is blocked before the key is there, and the hologram never appears.
Leave `ARMOR_STAND` at `-1`, as it is by default, if you run AngelChest.

## Other plugins

For plugins without a toggle of their own, add the key they put on their entities to
`extra-protections.protected-pdc-keys`. Run `/data get entity` on one of them and look under
`BukkitValues` for the key. See [Entity Clearing](../features-modules/entity-clearing.md#extra-protections).
