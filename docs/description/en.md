Makes resource worlds (overworld, Nether and End), and deletes and makes them again with new terrain at the times you set. The server does not restart. It works for resource worlds inside a survival server and for a server that is only for resources.

## How a reset goes

### A new world

![A new resource world](../images/world.webp)

When the time comes, the old world is deleted and one with new terrain is made. Players inside go back to where they came from first.

### Waiting until it is ready

![Waiting in the main world](../images/wait.webp)

Nobody gets in until all of the terrain is generated. On a server that is only for resources, a bar at the top shows how far it is, and players are moved when it is done.

### Seeing where it is

![One world is open, the other is being generated](../images/status.webp)

`/freshworld` shows whether a world is open or being generated, and when the next reset is.

## Features

### New worlds at set times

- Reset every week, every few days, every few hours or every month
- Leave out the next reset, or reset right now
- Game rules, the difficulty and Paper's settings per world are carried over to the next world
- If the server crashes in the middle, it goes on from there at the next start

### Players in and out

- Players are warned in the chat before a reset
- When the time comes, those inside go back to where they came from, and then the worlds are deleted
- Nobody gets in until all of the terrain is generated

### Terrain and borders

- [Chunky](https://modrinth.com/plugin/chunky) generates the terrain if it is there, otherwise the server itself
- The next worlds can be made in the background before a reset. When the time comes they are swapped in, so that the wait is short (off by default)
- Without enough space on the disk, the worlds of now stay and the admins are told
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
