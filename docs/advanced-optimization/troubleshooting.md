---
id: troubleshooting
title: Troubleshooting
sidebar_position: 4
---

## "Modules and the database are inactive" after startup

If console logs `Failed to initialize core services` followed by a note that modules/database are
inactive until `/lagg reload` succeeds, this means startup hit a bad config value — most commonly
an invalid `database.*` setting in `config.yml` (bad MySQL host/credentials, an out-of-range pool
size, etc. — see [Database Setup](../configuration/database-setup.md)'s validation rules). The
plugin deliberately does **not** crash on this; commands stay available so you can fix the config
without restarting. Fix the offending value and run `/lagg reload`.

## An integration shows "Dependency missing" in the Admin GUI

The target plugin isn't installed, isn't enabled, or (for
[GriefPrevention3D](../integrations/griefprevention3d.md) specifically) doesn't expose the API this
integration hooks into via reflection. Toggling the integration on in ClearLaggEnhanced doesn't
make it function until the actual dependency is present and enabled.

## Packet Limiter doesn't do anything

Confirm [ProtocolLib](https://www.spigotmc.org/resources/protocollib.1997/) is installed — Packet
Limiter is a hard requirement for it, not optional. Also confirm `modules.packet-limiter: true` in
`config.yml` (it's `false` by default).

## An admin isn't getting Packet Limiter violation notifications

Notifications need `CLE.packetlimit.notify` (or the old `clearlag.admin`); `CLE.admin` alone is not
enough. Also check `notify-admins: true` in `module/packet-limiter/config.yml`. See
[Commands & Permissions](../core-reference/commands-permissions.md).

## An entity I expected to be protected got cleared anyway

Work through this order:

1. Check whether it matches `whitelist` (entity type) or `item-whitelist` (dropped item material)
   in `module/entity-clearing/config.yml` — see [Entity Clearing](../features-modules/entity-clearing.md)
   and [Materials](https://busybeedev.net/docs/clearlaggenhanced/materials) for exact naming. Check the startup log for a warning listing
   whitelist entries the plugin didn't recognise; a misspelled entry protects nothing.
2. Check the relevant `protect-*` and `extra-protections.*` toggle is actually `true`. Ordinary
   farm animals (sheep, pigs, chickens, etc.) are **not** protected by default unless they're
   named, tamed, leashed, saddled, bred while the plugin was installed, or on the `whitelist`.
   Turn on `protect-passive-mobs` to protect all friendly mobs at once. To protect one specific
   entity, give it the `CLE_PROTECTED` scoreboard tag.
3. If you're relying on `extra-protections.oraxen` / `.nexo`: these are
   **best-effort, unverified** detection against a guessed internal key for those plugins, and may
   simply not match your installed version. Most modern furniture from these plugins uses Display
   entities anyway, which are already covered by the global `whitelist`, independent of these
   toggles — check whether the entity is a Display entity first. `extra-protections.items-adder`
   is different: it asks ItemsAdder itself, see [ItemsAdder](../integrations/itemsadder.md).
4. If you're relying on `extra-protections.mythic-mobs` or `.infernal-mobs`: these ARE verified
   against those plugins' actual metadata conventions, so if protection isn't working, double-check
   the toggle is `true` and the mob was actually spawned by that plugin (not a vanilla mob that
   happens to look similar). With the toggle `false`, name tags don't protect those plugins' mobs,
   though the `whitelist` still does; see [MythicMobs and InfernalMobs mobs](../features-modules/entity-clearing.md#mythicmobs-and-infernalmobs-mobs).
5. If it belongs to another plugin, run `/data get entity` on it and look under `BukkitValues`
   for a key such as `angelchest:ishologram`. Add that key to `extra-protections.protected-pdc-keys`.
   If hologram armor stands never appear at all, check the [Misc Entity Limiter](../features-modules/misc-entity-limiter.md):
   an `ARMOR_STAND` cap blocks them as they spawn, before the plugin has named or tagged them.
6. `protect-stacked-entities` only works if a [stacker plugin integration](../integrations/stacker-plugins.md)
   is installed, enabled, and actually reports the entity as stacked (stack size > 1) at clear time.

## The MSPT performance gate isn't blocking clears

If you're on Folia, this is expected — see [Folia Support](folia-support.md#the-one-thing-that-doesnt-work-on-folia).
On regular Paper or Purpur, check `/lagg clearstatus` for the gate's live MSPT reading against
your configured threshold and sustained-window progress.

## Still stuck

See [Getting Help](../support/getting-help.md).
