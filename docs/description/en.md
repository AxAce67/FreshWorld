Give players a separate world to mine and gather materials in. On the schedule you set, FreshWorld deletes that resource world and generates fresh terrain without restarting the server.

## Before and after a reset

### Visit a resource world

![A new resource world](../images/world.webp)

With the default settings, run `/resource` to go mining and run it again to return to where you left. Take anything you want to keep back home. Chests and buildings in the resource world disappear at the next reset.

### Where players wait during a reset

![Generation progress, new terrain and the next reset](../images/trip-en.gif)

Players return to their original location before the old world is deleted. On a dedicated resource server, a progress bar shows how much terrain is ready. Players enter automatically when generation finishes.

### From a forest to the badlands

![Returning to the village during generation and entering the new badlands](../images/reset-en.gif)

Resetting the test world sends the player back from the forest to the village. Check progress with `/freshworld`, then use `/resource` once it opens to see the new badlands. The recording skips most of the wait.

### An event overlaps a reset

For a world named `resource`, an admin can run `/freshworld skip resource` to skip just the next reset. Check the revised schedule with `/freshworld`.

## Features

### New worlds at set times

- Reset every week, every few days, every few hours or every month
- Skip the next scheduled reset or start one immediately
- Game rules, the difficulty and Paper's settings per world are carried over to the next world
- If the server crashes in the middle, it goes on from there at the next start

### Players in and out

- Players are warned in the chat before a reset
- When the time comes, those inside go back to where they came from, and then the worlds are deleted
- Nobody gets in until all of the terrain is generated

### Terrain and borders

- [Chunky](https://modrinth.com/plugin/chunky) generates the terrain if it is there, otherwise the server itself
- The next worlds can be made in the background before a reset. When the time comes they are swapped in, so that the wait is short (off by default)
- If disk space runs low, FreshWorld keeps the existing worlds and alerts admins
- A border at the edge of each world, from [ChunkyBorder](https://modrinth.com/plugin/chunkyborder) if it is there

### Messages and commands

- With [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi), scoreboards and the like can show the time until the next reset
- Discord hears of the warnings, the start of a reset, how far the generation is, and the opening
- Run commands of your own before a reset, when the worlds are there, and when they open

## Getting started

1. Put the jar in `plugins/` and start the server. Nothing is made yet.
2. Set the size and the times in `plugins/FreshWorld/config.yml`, then run `/freshworld reload`.
3. Run `/freshworld create resource` to make the worlds. They open when they are generated, and `/resource` takes players there.

How long generating takes depends on the size and the server. Start small to try it out.

### On a server that is only for resources

With `entry.mode: join`, everyone who joins goes straight to the resource world. While it is being made, players either wait in the main world or cannot join, as you choose.

## How other worlds are kept safe

- Only folders that FreshWorld made and marked are deleted. If there is already a world with the same name, it does nothing and says so
- **A reset deletes everything placed in that world, including what is in chests, and it cannot be undone.** Inventories and ender chests stay

## Commands

| Command | |
|---|---|
| `/resource` | Go to the resource world. Inside it: go back to where you were |
| `/freshworld` | The worlds and their next reset (admins) |
| `/freshworld create <name>` | Make the worlds for the first time (admins) |
| `/freshworld reset <name>` | Delete them and make new ones now (admins, asks first) |
| `/freshworld skip <name>` | Leave out the next reset (admins) |

The other commands, the permissions and the settings are in the [README](https://github.com/AxAce67/FreshWorld#readme).

## Requirements

- Paper 1.21.1 to 26.3, or a fork such as Purpur. It does not run on Spigot or Folia
- Java 21 or newer
- Messages are in English and Japanese, in the language of each player's game

### Connections to other sites

- Sends anonymous usage statistics (server version, number of players and the like) to [bStats](https://bstats.org). To turn it off, set `enabled: false` in `plugins/bStats/config.yml`
- Asks [CraftShelf](https://shelf.aki.sh) twice a day whether a new version is out. It sends only the versions of this plugin and of Minecraft. To turn it off, set `update-check: false` in `config.yml`
- Sends messages to Discord only if you set a webhook

This is a beta. If something is wrong, please report it on [GitHub](https://github.com/AxAce67/FreshWorld/issues).
