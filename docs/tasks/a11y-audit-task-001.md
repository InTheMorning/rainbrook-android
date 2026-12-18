# Accessibility Audit Task 001: The UI Tests Run ATF On An Emulator

Owner: musicindex ADR 0148 R-UICHECK-4 items 2 and 3, and R-UICHECK-5 items 2 to 4.

Source: messages from the orchestrator session on 2026-12-18.

Status: done on 2026-12-18. The gate decision of R-UICHECK-4 item 3 is open for the operator.

Operator choice, 2026-12-18, made by the orchestrator session: the audit runs in instrumented tests on an emulator
at API 34 or higher. A script that is not the gate runs them. The operator can change this selection. R-UICHECK-5
item 2 says "UI tests", and an instrumented test is a UI test. Thus the ADR does not change.

## Why Not Robolectric

The UI tests of `scripts/check.sh` are Robolectric tests. ATF 4.1.1 does not read Compose content there:

- `AccessibilityHierarchyAndroid$BuilderAndroid.build()` reads the AccessibilityNodeInfo tree only when
  `BuildCompat.isAtLeastU()` is true and `isRobolectric()` is false. In other conditions it reads the View tree.
- On the View tree, the checks give NOT_RUN for `AndroidComposeView`, with the message "Composable content is not
  evaluated in this environment."
- The Compose rule `enableAccessibilityChecks` gives the view to the same validator, so it has the same limit.
- A hierarchy made from the root AccessibilityNodeInfo in Robolectric had 4 elements with no class, text or
  label. Robolectric does not connect the Compose virtual nodes.

A probe on 2026-12-18 gave 55 results for an IconButton with no label and the Settings root. All results were NOT_RUN.

## Files

- New: `app/src/androidTest/java/org/rainbrook/rainbrook/ui/AccessibilityAuditTest.kt` and
  `scripts/a11y-audit.sh`.
- Change: `app/build.gradle.kts` and `gradle/libs.versions.toml`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Accessibility checks | reuse | gradle/libs.versions.toml | `ui-test-junit4-accessibility` of the Compose BOM brings ATF 4.1.1 and `enableAccessibilityChecks`. |
| Screen content of the tests | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | The test shows the same composables and states as the Robolectric UI tests in `app/src/test/java/org/rainbrook/rainbrook/ui/`. |
| Boost stores | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsStore.kt | The test fakes are in the unit test source set. The instrumented test uses the stores with the context of the app. |
| Emulator run | new | scripts/a11y-audit.sh | Searched `scripts/` and the `baselineprofile` module. `capture-anr.sh` reads an emulator that operates, and the module has no runner for the app tests. The boot loop follows the emulator scripts of earlier walks, which are not in the repository. |

## Design

1. `AccessibilityAuditTest` uses `createComposeRule`, an `AccessibilityValidator` with
   `setRunChecksFromRootView(true)` and `enableAccessibilityChecks`. It calls `tryPerformAccessibilityChecks` for
   each state.
2. A check listener writes each result that is not NOT_RUN or RESOLVED to logcat with the tag `RainbrookA11y`. The
   listener runs before the validator throws, and the test catches the error that it throws. So a finding does not fail a test
   (R-UICHECK-4 item 2).
3. The test states are the screens and the states of the Robolectric UI tests: `EntityRowContent` with each library state,
   with and without a tap, in light and dark; `AutoBoostHeartView` with four states; the heart and **Boost** with
   each wallet and target; `BoostRoutes`; `BoostsScreen` with and without a wallet and **Last boost**; and the
   Settings root. `WalletModelRecreateTest` shows no screen.
4. `scripts/a11y-audit.sh` builds the two APKs, uses the attached device or starts the AVD `$RAINBROOK_AVD` with no
   window, installs, runs the test class and writes `build/reports/a11y/findings.tsv` and `counts.txt`. It stops an
   emulator that it started. It is not a part of `scripts/check.sh` during the period of R-UICHECK-4 item 2.
5. The debug APK gets the test activity of `ui-test-manifest`. The release APK does not change.

## Acceptance Criteria

### Mechanical

1. `scripts/a11y-audit.sh` runs each test of `AccessibilityAuditTest` on an emulator at API 34 or higher, and the
   runner gives `OK`.
2. `counts.txt` gives the count for each result type and check class. The counts go to the orchestrator.
3. `scripts/check.sh` passes, and it does not run the audit.

### Visual

None. The operator decides from the counts which check stops a commit (R-UICHECK-4 item 3).

## Open Points

1. The gate decision of R-UICHECK-4 item 3. Until then, the script reports and does not fail.
