# Changelog

All notable changes to this project are documented here. Versions follow
[Semantic Versioning](https://semver.org/).

## 0.1.1 - 2026-12-27

### Fixed

- After a change of the radius in the config, `/resource` no longer leads outside the border of the world that is still there
- While nobody can join (`while-preparing: kick`), players with `freshworld.bypass` can, not only operators
- After a restart in the middle of a reset, the message on Discord goes on showing the progress
- With ChunkyBorder, `border: false` removes the border at the next reset; before, the old one stayed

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
