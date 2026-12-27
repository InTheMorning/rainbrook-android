# Task iphone-look-002: The Titles, The Status Line And The Skip Reasons Follow The iPhone

- Status: done. The visual check is open for the operator.
- Date: 2026-12-27
- Owning decision: ADR 0012 R-LOOK-2 items 3 to 5, R-LOOK-5 item 13 and R-LOOK-8 item 2
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The orchestrator session sent these points after the look at the two apps on 2026-12-27.

## Work

1. The root of **Live** and the root of **Search** show the large bold title. The other two roots show the small title.
2. Each opened page uses `PageBar`: the small centered title and the Up button.
3. **Add Station** has the accent color.
4. The status text of the player is gray. The status text of an error has the danger color.
5. The playback log shows the name of a skip reason, for example `Boost skipped: disabled`.

## Known limits

- The large title does not become small during a scroll, as it does on the iPhone. ADR 0012 has no rule for this.
- The names of the skip reasons are in the iPhone app (`reasonName` in `Rainbrook/BoostModel.swift`) and in this app.
  musicindex-lib has no such name. When the lib gets the names, this app deletes `boostSkipLogName`
  (musicindex ADR 0117 R-CORE-1).
- ⋯ of a track row keeps its color. The orchestrator session asked for no change.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Root top bar | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/EmptyRoot.kt` | `RootBar` gets the destination and selects the title style. |
| Small centered title | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/SmallBarTitle.kt` | It has the size and the weight of the rule. |
| Top bar of an opened page | new | `app/src/main/java/org/rainbrook/rainbrook/ui/PageBar.kt` | Searched `app/src/main/java/org/rainbrook/rainbrook/ui`. Each page had its own copy of the bar. |
| Error of a playback state | reuse | `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` | `playbackErrorMessage` of the binding tells if the state is an error. |
| Name of a skip reason | new | `app/src/main/java/org/rainbrook/rainbrook/boost/BoostText.kt` | Searched `~/build/musicindex-lib/api/src/boost`. `boost_skip_text` gives no text for five reasons. |

## Acceptance criteria

Mechanical:

1. `BarTitleTest`: the size, the weight and the position of the title of each root and of `PageBar`.
2. `ListButtonColorTest`: **Add Station** has the accent color, in dark and in light.
3. `PlayerButtonColorTest`: the color of the status text and of the error text, in dark and in light.
4. `BoostTextTest`: the log name of each skip reason.
5. `scripts/check.sh` passes.

Visual, for the operator:

1. The titles and the status line look like the iPhone app in dark and in light.
