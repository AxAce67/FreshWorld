<div align="center">

<img src=".github/icon.png" width="96" height="96" alt="">

# FreshWorld

Makes resource worlds new at set times and lets players in when they are ready (Minecraft plugin, Paper / Purpur)

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/FreshWorld/ci.yml?branch=main&label=build)](https://github.com/AxAce67/FreshWorld/actions/workflows/ci.yml) [![release](https://img.shields.io/github/v/release/AxAce67/FreshWorld?include_prereleases&label=release)](https://github.com/AxAce67/FreshWorld/releases) [![license](https://img.shields.io/github/license/AxAce67/FreshWorld)](LICENSE)<br>
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%E2%80%9326.3-62B47A) ![server](https://img.shields.io/badge/server-Paper%20%7C%20Purpur-1E88E5) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00)

**English** | [日本語](README.ja.md)

</div>

Download: [CraftShelf](https://shelf.aki.sh/en/p/freshworld) · [GitHub Releases](https://github.com/AxAce67/FreshWorld/releases)

Give players a separate world to mine and gather materials in. On the schedule you set, FreshWorld deletes that resource world and generates fresh terrain without restarting the server.

<img src=".github/images/world.jpg" width="100%" alt="A new resource world">

## Features

- Reset every week, every few days, every few hours or every month. Skip the next scheduled reset or start one immediately
- Players are warned in the chat before a reset. When the time comes, those inside go back to where they came from, and then the worlds are deleted
- Nobody gets in until all of the terrain is generated. [Chunky](https://modrinth.com/plugin/chunky) does it if it is there, otherwise the server itself
- The next worlds can be made in the background before a reset. When the time comes they are swapped in, so that the wait is short (off by default)
- A border at the edge of each world, from [ChunkyBorder](https://modrinth.com/plugin/chunkyborder) if it is there
- Discord hears of the warnings, the start of a reset, how far the generation is, and the opening
- Run commands of your own before a reset, when the worlds are there, and when they open
- Game rules, the difficulty and Paper's settings per world are carried over to the next world
- If the server crashes in the middle, it goes on from there at the next start

## Getting started

1. Put the jar in `plugins/` and start the server. Nothing is made yet.
2. Set the size and the times in `plugins/FreshWorld/config.yml`, then run `/freshworld reload`.
3. Run `/freshworld create resource` to make the worlds. They open when they are generated, and `/resource` takes players there.

How long generating takes depends on the size and the server. Start small to try it out.

### On a server that is only for resources

With `entry.mode: join`, everyone who joins goes straight to the resource world. `while-preparing` says what happens while it is being made:

- `wait`: players wait in the main world. A bar at the top shows how far it is, and they are moved when it is done
- `kick`: nobody can join. They see why, and how far it is

<img src=".github/images/en/wait.jpg" width="100%" alt="Waiting in the main world, with a bar for how far it is">

The world the server made at first (`world`) stays as the place to wait. It is never reset.

### Skip one reset

If an event will run past the next reset of `resource`, an admin can run `/freshworld skip resource`. Check the next scheduled reset with `/freshworld`.

### Before a mining trip

Run `/freshworld` to check the destination and its next reset. In command mode, run `/resource` to leave and repeat it to return to your starting point. Store anything you want to keep in a chest back home before the reset.

![Generation progress, new terrain and the next reset](docs/images/trip-en.gif)

### From a forest to the badlands

When the reset starts, the player leaves the forest and returns to the village. An admin checks progress with `/freshworld`. Once the world opens, `/resource` takes the player into the badlands.

We manually reset a disposable world called `resource` and shortened the wait in the recording. A reset deletes the old terrain and builds. Use `/freshworld` on its own to check the schedule.

<details>
<summary>Watch · From a forest to the badlands</summary>

![Returning to the village during generation and entering the new badlands](docs/images/reset-en.gif)

</details>

## Commands and permissions

| Command | Permission | |
|---|---|---|
| `/resource [name]` | `freshworld.use` | Go to the resource world. Inside it: go back to where you were |
| `/freshworld` | `freshworld.admin` | The worlds and their next reset |
| `/freshworld create <name>` | `freshworld.admin` | Make the worlds for the first time |
| `/freshworld reset <name>` | `freshworld.admin` | Delete them and make new ones now (asks first) |
| `/freshworld skip <name>` | `freshworld.admin` | Leave out the next reset |
| `/freshworld open <name>` | `freshworld.admin` | Let players in before everything is generated |
| `/freshworld discord` | `freshworld.admin` | Send a test message to Discord |
| `/freshworld reload` | `freshworld.admin` | Reload config and messages |

<img src=".github/images/en/status.jpg" width="100%" alt="/freshworld: one world is open, the other is being generated">

Everyone has `freshworld.use`, operators have the others. With `freshworld.bypass` (operators) you get in while the worlds are not ready, and without a wait.

## Configuration

The default radius is 2,000 blocks in the overworld and 1,000 in the Nether and the End. In one test on a Mac with no players online and no Chunky, generation took about 31 minutes and used about 900 MB.

These are in `plugins/FreshWorld/config.yml`, with comments.

| Option | Default | |
|---|---|---|
| `language` | `auto` | Language of the messages. `auto` is each player's game language |
| `update-check` | `true` | Tell admins and the console when a new version is out |
| `time-zone` | none | For the times, such as `Asia/Tokyo`. Empty: the server's own |
| `worlds.<name>.name` | none | The name players read |
| `worlds.<name>.schedule` | `every monday 04:00` | When to reset (see below) |
| `worlds.<name>.dimensions` | all three | Which of `normal`, `nether` and `the_end` to make |
| `worlds.<name>.radius` | `2000` | Blocks from the middle to the edge. `nether-radius` for the Nether, `end-radius` for the End |
| `worlds.<name>.pregenerate` | `true` | Generate all of the terrain before opening |
| `worlds.<name>.prepare-ahead` | none | How long before a reset the next worlds are begun, such as `6h` or `1d` (see below) |
| `worlds.<name>.border` | `true` | Put a border at the edge |
| `worlds.<name>.seeds` | none | Seeds to use in turn. Empty: another one every time |
| `entry.mode` | `command` | Players go with `/resource` (`command`), or everyone who joins goes there (`join`) |
| `entry.while-preparing` | `wait` | With `join`, while the worlds are made: let players wait (`wait`) or not join (`kick`) |
| `entry.place` | `random` | Where players arrive: anywhere inside (`random`) or always the same place (`spawn`) |
| `entry.wait` | `3` | Seconds until `/resource` moves you |
| `pregenerate-with`, `border-with` | `auto` | What to use: `chunky`, `server` or `auto` |
| `warnings` | `[1d, 1h, 10m, 1m]` | How long before a reset players are warned |
| `discord.webhook` | none | URL of a Discord webhook. Anyone who has it can post, so keep it to yourself |
| `discord.language` | `en` | Language on Discord, `en` or `ja` |
| `discord.mention` | none | Whom to mention for warnings and the opening, such as `@everyone` or `<@&role id>` |
| `discord.progress` | `true` | Show how far the generation is by editing the message |
| `commands.closing` | none | Commands to run when a reset begins |
| `commands.created` | none | Commands to run when the worlds are there, before they are generated |
| `commands.ready` | none | Commands to run when the worlds open |

After upgrading, the first load preserves existing reset times and records the current time zone. Later zone changes keep the scheduled local date and time, including skipped weeks. Hourly intervals keep the same instant. Check the next reset after reloading.

### Schedules

| Written as | Meaning |
|---|---|
| `every monday 04:00` | Mondays at 4 |
| `every 30 days 04:00` | Every 30 days at 4. Also `every 2 weeks 04:00` |
| `every 12 hours` | Every 12 hours |
| `monthly 1 04:00` | On the first of each month at 4 |
| `never` | Not by itself |

If the time comes while the server is off, the reset happens at the next start.

### Making the next worlds ahead

With `prepare-ahead: 6h`, the next worlds are begun 6 hours before the reset under another name (`resource_next` and so on). Players can still use the worlds of now. When the time comes, those are deleted and the ones made ahead take their place.

- Until the reset, the worlds take about twice the space
- They are generated while people play, so the server has more to do. Without Chunky it goes slowly while anyone is online
- What is not done in time is generated after the swap, before the worlds open

### Space on the disk

Before worlds are made, the free space on the disk is compared with roughly what generating them takes. If there is not enough, the worlds of now are not deleted, and the admins and Discord are told.

### In your commands

`{world}`, `{nether}` and `{end}` become the names of the worlds, `{set}` the name in the config, `{season}` how many times it has been made, and `{seed}` the seed.

```yaml
commands:
  ready:
    - "say {world} is open"
```

To change messages, create `plugins/FreshWorld/lang/messages_en.properties` with only the ones you want to change.

### On scoreboards and the like

With [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi), other plugins can show these.

| Placeholder | What it is |
|---|---|
| `%freshworld_left%` | The time until the next reset, such as `2 days 3 hours` |
| `%freshworld_seconds%` | The same in seconds, `-1` if none is planned |
| `%freshworld_next%` | The date and time of the next reset |
| `%freshworld_state%` | open, being made new, or not made yet |
| `%freshworld_percent%` | How far the generation is; `100` while open |
| `%freshworld_season%` | How many times the worlds have been made |
| `%freshworld_name%` | The name that players read |

They are about the first worlds in the config. For others, put their name behind, as in `%freshworld_left_mining%`.

## How other worlds are kept safe

- Only folders that FreshWorld made are deleted. It puts a file `freshworld.txt` in them as a mark. If there is already a world with the same name, it does nothing and says so.
- Nothing is made until you run `/freshworld create`.
- A reset deletes everything placed in that world, including what is in chests, and it cannot be undone. Inventories and ender chests stay.

Every change to the code is tried on real servers with a bot: making and resetting worlds, portals, crashes in the middle and more.

## Requirements

- Paper 1.21.1 to 26.3, or a fork such as Purpur. Not Spigot or Folia
- Java 21 or later
- Messages in English and Japanese, following each player's game language
- Sends anonymous usage statistics (server version, number of players and the like) to [bStats](https://bstats.org). To turn it off, set `enabled: false` in `plugins/bStats/config.yml`
- Asks [CraftShelf](https://shelf.aki.sh) twice a day whether there is a new version. It sends only the versions of this plugin and of Minecraft. To turn it off, set `update-check: false` in `config.yml`

## Building

```bash
./gradlew build                     # jar in build/libs, runs the unit tests
./gradlew runServer                 # a test server
scripts/e2e-test.sh 1.21.1 1.21.11  # tests on real servers with a bot (needs Node.js)
```

Set `CHUNKY_JAR=/path/to/Chunky.jar`, `CHUNKYBORDER_JAR` and `PAPI_JAR` to test with those plugins too.

## License

[MIT](LICENSE)
