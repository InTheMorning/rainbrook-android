# Current Decisions

This file is the index of the current decisions of Rainbrook for Android. It answers what binds a change today
(`project-baseline` skill, section "A Binding Rule Lives In A Decision Record").

The gate `scripts/check.sh` runs `check_adr_links.py` of the `project-baseline` skill with `--bar-from 0001`. Each
ADR has a `- Bar:` line or a `- Supersedes:` line.

| ADR | Title | Status |
| --- | --- | --- |
| [ADR 0001](adr/0001-the-repository-the-application-id-and-the-sdk-levels.md) | The repository, the application ID and the SDK levels | accepted |
| [ADR 0002](adr/0002-the-first-distribution-path-is-f-droid.md) | The first distribution path is F-Droid | accepted |
| [ADR 0005](adr/0005-the-saved-filter-setting.md) | The saved filter setting | accepted |
| [ADR 0006](adr/0006-the-state-icons-come-from-material-symbols.md) | The state icons come from Material Symbols | accepted |
| [ADR 0007](adr/0007-a-removal-shows-the-undo-pill.md) | A removal from the Library shows the undo pill | accepted |
| [ADR 0008](adr/0008-the-live-tab-has-three-segments-and-stations-from-a-feed.md) | The Live tab has three segments and stations from a feed | accepted |
| [ADR 0009](adr/0009-personal-playlists-and-private-feeds-come-from-the-crate.md) | Personal playlists and private feeds come from the crate | accepted |
| [ADR 0010](adr/0010-downloads-run-in-workmanager-and-the-rules-come-from-the-crate.md) | Downloads run in WorkManager and the rules come from the crate | accepted |
| [ADR 0011](adr/0011-the-wallet-connection-is-encrypted-with-a-keystore-key.md) | The wallet connection is encrypted with a Keystore key | accepted |
| [ADR 0012](adr/0012-the-pages-the-tray-and-the-player-have-the-iphone-look.md) | The pages, the tray and the player have the iPhone look | accepted |
| [ADR 0013](adr/0013-the-tabs-the-library-the-player-and-the-back-behavior.md) | The tabs, the Library, the player and the back behavior | accepted |
| [ADR 0014](adr/0014-covers-stay-visible-and-animated-covers-move.md) | Covers stay visible and animated covers move | accepted |
| [ADR 0015](adr/0015-the-node-address-setting.md) | The node address setting | accepted |
| [ADR 0016](adr/0016-playback-starts-again-after-the-service-ends.md) | Playback starts again after the service ends | accepted |
| [ADR 0017](adr/0017-the-next-queue-track-loads-before-the-current-track-ends.md) | The next queue track loads before the current track ends | accepted |
| [ADR 0018](adr/0018-one-loader-fills-the-audio-cache-of-each-track-file.md) | One loader fills the audio cache of each track file | accepted |

The archive `adr/archive/` holds the superseded decisions. Read them for research only.
