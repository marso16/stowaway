# Changelog

## 1.1.0
- **Preview**: hold `G` to outline the containers that would receive items, release to stow; sneak while releasing to cancel. A quick tap still stows right away. Can be turned off.
- **Undo** (`U`, `/stowaway undo`): puts the last stow back in your inventory, for 10 seconds after it.
- **Restock** (`R`, `/stowaway restock`): tops up partial hotbar and offhand stacks from nearby containers.
- **Slot locking**: in your inventory, point at a slot and press `K`; locked slots (gold frame) are never stowed. `/stowaway unlockall` clears them.
- **"Stow here" button** next to chest, barrel, ender chest and shulker box screens.
- **Ender chest**: the nearest ender chest in range counts as a container (on by default).
- **Similar items** (optional, off by default): any log goes with logs, any ore with ores, enchanted books together, and so on. Exact matches are always filled first.
- **Land claims**: containers in claims you can't use are skipped, with protection mods that support Common Protection API (bundled, nothing to install).
- **Server settings** in `config/stowaway-server.json`: turn Stowaway or each feature off, max range, cooldown, undo time, allowed players.
- **Trails** are easier to see: thicker gold dust with a pulse that travels to each container, shown even with Particles set to Minimal. Undo and restock trails are blue and come back to you.

## 1.0.0
- First release: press `G` to stow inventory items into nearby chests, barrels and shulker boxes that already contain the same item.
- Hotbar (optional), armor, offhand and held item are never moved.
- Result message and particle trails to filled containers.
- Respects container locks; skips unopened loot chests.
- Settings screen (`/stowaway config`, Mod Menu), `/stowaway help`.
