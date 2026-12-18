# Stowaway

<img src="src/main/resources/assets/stowaway/icon.png" width="96" align="right" alt="Stowaway icon">

Press one key to stow items from your inventory into nearby chests that **already contain the same item**.
Come back from a mining trip, stand in your storage room, press **G**: cobblestone goes to the cobblestone chest,
iron to the iron chest, and everything else stays with you.

![Minecraft 26.4](https://img.shields.io/badge/Minecraft-26.4-green) ![Fabric](https://img.shields.io/badge/loader-Fabric-blue)

## Features
- **One key** (`G` by default, rebindable): stows matching items into chests, barrels, shulker boxes and your ender chest within 8 blocks
- **Preview**: hold the key to outline the containers that would receive items, release to stow, sneak while releasing to cancel
- **Undo** (`U`): changed your mind? The last stow comes back to your inventory (for 10 seconds)
- **Restock** (`R`): tops up your hotbar and offhand stacks (torches, food, blocks) from nearby chests
- **Slot locking** (`K` in your inventory): locked slots get a gold frame and are never stowed
- **"Stow here" button** next to chest, barrel, ender chest and shulker box screens
- **Only where it belongs**: an item only goes into containers that already hold that exact item (same enchantments/components); tops up existing stacks first, then free slots, nearest container first
- **Similar items** (optional): any log with logs, any ore with ores, enchanted books together. Exact matches always come first
- **Safe**: your **hotbar** (optional), **armor**, **offhand**, **held item** and **locked slots** are never moved
- **Feedback**: "Stowed 214 items into 5 containers" above the hotbar, and gold trails to each container that received items
- **Respects** vanilla container locks and land claims (see below), and never opens unopened loot chests (which would generate their loot)
- **Settings**: range (1–16), hotbar, container types, similar items, preview, button, trails. `/stowaway config` or Mod Menu's gear button

## Singleplayer and servers
Moving items into chests happens on the **server**:
- **Singleplayer**: works automatically.
- **Multiplayer**: the **server needs Stowaway installed too**. If it doesn't, pressing the key just says so; nothing breaks.

**Land claims**: Stowaway skips containers you aren't allowed to use according to claim/protection mods that support
[Common Protection API](https://github.com/Patbox/common-protection-api) (bundled inside Stowaway, MIT license; nothing to install).
Mods that don't support it aren't detected.

### Server settings
`config/stowaway-server.json` is created on first start (in singleplayer it applies to your worlds too). Restart to apply changes.

| Setting | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Turn every Stowaway action off |
| `maxRange` | `16` | Largest radius players may use (1–16) |
| `cooldownTicks` | `10` | Minimum time between two actions (20 ticks = 1 s) |
| `allowEnderChest`, `allowSimilarItems`, `allowRestock`, `allowStowHere`, `allowUndo` | `true` | Turn single features off |
| `undoSeconds` | `10` | How long a stow can be undone |
| `respectClaims` | `true` | Skip containers in claims the player can't use |
| `allowedPlayers` | `[]` | Player names allowed to use Stowaway; empty means everyone |

## Controls and commands
| Key / command | Action |
|---|---|
| `G` (tap) | Stow now |
| `G` (hold) | Preview, release to stow, sneak + release to cancel |
| `U` | Undo the last stow |
| `R` | Restock hotbar and offhand |
| `K` (in your inventory, pointing at a slot) | Lock / unlock that slot |
| `/stowaway help` | In-game guide |
| `/stowaway now` · `undo` · `restock` | Same as the keys |
| `/stowaway unlockall` | Unlock every slot |
| `/stowaway config` | Settings screen |

Rebind the keys in Options → Controls → Key Binds → Stowaway.

## Files
- `config/stowaway.json`: your settings and locked slots
- `config/stowaway-server.json`: server limits (see above)

## Requirements
- Minecraft 26.4, Fabric Loader 0.20.1+, Fabric API
- Optional: [Mod Menu](https://modrinth.com/mod/modmenu)

## Project structure
```
src/main/java/dev/marso16/stowaway/
├── Stowaway.java             common entrypoint: network messages, server-side handler, cooldowns
├── network/
│   ├── Mode                  stow, preview, undo, restock, stow here
│   ├── StowRequestPayload    client -> server: mode + preferences + locked slots
│   └── StowResultPayload     server -> client: outcome + containers involved
├── stow/
│   ├── Stower                stow, preview, restock, stow here (server side)
│   ├── UndoHistory           each player's last stow, for undo
│   └── ItemGroups            "similar items" tag list
├── client/
│   ├── StowawayClient        client entrypoint: keys, hold-to-preview, welcome tip
│   ├── StowFeedback          messages, trails, preview outlines
│   ├── SlotLocks             lock key + gold frames in inventory screens
│   ├── StowHereButton        button next to container screens
│   └── StowawayCommand       /stowaway
└── config/
    ├── StowawayConfig        client settings file
    ├── StowawayConfigScreen  settings screen
    ├── ServerConfig          server settings file
    └── ModMenuIntegration    Mod Menu gear button
```

## Building
Requires JDK 25: `./gradlew build`. The jar is in `build/libs/` (ignore `-sources.jar`).
The icon is generated by `python3 tools/make_icon.py`.

## License
GPL-3.0. See [LICENSE](LICENSE). Bundles [Common Protection API](https://github.com/Patbox/common-protection-api) by Patbox (MIT).
