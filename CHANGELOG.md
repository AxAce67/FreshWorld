# Changelog

All notable changes to this project are documented here. Versions follow
[Semantic Versioning](https://semver.org/).

## 0.2.2 - 2026-12-30

### Fixed

- Included the bStats license in the plugin jar

## 0.2.1 - 2026-12-30

### Fixed

- A scheduled reset could start even when the server failed to save its progress
- Skipping a reset or opening a world could appear to work even when the change would be lost on restart

## 0.2.0 - 2026-12-27

### Added

- `prepare-ahead` makes the next worlds in the background while players are still in the ones of now, and a reset only swaps them; off by default
- Before anything is made or deleted, the free space on the disk is checked; if there is not enough, the worlds of now stay and the admins are told
- Placeholders for PlaceholderAPI, such as `%freshworld_left%` for the time until the next reset

## 0.1.1 - 2026-12-27

### Fixed

- After the radius was raised in the config, `/resource` could lead outside the border of the world that was still there
- While nobody could join (`while-preparing: kick`), players with `freshworld.bypass` who are not operators were turned away too
- After a restart in the middle of a reset, the message on Discord stayed at the progress of before
- With ChunkyBorder, the old border stayed after a change to `border: false`, also in the next world

## 0.1.0 - 2026-12-27

First version.

### Added

- Resource worlds (overworld, Nether and End) that are deleted and made again with new terrain, without a restart
- Resets every week, every few days, every few hours or every month; `/freshworld skip` leaves out the next one and `/freshworld reset` starts one now
- Warnings in the chat before a reset; players inside go back to where they came from
- Nobody gets in until all of the terrain is generated, by Chunky if it is there or by the server itself
- A border at the edge of each world, from ChunkyBorder if it is there
- `/resource` to go there and back
- For servers that are only for resources: everyone who joins goes there, and waits or cannot join while it is being made
- Messages on Discord for the warnings, the start, how far the generation is, and the opening
- Commands of your own before a reset, when the worlds are there, and when they open
- Game rules, the difficulty and Paper's settings per world are carried over to the next world
- After a crash in the middle of a reset, it goes on at the next start
- Sends anonymous usage statistics to bStats; turn it off in `plugins/bStats/config.yml`
- English and Japanese, in each player's language
