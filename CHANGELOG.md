# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [1.21.1-0.14.2] - 2027-01-02

### Fixed

- 4-7 second delay when first jumping back in time after re-entering the game

## [1.21.1-0.14.1] - 2027-01-02

### Fixed

- Furnace and furnace-like blocks state tracking after re-entering the world
- Happy new year everyone!!! =3

## [1.21.1-0.14.0] - 2026-12-30

### Added

- Sleep tracking
- hudMode config (wip)

### Fixed

- Blocks tracking & mocap recordings optimization

## [1.21.1-0.13.7] - 2026-12-28

### Changed

- Even more compact & optimized HUD
- Neoforge update from 21.1.217 to 21.1.252

## [1.21.1-0.13.6] - 2026-12-26

### Fixed

- Past selves take suffocation damage when rewinding their state in time
- HUD disappears when chat is open

## [1.21.1-0.13.5] - 2026-12-26

### Fixed

- 2-5 seconds delay during the first time jump after entering the world

## [1.21.1-0.13.4] - 2026-12-25

### Changed

- Journal files are now gzip compressed (optimization alert!!!)
- Timeline metadata split into multiple files

## [1.21.1-0.13.3] - 2026-12-24

### Changed

- Retextured HUD
- Removed compact HUD (because default one is already pretty compact)
- Removed Dark Theme
- Small UI polishes

### Fixed

- The hud overlaps active effect icons
- pastSelfLookaheadTicks config value
- HUD position anchors

## [1.21.1-0.13.2] - 2026-12-3

### Changed

- Projectiles now have full game physics (allowed to partially optimize their tracking)

### Fixed

- Mobs spawned by spawn eggs do not appear when jumping back in time
- Bossbars now sync correctly with frequent time jumps
- Flickering and endless appearance of projectiles if they were spawned by mobs

## [1.21.1-0.13.1] - 2026-12-2

### Added

- Past selves can now hit players

### Changed

- Reworked mod config

### Fixed

- Decorative items duplication on breaking by past self 
- Paintings do not rollback in time if they were placed before the start of the timeline.

## [1.21.1-0.13.0] - 2026-12-1

### Changed

- Mod data files now use 'timetravel_rewritten' folder instead of the world's root folder 

### Fixed

- Time jumps are not displayed in the gui after re-entering the world
- Time jumps that occurred after killing past self do not disappear from the gui

## [1.21.1-0.12.1] - 2026-11-30

### Added

- MCA Compatibility

### Changed

- Migrate to pure neoforge architecture (allowed to remove almost 20 mixins)
- Improved interaction with modded weapons, damage types, and item pickups

### Fixed

- Crash when exiting the world
- Modded entities movement in replay state
- Rendering incompatibility issues with player model mods (such as cpm)

## [1.21.1-0.12.0] - 2026-11-1

### Added

- Fire tracking

### Changed

- Overall optimization
- Mod icon

## [1.21.1-0.11.5] - 2026-10-25

### Fixed

- Creeper explosion effects
- Redstone update edgecases
- Dispenser block duplication
- Vehicles not spawning after creeper's explosion rewind
- Pistols & projectiles

## [1.21.1-0.11.4] - 2026-10-24

### Changed

- Timeline chat messages now optional
- Timeline hud is now scrollable

### Fixed

- Mob hurt visuals from past self hits

## [1.21.1-0.11.3] - 2026-10-24

### Added

- Combat roll, Better Combat and Emotecraft compat
- Gliders, Immersive Aircraft and Civillian Aviation compat
- Iron's Spells 'n Spellbooks (huge wip, much bugs)

### Changed

- Timeline hud

### Fixed

- Paradox death chain
- oldSfx delay

## [1.21.1-0.11.2] - 2026-10-22

### Added

- Mod API (wip)
- Past Selves attribute, fishing and ender pearl tracking

### Changed

- Past Self category in client-side mod config

### Fixed

- Ender Dragon bossbar incorrect update though timeline & unskippable death cutscene
- Mobs tame/sit/collar/anger rewind
- Saddle remain on horse after travel back in time before taming the horse

## [1.21.1-0.11.1] - 2026-10-21

### Added

- Past self time jump vfx

### Changed

- New time jump sfx by Remedy Hearts

### Fixed

- doDaylightCycle=false gamerule does nothing
- Spawners duplicating mobs on replay

## [1.21.1-0.11.0] - 2026-10-20

### Added

- Weather bossfight support
- End Dragon (huge wip) and Warden (mid wip) bossfights support

### Fixed

- Golems duplicated spawn and flying pumpkin that kills them

## [1.21.1-0.10.8] - 2026-10-19

### Added

- Mod config

### Changed

- More accurate variable and method namings
- Optimized past selves, blocks, items, redstone, mobs, vehicle tracks

### Fixed

- Items restoration when jumping forward after an item destruction event

## [1.21.1-0.10.7] - 2026-10-19

### Added

- Dropped items record

### Changed

- Code structure refactoring (it wont increase the performance but speed up the development!)

### Fixed

- Past selves get hurt when jumping through time in caves
- Past selves do not deal enough damage to break carts/boats
- Loot duplication on containers destruction

## [1.21.1-0.10.6] - 2026-10-18

### Added

- Past selves now tracking player's hp

### Fixed

- Mobs loot did not disappear if the player skipped the moment in time at which they were picked up
- Creeper's explosion ignores past selves shields
- Reduced chance of time desync of mobTrailJournal

## [1.21.1-0.10.5] - 2026-10-18

### Added

- WeatherJournal that records and rewinds weather

### Fixed

- Vehicle trajectories lost on rejoin & proper timeline protection
- Vehicle container polled twice per tick
- Past selves voices is playing even if the world is paused

## [1.21.1-0.10.4] - 2026-10-18

### Added

- MobStateJournal that records and rewinds mobs nbt state more precisely (villager trades, enderman blocks, equipment,
  taming etc)

### Fixed

- Leaves rewind when cut them with shears

## [1.21.1-0.10.3] - 2026-10-18

### Fixed

- Fixed desync when killing an out-of-time mob while other clones are replaying

## [1.21.1-0.10.2] - 2026-10-17

### Added

- Text when attempting to kill a doomed mob

### Fixed

- Desync hat occurs when killing a mob that will canonically die later
- Dropped items will not disappear if the player missed the event from which they appeared

## [1.21.1-0.10.1] - 2026-10-17

### Changed

- Journals optimization (O (1) entity lookup & cached state/nbt parsing)

## [1.21.1-0.10.0] - 2026-10-17

### Added

- Item frames, pictures, armor stands and end crystals tracking

### Changed

- File `timetravel_rewritten_armor_stands.json` replaced by `timetravel_rewritten_entity_states.json` so the old file
  need to be renamed

### Fixed

- Furnace-like blocks data dupe after jumping forward in time

## [1.21.1-0.9.5] - 2026-10-17

### Changed

- /timetravel reset confirm -> /timetravel reset
- Hotkeys category rename

### Fixed

- Loot and xp pickup by past selves
- Xp travelling back in time
- Drop duplication
- Mobs from unloaded chunks registration
- Creeper explosion rewind
- Skeleton bow attack stacking over multiple time travels

### [Contributors]

- Fl1s

## [1.21.1-0.8.9] - 2026-10-16

### Added

- Predetermined doomed mobs death position and slow approach to it

### Changed

- Better past selves advancement tracking
- Optimized simple voice chat
- Timeline spawn queue

### Fixed

- Infinite cooldown after re-entering the world
- Record arrows, lingering potions, and other consumables
- TNT and its cascading changes (affected blocks)
- Redstone and mechanisms animation & state update
- Record blocks data
- Time travel data leak across the worlds
- Container dupe
- Timeline mob spawning

### [Contributors]

- Fl1s
