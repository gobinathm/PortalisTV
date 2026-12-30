# Roadmap

Foundation first: no user-facing feature is built until security, storage, CI and the protocol test harness are in place (M0–M2).

## M0 — Foundation
- [x] Gradle setup: version catalog, `build-logic` convention plugins, dependency verification
- [x] Module skeleton (see [ARCHITECTURE.md](ARCHITECTURE.md#modules))
- [x] Hilt, design-system tokens, a D-pad navigable placeholder home
- [x] `:core:security`: Keystore + Tink key management; redacting logger in `:core:common`
- [x] CI: build, lint, detekt, unit tests, CodeQL, dependency review, Dependabot
- [x] `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, issue and PR templates
- [x] Verified on a TV emulator or device

## M1 — Profiles
- [x] Encrypted Room database (SQLCipher) with migration tests
- [x] Create/edit profiles with the full identity and firmware catalog
- [x] Encrypted export and import

## M2 — Protocol
- [x] Stalker client: discovery, handshake, profile, genres, channels, stream links
- [x] `tools/mock-portal` with legal test streams; `tools/portal-check` for real portals
- [x] Fixture-based tests, and end-to-end tests against the mock portal
- [x] Verified against a real portal; reply shapes recorded as synthetic fixtures

## M3 — Player
- [x] libVLC playback, on-screen controls, audio and subtitle tracks, aspect ratio
- [x] Configurable network caching and decoding; picture-in-picture; external player

## M4 — Live TV
- [x] Categories, channel grid, zapping, favorites, now/next
- [ ] Meets the scroll performance budget (see M9)

## M5 — Movies & Series
- [x] Paged grids, detail pages, resume, continue watching
- [x] Search (titles and actors, on portals that support it) and a year filter

## M6 — EPG
- [x] Timeline guide with smooth two-dimensional scrolling
- [x] Guide-style Live TV: browse a category as a TV guide, with each channel's programmes along a timeline

## M7 — Customization
- [x] Themes and accent, home-row editor, key mapping, parental lock
- [x] Language categories written in their own script (हिन्दी, தமிழ், …) on Home and in the category rail

## M8 — Hardening & v1.0
- [x] Performance pass for v1.0. P95 frame time with `ScrollBenchmark` on the Google TV Streamer: channel list 29 → 19 ms, On Demand grid 34 → 22 ms, TV guide 49 → 27 ms. What changed: the backdrop is one cached texture pass; On Demand loads three pages per update; model classes are stable for Compose; the category rail no longer redraws on page loads or focus moves; posters and guide blocks are plain modifiers instead of the TV `Card` and `Surface`; the guide measures its timeline width once instead of per row. On a Chromecast with Google TV HD, On Demand P95 went 77 → ~50 ms
- [x] License audit, complete [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)
- [x] In-app About screen: version, privacy summary, third-party notices
- [x] Install guide followed from a clean clone on macOS, installed on a Google TV Streamer
- [x] Release builds can play: R8 keep rules for libVLC (minified builds crashed on the first stream)
- [x] Runs on an older, low-memory box: Chromecast with Google TV HD (32-bit, 1.4 GB), with light mode switched on automatically
- [x] v1.0.0 tag

## M9 — v1 polish
- [x] On demand above Live TV on Home; Live and on-demand tiles told apart at a glance (LIVE badge and rings, play button and film edges)
- [x] A picture and colours for every language the app knows, drawn for this project
- [x] Player: picture size applies on every channel, 115 % and 133 % zoom, skipping while paused starts playback again, Back leaves in one press
- [x] Black theme is fully black, for OLED TVs
- [x] On Demand opens on rows: Continue watching, My list, Recently added, and one per category, a language's together and those watched lately first, and a poster opens to show its title's details while it's focused. A language on Home opens at its rows; See all opens the category, with the rest of its language a press away
- [x] Catch-up: go left in the TV guide to past programmes and play them, with pause and skipping, on portals that keep them
- [x] Home and the channel list keep their place: Back returns to the tile, card or channel that was opened
- [x] A large On demand language opens faster: titles show as its categories load, a few at a time, instead of after all of them, and the category lists Home loaded are reused (Hindi, timed on the TV: first titles after 3–4 s instead of 15–25)
- [x] People profiles: the portal moved to Settings; each person has their own history, My list, favorites and recent channels, and an optional Kids switch (no adult content, PIN to leave)
- [x] Player: the seek bar can be moved while the controls are showing; OK shows smaller controls without pausing
- [ ] Meet the 16 ms [scrolling budget](ARCHITECTURE.md#performance-budget) everywhere (M4). Rows just off screen are now prepared between key presses: channel list P95 16.6 → 14.6 ms on the Google TV Streamer (one run each). By Android's own frame statistics, which count more of each frame, the On Demand grid went from 31 to 20 ms and the guide from 30–32 to 21–26 ms (two runs each way). Before that, rows that appeared in one frame spent most of it laying out text and drawing images, in the grid and the guide

## v1.1
- [ ] Release build on Linux and Windows (CI job `install-guide`, needs a first run)
- [ ] Timeshift: pause and rewind a live channel (catch-up covers programmes that are over)
- [ ] Programme reminders

## Later (TODO)
No version assigned yet unless noted.
- [ ] **Signed release APKs** on GitHub Releases: per-ABI APKs, SHA-256 checksums, build attestations, published signing-certificate fingerprint, Obtainium support. Requires developer registration where Android developer verification is enforced.
- [ ] **Bring back the hidden profile settings, each once it works.** They were shown but did nothing, so the profile form no longer has them. Profiles and backups still keep their values, so a switch someone turned on earlier takes effect as soon as the code reads it; decide then whether to reset it.
  - [ ] UDPXY: switch, address and multicast protocol (3 settings). Check the address again when saving, and add UDPXY back to README.md
  - [ ] External player: which keys it sends back, Back, Exit and OK (3 settings)
  - [ ] Ministra compatibility mode
  - [ ] "Let the portal detect an emulator"
- [ ] Optional, off-by-default "new version available" check that only notifies; comes with release APKs
- [ ] Android TV home-screen channels
- [ ] Remote control from a phone (pairing code and TLS)
- [ ] Google Play listing (possible; nothing in the architecture prevents it)
- [ ] **Decide:** which shared settings become per person. Shared for now: theme and accent, Home row order, remote buttons, audio and subtitle languages. Decide after two weeks of family use of people profiles, or before the v1.1 tag, whichever comes first. Move a setting only if two people actually change it back and forth; audio and subtitle languages are the likeliest, remote buttons the least (one remote)
- [ ] Decide with it: back up each person's history, My list and favorites too (backups carry portals and people today)
- [ ] Decide: Media3/ExoPlayer as a second player engine (v1 or later; libVLC and the external-player option cover playback today)
- [ ] **v2 (or never):** additional content sources (M3U, Xtream), behind the existing `ContentSource` interface
- [x] Channel logos for your own build, matched by name in the iptv-org database at build time (`tools/logo-pack`); never committed, optional per build
- [x] Recently watched channels on Home
- [x] My list for movies and series: a category pinned first in On Demand and on Home's On demand row (no extra Home row); add from the title's page or by holding OK on a poster
- [x] Sleep timer in the player
- [x] Light mode on TVs with 2 GB of memory or less: flat backdrop, no focus animations, smaller image cache
- [x] **Tablets and touch** (landscape, regular tablet sizes): tap and long-press on every screen, tap and swipe in the player, hints that say "tap" when used by touch

## Not planned
- Portrait and phone-size layouts: landscape on TVs and regular tablets is enough
