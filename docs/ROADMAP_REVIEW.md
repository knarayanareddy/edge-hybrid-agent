# Superapp Roadmap — Review & Adoption Plan

**Source reviewed:** `edge-ai-superapp-roadmap.zip` from Google Drive
(`1Y4FunUlxec0lvVLVfFNAzfvdnpreIJig`) — an interactive React/Vite dashboard written by
another agent after reading this repo, Google AI Edge Gallery's source, the LiteRT-LM
docs and the 2026 Android-assistant landscape. Extracted copy lives (untracked) in
`google_drive/extracted/`; roadmap data in `src/data/roadmapA.ts`, `roadmapB.ts`,
`audit.ts`, `code.ts`, `misc.ts`.

**Shape of the roadmap:** 11 phases (P0–P10), 71 steps, ~289 checkable sub-steps, a
10-day fast path, a threat model and a risk register.

**Review date:** 2026-12-13 · **Reviewer verdict:** *Sound overall — adopted with three
adjustments.* Details below.

---

## 1. Repo review (independent of the roadmap)

| Area | Assessment |
| --- | --- |
| Agent loop | **Strong.** Recursive multi-turn tool calling, SSE streaming, retry/backoff, OpenRouter key-pool rotation on 429, disconnect continuation, telemetry (`agent/`). |
| Safety | **Strong.** Fail-closed three-tier `ConfirmationGate` with exact-name matching, one-shot 120 s confirmations, MCP never auto-approved, full-body previews for external sends. Better-engineered than most open-source phone agents. |
| Sandbox | **Strong.** `HeadlessWebViewSandbox`: asset-loader origin, exact-origin network allowlist, private-IP blocking, 5 s timeout, escaped inputs, inert 3-method bridge. |
| MCP | **Strong.** Streamable HTTP, OAuth + redirect activity, curated catalog, registry, multi-server router. |
| Phone control | **Broad.** ~55 native/system tools (alarms, calendar, contacts, SMS compose, flashlight, app launch, Samsung Modes & Routines, S Pen *settings*, clipboard, screen elements…). |
| Tests / CI | **Good.** ~7.2k lines of unit tests; CI runs unit tests + lint + APK + emulator instrumentation on every push, plus a committed-credential grep. |
| **Local inference** | **Missing.** Only `CloudInferenceEngine` is bound (`di/AgentModule.kt`). `LocalLiteRtEngine` and `HybridInferenceRouter` were deleted with the old `core/inference` tree (`di/PhaseFiveModule.kt` documents it). The "hybrid" is cloud-only today. |
| **Docs accuracy** | **Was wrong; fixed in this change.** SPEC claimed all 5 phases implemented; README tree listed files that no longer existed. Now corrected (status table, Phase 4/5 checklists, real tree). |
| **Dead controls** | **Was wrong; fixed in this change.** The Settings switches "Local LiteRT Engine Fallback" and "JEV System 1 Smart Routing" both persisted to `SecureKeyStore` but were read by nothing. |
| **Committed data artifacts** | **Was wrong; fixed in this change.** `device-backup/` (6.9 MB of real-device SQLite snapshots), `logs/`, `shots/`, `.ci_*.json` were tracked — in a **public** repo. |

**Extra findings the roadmap did not flag:**

- The **JEV toggle** is dead too (not just the LiteRT one) — nothing outside Settings
  reads `isJevRoutingEnabled()`. JEV itself *is* live (`di/PhaseThreeModule.kt`), so the
  caption now says so instead of implying user control.
- The **roadmap itself has one bad premise**: it states "S Pen Air Action (already
  implemented)". There is no S Pen code in the tree — and `di/PhaseFourModule.kt`
  documents *why*: Samsung exposes no public S Pen button/air-gesture API to
  third-party apps, so the old `SPenReceiver` could never fire and was removed. Phase
  4.4/8.2 sub-steps that depend on S Pen gestures should be dropped, not implemented.
- **SPEC Phase 4 checklist** claimed `SPenReceiver.kt` and `ScreenCaptureService.kt`
  shipped; neither exists (screenshots actually go through the accessibility
  `GLOBAL_ACTION_TAKE_SCREENSHOT`). Corrected in SPEC.md.

---

## 2. Verdicts on the recommendations

### Phase 0 — Harden the foundation (Days 1–5)

| # | Recommendation | Verdict | Action |
| --- | --- | --- | --- |
| 0.1a | Untrack `device-backup/`, `logs/`, `shots/`, `.ci_*.json`; gitignore them | ✅ **Sound — implemented** | `git rm --cached` (files stay on disk) + `.gitignore` entries. CI's credential grep now scans a clean tree. |
| 0.1b | Rewrite git history (`git filter-repo`) because the repo is public | ⚠️ **Sound but needs your call** | Destructive + force-push; the roadmap itself says "announce it first". **Not done.** Do it when ready: `git filter-repo --path device-backup --path logs --path shots --invert-paths`, force-push, ask GitHub support to purge cached views. Old commits still carry the DB snapshots until then. |
| 0.1c | Rotate every credential found in the DB snapshots | ❌ **Rejected (your instruction)** | Embedded keys are there by design. Note: rotation and *removal* are different things — if a real production key ever sat in `device-backup/*.db`, rotating it is still worth considering on your own schedule. |
| 0.1d | Add gitleaks pre-commit + CI job | ⏸ **Deferred** | CI already greps tracked files for OpenRouter/TypeSafe key patterns. A *full-history* gitleaks scan stays red until 0.1b happens; a staged-only hook adds little over the existing check. Add after the history decision. |
| 0.1e | Move useful screenshots to `docs/img/` | ⏸ Deferred | `shots/` untracked instead (nothing deleted). |
| 0.2 | Get API keys out of the APK: `release` flavor with empty keys, onboarding writes to keystore | ❌ **Rejected (your instruction)** | Keys stay compiled into `BuildConfig` by design (this is a personal/sideload build; `secrets.properties` + env overrides remain the configuration path). The provider selector and per-key fields already exist in Settings. |
| 0.3 | Make docs match code: status table, real README tree, archive the 7.4k-line CoT log, ADR-001 | ✅ **Sound — implemented** | SPEC.md status table + Phase 4/5 checklist corrections; README rewritten; `CONVERSATION_HISTORY_AND_ARCHITECTURE_COT.md` → `docs/archive/`; `docs/adr/ADR-001-local-inference-runtime-litert-lm.md` created. |
| 0.4 | FeatureFlags (one per phase, default OFF) + hidden dev menu (tap version 7×) + copy diagnostics; CI test job | ✅ **Sound — implemented** (CI part already existed) | `flags/FeatureFlags.kt`, `flags/SharedPreferencesFlagStore.kt`, dev menu in Settings, `FeatureFlagsTest`. Deviation: **SharedPreferences instead of DataStore** — no new dependency, same effect for boolean rails; revisit only if you need observable flows. Force-local/force-cloud is included but labelled inert until the router (P2) exists — no more controls that pretend to work. |
| 0.5 | Record device profile + cloud baseline in `docs/BENCHMARKS.md` | ✅ **Sound — template done, numbers need the phone** | Template created with every field the roadmap asks for (SoC, RAM variant, cold start, PSS, TTFT, battery/20 turns). Device telemetry also lands in the dev menu's *Copy diagnostics*. |
| 0.6 | In-app open-source licenses screen | ⏸ Deferred | Sound and cheap, but this sandbox has **no JDK/Android SDK/Maven** (see §4), so UI work that can't even be syntax-checked by a compiler should stay minimal. Good first task once a build environment is available. |

### Phases 1–10 — the build itself

| Phase | Verdict | Notes |
| --- | --- | --- |
| **P1** Local inference core (LiteRT-LM) | ✅ **Sound — next up, deferred here** | Correct seam (`InferenceEngine` is one method), correct key choice (`automaticToolCalling = false` keeps `ConfirmationGate` the only executor), correct risk register (GPU init failures on S23/Android 16 → CPU fallback with real exception logging). Blocked on a real build environment — see §4. ADR-001 records the runtime decision. |
| **P2** Hybrid router + privacy pinning | ✅ Sound — deferred | The Hilt-binding swap (`AgentModule.bindInferenceEngine`) is exactly right. `RoutePolicy` rules (offline→local, thermal/battery→cloud, privacy-tagged→local-no-fallback) are sensible; keep the "no privacy-tagged payload reaches cloud" unit test as a hard gate. |
| **P3** Tier-0 270M function-calling model | ✅ Sound — deferred | Never bypassing the gate ("Tier-0 only changes who proposes the call") is the right constraint. Tool taxonomy (step 3.1) is pure data and is a good first *code* task after P0. |
| **P4** Voice/vision/translation | ⚠️ Mostly sound — **fix one premise** | Drop the S Pen trigger sub-steps (impossible API, see §1). Rest (Parakeet/Whisper ASR, Phonon/Kokoro TTS, Silero VAD, barge-in) is realistic; note `RECORD_AUDIO` was deliberately removed from the manifest and must come back behind a permission flow. |
| **P5** Memory/RAG | ✅ Sound — deferred | Matches reality: `VectorEmbedding` has no embedder, `OnDeviceVectorStore` is in-memory, `RagContextAugmenter` is never called. EmbeddingGemma 2 + persistence + wire-behind-`rag_memory` flag is the right order. |
| **P6** Skills/MCP/integrations | ✅ Sound — deferred | `SensitiveDataGuard`-style consent (6.2) is the highest-value sub-step for the threat model. Phone-as-MCP-server (6.4) is a genuine differentiator. |
| **P7** Computer-use agent | ✅ Sound — deferred, high risk | The safety rails (Untrusted envelope, per-app allowlist, stop overlay, CONFIRM_STRICT for irreversible actions) are mandatory, not optional — the cited July 2026 red-team results are alarming. Foundations already exist (`ScreenObservationEnvelope`, accessibility service, Mika `Untrusted.kt`). |
| **P8** Proactive/OS presence | ✅ Sound — deferred | Notification triage must stay local-only and never auto-send; the plan already says that. |
| **P9** Domain packs | ✅ Sound — deferred | "Packs are skills+evals, not core code" is the right scope control for a solo build. |
| **P10** Quality/privacy proof/release | ✅ Sound — start early | Correctly marked continuous. Separate-process inference (`:agent_core`) and the offline-proof screen are the two I'd pull forward. |
| **Fast path (Day 1–14)** | ⚠️ Partially executed | Day 1 (clean repo) is done except history rewrite + key rotation (your call). Days 2–14 all require the phone and a build toolchain. |

### Adjustments adopted (summary)

1. **Keys stay.** 0.2 in full is rejected per your instruction; everything else in the
   roadmap that assumed keys would move (release flavor, onboarding) inherits that
   rejection until you revisit it.
2. **S Pen sub-steps dropped** — the roadmap copied SPEC's stale claim; the repo's own
   `PhaseFourModule` explains the API doesn't exist.
3. **DataStore → SharedPreferences** for flags (no new dependency; behaviour identical
   for boolean rails).

---

## 3. What was implemented in this change

1. **Repo hygiene (0.1a):** untracked `device-backup/`, `logs/`, `shots/`,
   `.ci_run.json`, `.ci_jobs.json`, `google_drive/`; `.gitignore` updated. Nothing was
   deleted from disk.
2. **Docs honesty (0.3):**
   - SPEC.md: status table at the top; executive summary corrected; Phase 4 checklist
     corrected (S Pen impossible, screenshot via accessibility); Phase 5 checklist
     corrected (local engine missing, RAG dormant); mermaid node annotated.
   - README.md: honest feature list, real project tree, doc map, API 34+ (was 28+).
   - `docs/archive/CONVERSATION_HISTORY_AND_ARCHITECTURE_COT.md` (moved).
   - `docs/adr/ADR-001-local-inference-runtime-litert-lm.md`.
3. **Feature flags + dev menu (0.4):** `flags/FeatureFlags.kt` (9 phase flags, default
   OFF, force-route override, diagnostics summary), `flags/SharedPreferencesFlagStore.kt`,
   Settings dev menu behind 7 taps on the version row (flag toggles, route override,
   Copy diagnostics), unit-tested in `flags/FeatureFlagsTest.kt`.
4. **Dead controls fixed:** the Local LiteRT and JEV switches are now visibly reserved
   (disabled + honest caption) instead of implying they do something.
5. **`docs/BENCHMARKS.md`** (0.5 template) and this review.

## 4. Environment constraint (why P1+ is deferred)

This sandbox has **no JDK, no Android SDK, and no route to Maven** (network allowlist
covers GitHub/PyPI/npm only). Gradle cannot resolve dependencies here, so nothing Kotlin
can be compiled or unit-tested locally. Therefore:

- Kotlin changes in this change were kept surgical and self-contained
  (`flags/` + Settings edits), and hand-verified for structure only.
- **Push and let GitHub Actions be the compile gate** — `.github/workflows/android.yml`
  runs `testDebugUnitTest`, `lintDebug`, `assembleDebug` and the emulator suite. If
  anything fails there, it will be a small, localized fix.
- Phases P1–P10 need the real toolchain plus the physical S23 Ultra anyway
  (model downloads, GPU/NPU backends, benchmarks).

## 5. Suggested next actions (in order)

1. **Decide on the history rewrite** (0.1b) — the DB snapshots are in a public repo's
   history; until rewritten they stay fetchable. Announce before force-pushing.
2. **Watch CI** on this push; fix any compile fallout from the `flags/` work.
3. **P1 kickoff on a machine with Android Studio:** pin `litertlm-android`, manifest
   `uses-native-library` entries, arm64-only ABI, R8 keep rules, then the 10-day fast
   path (profile device → first completion → `LocalLiteRtEngine` → tool bridge →
   airplane-mode test → numbers into `docs/BENCHMARKS.md`).
4. Later: licenses screen (0.6), gitleaks staged hook (after 0.1b), tool taxonomy
   (3.1), SensitiveDataGuard (6.2).
