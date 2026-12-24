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
- [ ] Meets the scroll performance budget (moved to v1.1)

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

## v1.1
- [ ] Meet the 16 ms [scrolling budget](ARCHITECTURE.md#performance-budget) everywhere (M4). Left: rows that appear in one frame spend most of it laying out text and drawing images, in the grid and the guide
- [ ] Release build on Linux and Windows (CI job `install-guide`, needs a first run)
- [x] On Demand opens on rows: Continue watching, Recently added, and one per language, with the focused title's details; See all opens a whole language
- [x] People profiles: the portal moved to Settings; each person has their own history, My list, favorites and recent channels, and an optional Kids switch (no adult content, PIN to leave)
- [ ] Catch-up and timeshift: play past programmes from the guide on portals that keep an archive
- [ ] Programme reminders

## Later (TODO)
No version assigned yet unless noted.
- [ ] **Signed release APKs** on GitHub Releases: per-ABI APKs, SHA-256 checksums, build attestations, published signing-certificate fingerprint, Obtainium support. Requires developer registration where Android developer verification is enforced.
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
