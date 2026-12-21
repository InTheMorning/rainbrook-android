# Task backstage-002: The Binding Of musicindex-lib 670df5f

Date: 2026-12-21. Source: the orchestrator session.
Owners: musicindex ADR 0158 R-AGREED-3 items 1 and 6, Stophammer ADR 0133, and Rainbrook ADR 0050 item 19.

The pin `lib_revision` in `scripts/build-musicindex-ffi.sh` and the hash in `AGENTS.md` are already at
`670df5f5a0078dee00509be05b195354c4514386`, and `vendor/musicindex-ffi/` has the new binding and case files. Do not
change the script and do not build the binding.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Binding | reuse | scripts/build-musicindex-ffi.sh | The pin gives the two flags, the row field and the curator target. |
| Search model | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | It gives the node options to the lists. |
| Browse model | extend | app/src/main/java/org/rainbrook/rainbrook/search/ArtistBrowseModel.kt | `createList` gets the browse flag of Backstage. |
| Row route | reuse | app/src/main/java/org/rainbrook/rainbrook/search/RowRoute.kt | `SearchListRowTarget.page()` opens the Curator target. |
| Case runners | extend | app/src/test/java/org/rainbrook/rainbrook/search/ListRunnerTest.kt | They read the new case fields. |
| Search screen test | extend | app/src/test/java/org/rainbrook/rainbrook/ui/SearchPodcastUiTest.kt | Its setup shows the search screen with fixed data. |

## Read First

1. `../musicindex-lib/docs/tasks/api-task-078.md`: the new binding values and the decisions.
2. `git -C ../musicindex-lib diff 1350e0f 670df5f -- ffi/tests/kotlin/api/ApiCases.kt ffi/tests/kotlin/library/LibraryCases.kt`:
   the Kotlin runner of the lib shows how to read each new case field.
3. `vendor/musicindex-ffi/kotlin/`: the generated Kotlin binding.

## Part 1: Use The New Binding Values

1. `ArtistBrowseList.backstage` has the third parameter `browseAgreedRoleOtherThan`. Give it
   `NodeOptions.browseAgreedRoleOtherThan` of the node options that the model has (Stophammer ADR 0133: a client sends
   the field only when the node lists it). The Artists list does not get the flag.
2. `SearchListOptions.searchAgreedRoleOtherThan` is in `NodeOptions.list`. The search list already gets
   `loaded.list`. Make sure that no Kotlin code makes a `SearchListOptions` without the flag of the node.
3. Do not write an address, a parameter name or a role rule in Kotlin. The binding makes each request.
4. Do not use `coverImageUrls` in `app/src/main`. No accepted record asks the app to show it at this time. Only
   the case runners read it.
5. The test case runners in `app/src/test` read each new case field, as the Kotlin runner of the lib does. A runner
   must fail on a case field that it does not know, where it does so at this time. The new fields are:
   - the two flags of the node options cases
   - the flags of the search cases and the browse cases
   - the event `filter` of the search cases
   - `cover_image_urls` on each row type
   - the target kind `curator` of a browse row
6. Do not change production behavior other than items 1 and 2.

## Part 2: Two New Tests

1. In `SearchModelTest.kt`: a Backstage browse row of a curator feed opens the curator page. Use a node options
   answer and a list answer in which the binding gives the row the curator dot (see the changed and the new case of
   `vendor/musicindex-ffi/cases/artist-browse-cases.json` for the data). Assert that `row.target.page()` is
   `Page.Curator` with the feed GUID and the name of the row.
2. In a new file `app/src/test/java/org/rainbrook/rainbrook/ui/SearchBackstageFailureUiTest.kt`, with the setup of
   `SearchPodcastUiTest.kt`: this test only records the present behavior of `ui/SearchRoot.kt` lines 142 to 156
   and 297. Do not change `SearchRoot.kt`.
   - Case A: the node lists `agreed_role_other_than` for search, so the list sends the Backstage request
     (`agreed_role_other_than=artist` in the URL). That request fails (an `IOException` or the status 500). Each other
     request gives one or more rows. Search for a text and keep the scope **All**. Assert what the screen shows: the
     failure text is present or not, and the rows of the other scopes are present or not.
   - Case B: the same, but the Podcasts request (`/podcast/v1/search`) fails and the Backstage request is good.
   - Write each assertion to agree with the result that you get from reading the code. If you cannot make sure of a
     result without a test run, write the assertion that you expect and say so in the report.
   - Give each test a comment: "This test records the present result. The orchestrator decides if it changes."

## Acceptance Criteria

Mechanical:

1. The Backstage browse list gets the browse flag of the node options. A test in `SearchModelTest.kt` or
   `ArtistBrowseModelTest.kt` proves it: with a node options answer that lists the field for `feeds/by-name`, the
   Backstage request with the sort A to Z has `agreed_role_other_than=artist`. Without the field, it does not.
2. Each case of the new case files passes in the Kotlin case runners of `app/src/test`.
3. The test of Part 2 item 1 passes.
4. The two cases of Part 2 item 2 pass and state the present result.

Visual: none.

## Rules

- Do not commit. Keep the change in the working tree and report it.
- Do not run `scripts/check.sh`, Gradle or the binding script. The main session runs the gate. Only one Gradle build
  can run on this computer.
- Write each comment in Simplified Technical English. The skill is `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Make no file in `/tmp`. Delete each temporary file that you make.
- Do not make an architecture choice. If a point does not agree with the code, stop and report it.

## Report

Give the changed files, the result that each case of Part 2 item 2 asserts and the code lines that give it, and each
point that you did not make sure of.
