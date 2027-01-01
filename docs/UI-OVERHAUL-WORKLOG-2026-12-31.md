# RPA (RikkaHub) UI Overhaul — Work Log & Reference
**Period:** Dec 30–31, 2026 · **Repo:** jedj1/rpa (master) · **Status at writing:** CI GREEN (`59c98395`), one local uncommitted fix pending

This document is the full record of the UI overhaul work: what was done, why, the bugs hit and their root causes, and the exact state of the repo. Written for future sessions and for any agent picking the work up (Rikka, Antigravity, or otherwise).

---

## 1. Goal

Transform RikkaHub's UI into a "personal agent" look (Hark / Dot / Muse / Hermes-grade), via a phased redesign — the **Ferg (Ferngeist)** direction won: fern-green palette, Anybody/Epilogue typography, editorial chat, four-tab chat shell (Home / Chat / Tasks / Library), power-user color controls.

Original plan (8 milestones) lives at `docs/superpowers/specs/2026-12-29-personal-agent-home-design.md`; the executed plan became the 15-wave UI overhaul.

## 2. Architecture of the style engine (what makes a "preset" work)

Resolution chain, top to bottom:

1. **Settings:** `UiStyleSettings` (`data/datastore/UiStyleSettings.kt`) — `preset` (CLASSIC/EXPRESSIVE/FERG), `cornerScale`, `spacingScale`, `motionScale`, `emphasizedTypography`, `pillButtons`, `blurStrength`, `colorOverrides`. Persisted via PreferencesStore; values clamped on read by `UiStyleMath` (corrupt/out-of-range stored values are safe).
2. **Colors:** `RikkahubTheme` (`ui/theme/Theme.kt`) picks a ColorScheme:
   - IF `dynamicColor` && Android 12+ → **Material You wallpaper palette** (this branch wins FIRST — see §6)
   - ELSE → `findThemeById(settings.themeId)` → preset themes in `ui/theme/presets/` (`FernThemePreset` has id `"ferg"`, full light+dark schemes from seed `#4F7942`)
   - Then AMOLED black + `UiColorOverrides` (12 semantic roles, from the Wave-6 Appearance Studio) are applied on top.
3. **Shapes/spacing/motion:** `resolveUiStyle()` (`ui/theme/ExpressiveStyle.kt`) → `UiStyle` via `LocalUiStyle`; `UiStyleMath.scaledShapes()` scales the M3 shape slots (pill-buttons pins the small slot to `RoundedCornerShape(50)`).
4. **Typography:** FERG → `rememberFergTypography()` (`ui/theme/FergStyle.kt`): Anybody variable font (width axis 90, dark-mode weight −20) for display/headline/titleLarge; Epilogue with 0.4× tracking for reading text; all 30 M3 Expressive roles (15 base + 15 emphasized). Fonts bundled at `res/font/ferg_*.ttf` (MIT, from Ferngeist repo).
5. **Ferg component variants:** components branch on `uiStyle.isFerg` — `ChatMessage.kt` (user bubble `FergUserBubbleShape` 20/20/20/8dp, widthIn 420dp, assistant plate 20dp), `ChatInput.kt` (`FergComposerCorner` 20dp tonal card), `MessageQueuePanel.kt`, `ChatBottomNav.kt` (surfaceContainerLow, 0 elevation), `ChatList.kt` (`FergEmptyHero` editorial heading 46/56sp width-94, `FergLoadingSkeleton`).

The Look & Feel hub (`ui/pages/setting/SettingLookAndFeelPage.kt`) owns the three preset tiles (Expressive / Classic / **Ferg**) + all sliders/toggles, with live previews because the theme re-resolves on every settings change.

## 3. Timeline & commits (all on master)

| Commit | What |
|---|---|
| `73014fac` | Wave 1: chat-shell bottom navigation (Home/Chat/Tasks/Library) + TasksPage + LibraryPage |
| `987decb9` | Wave 2: Ferg preset + Fern theme + file-type icons + P0 stop-button fix |
| `3a774275` | Subagent fix: `subagent_dispatch` added to SAFE_PARALLEL_TOOLS (parallel dispatch was serializing in GenerationLoop) + `rotationIndexes` stamped at slot-claim time in SubAgentEngine (model round-robin was pinning all siblings to one model under parallel dispatch) |
| `f60a15b5` | CI fixes for nav/ferg compile errors (NavContext.popToOrNavigate, ChatBottomNav, ChatPage Screen.Chat data class, LibraryVM, TasksVM viewModelScope, FergStyle FontVariation Int + 0.4x tracking, Theme import) — authored in the **Antigravity** workspace |
| `df9be82f` | Ferg typography full 30 roles, FergEmptyHero, FergStreamingIndicator, masthead fade, asymmetric user bubbles, tonal composer, real McpServer icon — Antigravity |
| `3a0a75d7` | FergLoadingSkeleton, expanded `documentIcon()`, queue/nav/approval Ferg tonal cards — Antigravity |
| `b5a62f08` | Wave 6: `UiColorOverrides` (12 semantic roles) + `applyColorOverrides` in RikkahubTheme + ColorOverridesSection (swatches + hex editor) + test — Antigravity |
| `ab44b6e2` | Antigravity's **uncommitted** work, committed by Rikka after zip sync: `ActionCardPayload` + `ActionCardPayloadParser` (safe http(s)-only URL extraction from `ActionCardEntity.payloadJson`, length-capped fields) + test + 12 `home_*` strings (en/zh parity verified) |
| `bc84a17c` | Wave 7: Hark-style Home, direct ActionCard execution, hybrid Panel cards — Antigravity |
| `6ffa4b05` | Wave 8: stop-generation job joins + repeated-tap coalescing — Antigravity |
| `4e964809` | Waves 9–10: Tasks dashboard (live run status) + Library (search/filter/list/delete) — Antigravity |
| `9e89beb9` | Waves 11–14: activity capsule, loading skeleton, Studio preview, drawer & voice polish — Antigravity |
| `b6ad2508` | Wave 15: static audit (removed unused Calendar03 import) — Antigravity |
| `59c98395` | **CI fix**: ChatPage.kt:740 `Unresolved reference 'id'` → `conversation.id.toString()` (see §5.2) — Rikka |

## 4. The cross-workspace sync workflow (Antigravity ↔ Rikka)

Antigravity (another AI agent's IDE workspace on the same repo) has **no GitHub push grant** — its OAuth pushes fail with HTTP 403. Twice its work reached master through this flow:

1. Antigravity commits locally in its clone; when its push 403s, JED exports the clone (or its `.git`) as a zip.
2. Rikka extracts the zip to `/workspace/tmp-upload`, `git fetch <zip-path> master`, checks `rev-list` both directions, then **`git merge --ff-only`** (fast-forward only — never a merge commit).
3. Uncommitted work found in the zip is copied file-by-file (excluding known traps like `gradlew` mode drift), sanity-checked (XML en/zh parity, no duplicate string keys, brace balance), and committed separately.
4. Push via the PAT stored in `~/.git-credentials` (fine-grained, 6 repos, admin on rpa).
5. Later, JED ran the PAT-push **inside Antigravity's own terminal** (URL-embedded credential) to push Waves 7–15 directly:
   `git push https://jedj1:<PAT>@github.com/jedj1/rpa.git master` — that bypasses the broken OAuth app entirely.
6. Rikka then `git fetch` + `--ff-only` to catch up and re-verify (including `git ls-tree` to confirm `gradlew` is still `100755` on the remote).

**Token hygiene note:** the PAT was pasted into chat during the handoff (same token Rikka already uses, ends …jxQi). If desired, revoke at github.com → Settings → Developer settings → Fine-grained tokens and swap a new one into `~/.git-credentials` + the MCP `gith`/`GitHubact` servers.

## 5. CI battle log (runs #197–#202)

- **#197 (`73014fa`) cancelled** — that's when the Actions minutes *looked* exhausted (Dec 30). Misdiagnosis: quota reset Jan 1 anyway, but the Dec 31 failures below were **real compile/test failures**, not quota.
- **#198–#201 failed** on `assemblePure + app tests`:
  - **#198 (987decb)** → fixed by `f60a15b` (Antigravity CI fixes).
  - **#200 (ab44b6e)** → still red (Waves 7–15 pushed after).
  - **#201 (b6ad2508)** → single error: `ChatPage.kt:740:58 Unresolved reference 'id'`. Root cause: Antigravity's `ChatBottomNav(current = Screen.Chat(id = id.toString()), …)` call sits inside `ChatPageContent(conversation: Conversation, …)` where the bare `id` from the outer `ChatPage` scope doesn't exist; the in-scope variable is `conversation`. Fixed by renaming to `conversation.id.toString()` → **`59c98395`**.
- **#202 (`59c98395`) SUCCESS** ✅ — first fully green build of the overhaul; APK produced and installed by JED.

Log-reading technique that worked: pull the whole job log via the Actions REST API (`/actions/runs/<id>/jobs` → job id → `/actions/jobs/<id>/logs`), then `grep -n "^##\[error\]\|e: \|error: "` — Kotlin compile errors appear as `e: file://…:line:col …`. Cleanup/teardown noise sits at the log tail; don't judge by the tail.

## 6. The Ferg tile bug (found Dec 31, fix LOCAL + UNCOMMITTED)

**Symptom (JED):** the default theme applied by tapping the **Ferg tile** in Look & Feel "doesn't render properly."

**Root cause (verified in code):**
- `PreferencesStore.kt:542`: `dynamicColor = preferences[DYNAMIC_COLOR] != false` → **dynamic color defaults ON**.
- `Theme.kt:60`: in `RikkahubTheme`, the branch `settings.dynamicColor && SDK >= S` → Material You wallpaper palette — evaluated **before** `settings.themeId` is ever consulted.
- Net effect: tapping Ferg set `themeId = "ferg"` and `preset = FERG` (fonts/shapes/components switched), but on Android 12+ with the default settings the **Fern palette never rendered** — colors stayed wallpaper-tinted. The Ferg look arrived half-done: right type, wrong color.

**Fix applied (UNCOMMITTED, by design):** `SettingLookAndFeelPage.kt`, Ferg tile `onClick` now writes both together:
```kotlin
vm.updateSettings { current ->
    current.copy(themeId = "ferg", dynamicColor = false)
}
updateUiStyle { it.copy(preset = UiStylePreset.FERG) }
```
Both writes are transform-based (no read-modify-write race — `SettingVM.updateSettings(transform)` applies inside `settingsStore.update` in appScope). Dynamic color remains user-re-enableable from Settings → Theme; that's stated in the code comment.

**Verification status:** code-level only (analysis + diff reviewed; no compile needed for a one-line settings literal, but runtime verification = next APK build, then tap the Ferg tile with dynamic color previously on).

**Why left uncommitted:** JED explicitly asked for local-only. Commit it (e.g. `fix(ferg): disable dynamic color when Ferg tile applies the Fern palette`) whenever he says go — it rides with the next push.

## 7. Gotchas & lessons accumulated (do not re-learn these)

1. **Never commit `gradlew` mode drift** — zip round-trips flip it to 100644 and CI exits 126. Check with `git ls-tree origin/master gradlew` → must be `100755`.
2. **GitHub MCP `create_or_update_file` with a snippet replaces the whole file** (killed ChatService.kt once, 4088 lines). For files >~25KB: read full + resend whole, or git push.
3. **Kotlin compile errors read via `e:` grep**; ignore tail noise in job logs.
4. **"Quota exhausted" is a hypothesis, not a fact** — check the run's conclusion + logs before assuming (today's #201 failure was a compile error while the quota story was stale).
5. **dynamicColor defaults ON and pre-empts themeId** on Android 12+ — any preset that ships its own palette must turn it off (or the theme page must force the choice). The Expressive/Classic tiles don't hit this because they don't change `themeId`.
6. **i18n: zero-CJK assert on `values/`** (LRN-20261229-001); en/zh string parity must be checked after any string addition (done for `ferg_strings.xml` and `home_*`).
7. **Batch MCP adds ≤3–4 per message**; batched parallel `workspace_shell` calls can race each other on the same paths (tmp-upload incident) — sequence dependent shell steps.
8. **Subagent parallelism + model rotation** (3a774275): rotation index is stamped at slot-claim time inside the slotMutex, consumed by executeRun; semantics = burst claim order 0,1,2…, prior busy run shifts the burst to the next provider slot.
9. **Antigravity push path:** PAT-in-URL push works from its terminal; its own OAuth app grant does not.

## 8. Current state & what's next

**Repo state:** master = `59c98395`, CI green, APK built & installed. Working tree: `SettingLookAndFeelPage.kt` modified (the Ferg dynamic-color fix) + untracked `session-state.md` + this doc.

**Pending / open:**
- Commit + push the Ferg fix on JED's word (then one CI watch — expect green).
- Runtime-verify: tap Ferg tile with dynamic color on → Fern palette should now apply; re-enable dynamic color after if wanted.
- Antigravity-side next steps if it continues: nothing known in flight beyond Wave 15 (its log ended clean); watch for another zip if it works again.
- Remaining from the 15-phase plan: modular component-override engine refinement, channels/projects, assistant profiles, model picker polish, group chat, voice flow, atmosphere, motion, adaptive panes, workspace UX, empty states.

**How to resume cold:** read this doc + `git log --oneline -15`; verify tree state (`git status --porcelain`); the Ferg fix is the only intended dirty file.

---

## 9. Stop-vs-interject round (Dec 31 evening, LOCAL + UNCOMMITTED)

**Symptom (JED):** after the P0 stop-fix, sending a message mid-generation no longer interjected — the button no longer flipped to a send arrow while generating.

**Root cause:** my own `987decb9` "P0 stop-fix" traded affordances. Pre-fix the slot was `showStop = loading && empty`: Stop with an empty draft, but **send arrow once you typed — tap = interject into the running turn**. The fix made the slot always-Stop and moved interject to long-press (undiscoverable), silently deleting mid-generation sends. Under Ferg there was also no other stop control, which motivated the original fix — both needs are real.

**Final design (restores both, ChatInput.kt only):**
- `sendMessage()`: empty draft while generating → tap cancels; draft typed while generating → **tap interjects** (pre-fix behavior); unwired interject callers fall back to `onSendClick`.
- `sendMessageWithoutAnswer()`: restored pre-fix (`loading && empty` → cancel, else long-send queue).
- `SendButton.showStop` back to `loading && empty` (pre-fix render).
- **New:** dedicated stop chip (`ActionIconButton`, Cancel01, error tint, 16dp) rendered left of the send slot whenever `loading && !state.isEmpty()` — Stop stays visible in the one state the pre-fix design left without it. Solves the original "end generation hangs" complaint without eating interject.

**Verification:** static only (imports present, 3 SendButton call sites + 1 def, sole caller ChatPage wired, interjectMessage() returns false when !isGenerating so the "generation just ended" race shows the existing toast). NOT compiled — workspace disk 846M free (build needs ~8-10G), JED said local-only, no CI burn. Compile check rides with the next approved push.

**Working-tree cohabitants (NOT mine, do not commit together blindly):** a tool-approval batch (ToolApprovalDefaults/Policy/Preferences, ChatService, SettingToolApprovalsPage, strings en/zh, 3 tests) from JED's separate session. Two logical commits pending: `fix(ferg): ...` (SettingLookAndFeelPage) and `fix(chat): restore mid-generation interject + dedicated stop chip` (ChatInput.kt).
