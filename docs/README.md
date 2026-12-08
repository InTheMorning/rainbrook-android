# Current Decisions

This file is the index of the current decisions of Rainbrook for Android. It answers what binds a change today
(`project-baseline` skill, section "A Binding Rule Lives In A Decision Record").

The gate `scripts/check.sh` runs `check_adr_links.py` of the `project-baseline` skill with `--bar-from 0001`. Each
ADR has a `- Bar:` line or a `- Supersedes:` line.

| ADR | Title | Status |
| --- | --- | --- |
| [ADR 0001](adr/0001-the-repository-the-application-id-and-the-sdk-levels.md) | The repository, the application ID and the SDK levels | accepted |
| [ADR 0002](adr/0002-the-first-distribution-path-is-f-droid.md) | The first distribution path is F-Droid | accepted |
| [ADR 0003](adr/0003-the-navigation-the-player-and-the-back-behavior.md) | The navigation, the player and the back behavior | accepted |
