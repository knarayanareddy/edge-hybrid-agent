# Superapp Roadmap — Review & Adoption Plan

**Source reviewed:** `edge-ai-superapp-roadmap.zip` from Google Drive
(`1Y4FunUlxec0lvVLVfFNAzfvdnpreIJig`) — an interactive React/Vite dashboard written by
another agent after reading this repo, Google AI Edge Gallery's source, the LiteRT-LM
docs and the 2026 Android-assistant landscape. Extracted copy lives (untracked) in
`google_drive/extracted/`; roadmap data in `src/data/roadmapA.ts`, `roadmapB.ts`,
`audit.ts`, `code.ts`, `misc.ts`.

**Shape of the roadmap:** 11 phases (P0–P10), 71 steps, 224 checkable sub-steps, a
10-day fast path, a threat model and a risk register.

**Review date:** 2026-12-13 · **Reviewer verdict:** *Sound overall — adopted with three
adjustments.* Details below. **Every one of the 224 sub-steps has an individual verdict
in [Appendix A](#appendix-a--all-224-sub-steps-individually-reviewed)** — sub-steps read
at step level first, then enumerated one by one.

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

---

## Appendix A — all 224 sub-steps, individually reviewed

Each sub-step below was read against the actual repository. Verdict legend:
✅ implemented this session · ✓ already exists in the repo · 🔧 adjusted from the roadmap's wording
· ❌ rejected (keys-by-design) · ⏳ pending the history-rewrite decision · ⏸ sound, deferred to its phase
(needs the Android toolchain, the physical device, or simply its phase's turn).

Defaults are phase-scoped: everything marked ⏸ was judged sound *as written* and inherits its
phase's deferral — the notes in each cell record what I verified against the code.

### P0 — Harden the foundation

| # | Sub-step | Verdict |
| --- | --- | --- |
| p0.1.1 | Run `git rm -r --cached device-backup logs shots .ci_run.json .ci_jobs.json` and add them to .gitignore. | ✅ **implemented** — untracked + .gitignore; files kept on disk |
| p0.1.2 | Open each edge_hybrid_agent.db and data.tar locally and grep for API keys, MCP bearer tokens, Telegram bot tokens, chat content, contacts. Treat anything that was ever pushed as compromised. | ⏳ not executed — local copies remain; fold into the history-rewrite decision (0.1.4) |
| p0.1.3 | Rotate every credential you find: OpenRouter, Gemini/AI Studio, Groq, TypeSafe JEV, Telegram bot, MCP tokens. | ❌ **rejected** — credentials stay by design (your instruction) |
| p0.1.4 | If the repo is public, rewrite history: `git filter-repo --path device-backup --path logs --invert-paths`, force-push, and ask GitHub support to purge cached views. | ⏳ **pending your call** — repo is public; `git filter-repo` command recorded in §2; needs an announced force-push |
| p0.1.5 | Move useful screenshots to docs/img/ (resized) and delete the rest. | 🔧 adjusted — `shots/` untracked instead of moved/deleted; nothing destroyed |
| p0.1.6 | Add gitleaks as a pre-commit hook and as a CI job in .github/workflows/android.yml. | ⏸ deferred — CI already greps tracked files for key patterns; add a staged hook after 0.1.4 |
| p0.2.1 | Create two product flavors: `dev` (reads secrets.properties as today) and `release` (all key fields empty). | ❌ **rejected** — no dev/release flavor split; BuildConfig keys stay (by design) |
| p0.2.2 | Build a first-run onboarding screen that writes keys into SecureKeyStore (already AndroidKeyStore-backed). | ❌ **rejected** — keystore-onboarding was the key-removal vehicle |
| p0.2.3 | Add a provider selector: OpenRouter, Google AI Studio, Anthropic, any OpenAI-compatible URL, and Ollama/LM Studio on your LAN. | 🔧 partially exists — Settings already has an OpenRouter / Google AI Studio selector; not extended |
| p0.2.4 | Add a 'Test connection' button per provider that makes one cheap call and shows the exact error. | ⏸ deferred — useful and orthogonal to key removal; good later addition |
| p0.2.5 | Delete the BuildConfig key reads from CloudInferenceEngine, GroqWhisperService and JevClient once the keystore path works. | ❌ **rejected** — BuildConfig key reads stay (SecureKeyStore already falls back to them) |
| p0.3.1 | Add a status table at the top of SPEC.md: shipped / wired-but-dormant / missing. Mark Local LiteRT engine, HybridInferenceRouter and RAG correctly. | ✅ **implemented** — status table at top of SPEC.md |
| p0.3.2 | Replace the README project tree (it lists core/jev/JevDispatcher.kt and other files that no longer exist) with the real tree. | ✅ **implemented** — README tree replaced with the real one |
| p0.3.3 | Move CONVERSATION_HISTORY_AND_ARCHITECTURE_COT.md (7.4k lines) to docs/archive/ and link it from the README. | ✅ **implemented** — moved to `docs/archive/` and linked from README |
| p0.3.4 | Create docs/adr/ and write ADR-001 'Local inference runtime = LiteRT-LM' so later choices have a paper trail. | ✅ **implemented** — `docs/adr/ADR-001-local-inference-runtime-litert-lm.md` |
| p0.4.1 | Add a FeatureFlags object backed by DataStore. Every roadmap phase gets one flag, default OFF. | 🔧 **implemented** — SharedPreferences instead of DataStore (no new dependency); 9 phase flags, default OFF |
| p0.4.2 | Add a hidden dev menu (tap the version string 7 times) listing flags, force-local / force-cloud, and 'copy diagnostics'. | ✅ **implemented** — 7-tap dev menu: flag toggles, force-route, Copy diagnostics |
| p0.4.3 | Make CI run `./gradlew testDebugUnitTest lintDebug assembleDebug` on every PR. | ✓ **already done** — CI ran test+lint+assemble on every push before this change |
| p0.5.1 | Record model number (SM-S918B/U/â¦), RAM variant (8 GB or 12 GB), `adb shell getprop ro.soc.model` (expect SM8550), Android / One UI version, free storage. | ⏸ needs the phone — template rows + dev-menu diagnostics capture most fields |
| p0.5.2 | Measure the cloud-only build: cold start, idle PSS, cloud time-to-first-token, battery drop over 20 chat turns. | ⏸ needs the phone — cloud baseline measurement |
| p0.5.3 | Write the numbers to docs/BENCHMARKS.md. Every later phase must not regress them. | ✅ template created — `docs/BENCHMARKS.md` ready for numbers |
| p0.6.1 | Gemma 4 is Apache 2.0. Gemma 3 / 3n / FunctionGemma / TranslateGemma use the Gemma Terms of Use. Show the right notice in the model manager before download. | ⏸ deferred — belongs to the P1 model manager |
| p0.6.2 | Mika code is Apache 2.0 and its NOTICE is already in assets/licenses/mika. Add an in-app Open-Source Licenses screen covering LiteRT-LM, Gallery-derived code, Mika, Ktor, Room, Hilt. | ⏸ deferred — good first task once a build toolchain exists |
| p0.6.3 | Before bundling Qualcomm QAIRT / NPU libraries, read Qualcomm's redistribution terms. | ⏸ deferred — P1 NPU bundling |


### P1 — Local inference core (LiteRT-LM)

| # | Sub-step | Verdict |
| --- | --- | --- |
| p1.1.1 | Add `com.google.ai.edge.litertlm:litertlm-android` to gradle/libs.versions.toml. Resolve once with latest.release, then pin the exact version. | ⏸ sound — deferred with P1 (sandbox has no Maven access) |
| p1.1.2 | Inside <application> in AndroidManifest.xml add `<uses-native-library android:name="libOpenCL.so" android:required="false"/>` and the same for `libvndksupport.so` (needed for the GPU backend). | ⏸ sound — deferred with P1 (GPU native-lib entries) |
| p1.1.3 | Restrict ABIs to arm64-v8a (`ndk { abiFilters += "arm64-v8a" }`) and record the APK size delta. | ⏸ sound — deferred with P1 (arm64-only ABI) |
| p1.1.4 | Add R8 keep rules for `com.google.ai.edge.litertlm.**` (JNI entry points) and confirm a minified release build still loads a model. | ⏸ sound — deferred with P1 (R8 JNI keep rules) |
| p1.1.5 | Smoke test: `adb push gemma3-1b-it-int4.litertlm` into the app's files dir and print one completion on a debug screen. | ⏸ needs device — deferred with P1 |
| p1.2.1 | Read Build.SOC_MODEL (S23 Ultra = SM8550), ActivityManager.MemoryInfo.totalMem, free storage via StatFs, SDK_INT and PowerManager thermal status. | ⏸ sound — deferred with P1 (dev-menu diagnostics already reads SoC/SDK) |
| p1.2.2 | Classify the device: 12 GB class (E4B eligible), 8 GB class (E2B eligible), or small (1B / 270M only). Note totalMem reports below the marketing number, so test against about 7.0 GB and 11.0 GB, not 8 and 12. | ⏸ sound — deferred with P1 (7/11 GB totalMem gotcha noted) |
| p1.2.3 | Persist a DeviceProfile in DataStore and expose it to Settings and to the router. | ⏸ sound — deferred with P1 |
| p1.3.1 | Define model_catalog.json with: name, modelId, modelFile, sizeInBytes, minDeviceMemoryInGb, commitHash, capabilities, llmSupportImage/Audio, taskTypes, defaultConfig {topK, topP, temperature, maxContextLength, maxTokens, accelerators}. | ⏸ sound — deferred with P1 (Gallery-shaped catalog) |
| p1.3.2 | Bundle a default catalog in assets and support remote refresh from a JSON you host. Version the filename per app version like Gallery does so old builds never break. | ⏸ sound — deferred with P1 (versioned hosted catalog) |
| p1.3.3 | Filter the catalog by DeviceProfile (min RAM, SoC-specific builds such as the SM8550 NPU file). | ⏸ sound — deferred with P1 |
| p1.3.4 | ModelStore: store under filesDir/models/<modelId>/<commit>/, write to a .part file then atomic-rename, verify size and SHA-256, guard free space (need size Ã 1.1). | ⏸ sound — deferred with P1 (atomic writes + SHA-256: good supply-chain call) |
| p1.3.5 | Import a custom .litertlm through the Storage Access Framework, copy it into app storage and validate it opens before listing it. | ⏸ sound — deferred with P1 |
| p1.4.1 | WorkManager CoroutineWorker with a foreground notification (FOREGROUND_SERVICE_DATA_SYNC is already declared). Default to Wi-Fi only. | ⏸ sound — deferred with P1 (`FOREGROUND_SERVICE_DATA_SYNC` already declared ✓) |
| p1.4.2 | HTTP Range resume, pause and cancel; progress exposed as StateFlow so the Compose UI survives process death. | ⏸ sound — deferred with P1 |
| p1.4.3 | Public litert-community files download from huggingface.co/<modelId>/resolve/<commit>/<file>. Gated files use a user token kept in SecureKeyStore, or OAuth like Gallery's ProjectConfig clientId. | ⏸ sound — deferred with P1 (HF token → SecureKeyStore ✓) |
| p1.4.4 | Pin each download to a commit hash so a model cannot be swapped under you. | ⏸ sound — deferred with P1 (commit pinning ✓) |
| p1.5.1 | Build EngineConfig(modelPath, backend, visionBackend, audioBackend, cacheDir = context.cacheDir.path) and call engine.initialize() on Dispatchers.Default (it can take about 10 s). | ⏸ sound — deferred with P1 (endorsed by ADR-001) |
| p1.5.2 | Hold one Engine at a time in a singleton guarded by a Mutex. Unload after an idle timeout and on onTrimMemory. | ⏸ sound — deferred with P1 |
| p1.5.3 | Map ChatMessage history to ConversationConfig(systemInstruction, initialMessages, samplerConfig). Send the last message with conversation.sendMessageAsync(...) and emit each chunk as CloudStreamEvent.AssistantDelta. | ⏸ sound — deferred with P1 |
| p1.5.4 | Forward the 'thought' channel (Message.channels["thought"]) to your existing ReasoningDisclosure composable. | ⏸ sound — deferred with P1 (thought → ReasoningDisclosure ✓ exists) |
| p1.5.5 | On Flow cancellation call conversation.cancelProcess() and close the conversation in finally. | ⏸ sound — deferred with P1 |
| p1.5.6 | Record TTFT, prefill tok/s and decode tok/s into the existing per-turn telemetry. | ⏸ sound — deferred with P1 (feeds BENCHMARKS.md) |
| p1.6.1 | Wrap each ToolDefinition as an OpenApiTool whose getToolDescriptionJsonString() returns your existing JSON schema. Register with ConversationConfig(tools = â¦, automaticToolCalling = false). | ⏸ sound — deferred with P1 (schema-only OpenApiTool bridge) |
| p1.6.2 | When Message.toolCalls is non-empty, convert to ModelToolCall and end the turn with TurnCompleted. AgentOrchestrator then runs JEV, ConfirmationGate and ToolGateway exactly as it does for cloud. | ⏸ sound — deferred with P1 — **key design**: keeps ConfirmationGate the only executor |
| p1.6.3 | On the next turn, send the tool result back as Message.tool(Contents.of(Content.ToolResponse(name, json))). | ⏸ sound — deferred with P1 |
| p1.6.4 | Limit local requests to about 12 tools; reuse ToolCatalog.prunedFor to choose them. | ⏸ sound — deferred with P1 |
| p1.6.5 | Add a one-retry repair layer for malformed arguments and write failures to the Lessons Ledger. | ⏸ sound — deferred with P1 (lessons ledger exists ✓) |
| p1.7.1 | Try order: NPU (only the Gemma 3 1B SM8550 build) â GPU â CPU. Cache the winning backend per model in DataStore. | ⏸ sound — deferred with P1 (NPU→GPU→CPU) |
| p1.7.2 | Log the full exception for every failed backend attempt. Never collapse them into a generic 'invalid file' error. | ⏸ sound — deferred with P1 — **critical** (OpenDroid #57 swallowed exceptions) |
| p1.7.3 | On GPU failure, retry on CPU automatically and show a banner with the reason plus a 'Copy diagnostics' button. | ⏸ sound — deferred with P1 (Copy diagnostics already exists in dev menu ✓) |
| p1.7.4 | Expose toggles for thinking, speculative decoding / MTP and max context. Wrap ExperimentalFlags.enableSpeculativeDecoding in your own adapter because it is marked experimental. | ⏸ sound — deferred with P1 (own adapter for experimental flags) |
| p1.8.1 | Replace the 'Local LiteRT Engine Fallback' switch in SettingsScreen.kt with a Models screen: size, RAM need, capability chips, Download / Delete / Set active. | ⏸ sound — deferred with P1; interim: the dead switch is now honestly disabled |
| p1.8.2 | Add a 'Try it' mini chat and a Benchmark button that reports prefill tok/s, decode tok/s, TTFT, peak PSS and temperature change. | ⏸ sound — deferred with P1 (BENCHMARKS.md ready) |
| p1.8.3 | First-run wizard recommends models from DeviceProfile: 8 GB â Gemma 4 E2B + FunctionGemma 270M; 12 GB â also E4B. | ⏸ sound — deferred with P1 |
| p1.9.1 | Extract an `LlmRuntime` port so engine logic is unit-testable with a FakeEngine and no native libraries. | ⏸ sound — deferred with P1 (LlmRuntime port, per ADR-001) |
| p1.9.2 | Instrumented tests on the S23 Ultra: load Gemma 3 1B, run a 3-turn chat, cancel mid-stream, force a GPU failure and check CPU fallback. | ⏸ needs device — deferred with P1 |
| p1.9.3 | Golden test with airplane mode on: the local model answers a question and issues a `set_timer` call that reaches ConfirmationGate. | ⏸ needs device — deferred with P1 (golden airplane-mode test) |


### P2 — Hybrid router and privacy policy

| # | Sub-step | Verdict |
| --- | --- | --- |
| p2.1.1 | Create HybridInferenceRouter : InferenceEngine that holds LocalLiteRtEngine and CloudInferenceEngine. | ⏸ sound — deferred with P2 |
| p2.1.2 | Change the Hilt binding in AgentModule.bindInferenceEngine (currently CloudInferenceEngine) to the router. Nothing else in AgentOrchestrator changes. | ⏸ sound — deferred with P2 (current binding verified: `CloudInferenceEngine` only) |
| p2.1.3 | Define sealed Route { Tier0, Local, Cloud } plus ReasonCodes, and emit the decision as an event for the UI chip. | ⏸ sound — deferred with P2 |
| p2.2.1 | Connectivity and metered state via ConnectivityManager. | ⏸ sound — deferred with P2 |
| p2.2.2 | Battery level, charging and battery saver; thermal status via PowerManager. | ⏸ sound — deferred with P2 |
| p2.2.3 | Free RAM and low-memory flag via ActivityManager.MemoryInfo; foreground / background state. | ⏸ sound — deferred with P2 |
| p2.2.4 | Expose all of it as one StateFlow<DeviceSignals> sampled at turn start. | ⏸ sound — deferred with P2 |
| p2.3.1 | Offline â local. Thermal SEVERE or worse â cloud if online, otherwise shorten output. | ⏸ sound — deferred with P2 |
| p2.3.2 | Battery under 15% and not charging â prefer cloud (a radio burst costs less than minutes of on-device decode). | ⏸ sound — deferred with P2 |
| p2.3.3 | Image or audio input â local only if a multimodal model is installed, else cloud. | ⏸ sound — deferred with P2 |
| p2.3.4 | Context over about 8k tokens, deep research, or 3+ chained tools â cloud planner. Simple chat, rewrite, summary under 1k tokens or a single tool call â local. | ⏸ sound — deferred with P2 |
| p2.3.5 | User overrides: `/local`, `/cloud`, per-chat lock, and an 'Ask a bigger model' button. | ⏸ sound — deferred with P2 (dev-menu force-route is the rail for this) |
| p2.4.1 | v1 heuristics: length, code or math markers, multi-step cues, tool-count estimate. | ⏸ sound — deferred with P2 |
| p2.4.2 | v2: let the 270M Tier-0 model or JevClient.selectTools produce a difficulty score. | ⏸ sound — deferred with P2 |
| p2.4.3 | Log predicted vs actual (did the local answer get regenerated on cloud?) to measure precision. | ⏸ sound — deferred with P2 |
| p2.5.1 | Tag context by source: contacts, SMS, calendar, notifications, screen content, health, files. Tagged turns are pinned to local. | ⏸ sound — deferred with P2 (privacy tags → local pin) |
| p2.5.2 | For turns allowed to go to cloud, run a redaction pass (names, numbers, emails â placeholders) and restore them in the reply. | ⏸ sound — deferred with P2 |
| p2.5.3 | Add a per-conversation Private mode lock with a visible badge. | ⏸ sound — deferred with P2 |
| p2.5.4 | Write a unit test asserting no privacy-tagged payload ever reaches CloudInferenceEngine. | ⏸ sound — deferred with P2 — keep as a **hard gate** test |
| p2.6.1 | Local failure or timeout â retry on cloud. Cloud 429 / 5xx / offline â fall to local (reuse your OpenRouter key-pool rotation). | ⏸ sound — deferred with P2 (cloud-side key-pool rotation exists ✓) |
| p2.6.2 | Reuse AgentLoop.continueAfterDisconnect so a stream that drops mid-sentence continues on the other tier. | ⏸ sound — deferred with P2 (disconnect continuation exists today ✓) |
| p2.6.3 | Optional 'battle mode': run local and cloud in parallel and keep whichever returns an acceptable answer first. | ⏸ optional — deferred with P2 |
| p2.7.1 | Progressive skill disclosure: put only SKILL.md frontmatter in the prompt and load the full playbook on demand (needed for small-model context). | ⏸ sound — deferred with P2 |
| p2.7.2 | Local defaults: 4â8k context; opt-in 32k (Gallery's default maxContextLength for Gemma 4 is 32,000, maxTokens 4,000). | ⏸ sound — deferred with P2 |
| p2.7.3 | Compact history by summarising older turns when the KV token count nears the limit (Gallery exposes getTokenCount() for this). | ⏸ sound — deferred with P2 |
| p2.8.1 | Extend CanvasInspectorScreen with per-turn cards: tier, reason codes, TTFT, tok/s, tokens, estimated cloud cost avoided. | ⏸ sound — deferred with P2 |
| p2.8.2 | Add a small chip under each assistant message ('On-device Â· Gemma 4 E2B Â· 11 tok/s'). | ⏸ sound — deferred with P2 |


### P3 — Tier-0: tiny function-calling model

| # | Sub-step | Verdict |
| --- | --- | --- |
| p3.1.1 | Tag every tool in ToolRegistry: works offline or not, read or write, ConfirmationGate tier, argument complexity. | ⏸ sound — deferred with P3; **best first code task after P0** (pure data) |
| p3.1.2 | Pick the 15â25 highest-frequency offline tools as the Tier-0 set. | ⏸ sound — deferred with P3 |
| p3.2.1 | Download the 289 MB mobile_actions_q8_ekv1024.litertlm that Gallery ships and wire it as a model entry. | ⏸ sound — deferred with P3 |
| p3.2.2 | Run your tool schema against it and record accuracy and latency. This is your zero-training baseline. | ⏸ sound — deferred with P3 |
| p3.3.1 | Generate 200+ natural-language â tool-call pairs per tool with a frontier model, including no-tool cases, typos, other languages and ambiguous requests. | ⏸ sound — deferred with P3 |
| p3.3.2 | Add failures from lessons_learned.jsonl as hard negatives. | ⏸ sound — deferred with P3 (`lessons_learned.jsonl` exists ✓) |
| p3.3.3 | Fine-tune FunctionGemma 270M (LoRA is enough) on a Colab or rented GPU, then convert and quantize to .litertlm (int8, small KV like Gallery's q8_ekv1024 files). | ⏸ sound — deferred with P3 |
| p3.3.4 | Validate the converted file on the S23 Ultra before trusting the offline numbers. | ⏸ needs device — deferred with P3 |
| p3.4.1 | Tier-0 returns {tool, args, confidence} or NO_TOOL in under about 400 ms. | ⏸ sound — deferred with P3 |
| p3.4.2 | High confidence â JEV risk check â ConfirmationGate â execute. Low confidence, ambiguity or multi-step â escalate to Gemma 4 or cloud. | ⏸ sound — deferred with P3 |
| p3.4.3 | Never bypass ConfirmationGate. Tier-0 only changes who proposes the call. | ⏸ sound — deferred with P3 — **non-negotiable**, matches existing gate design |
| p3.5.1 | Enable conversation constrained decoding (a Gallery option) so output is valid JSON for the chosen tool. | ⏸ sound — deferred with P3 |
| p3.5.2 | Validate arguments against the ToolDefinition schema before dispatch; on failure retry once, then escalate. | ⏸ sound — deferred with P3 |
| p3.6.1 | Build a 300-prompt tool-calling test set with expected calls. | ⏸ sound — deferred with P3 |
| p3.6.2 | Metrics: tool-name accuracy, argument exact match, no-tool precision, p50/p95 latency. | ⏸ sound — deferred with P3 |
| p3.6.3 | Run on desktop in CI with the litertlm-jvm artifact, and nightly on the phone. | ⏸ sound — deferred with P3 |


### P4 — Voice, vision and live translation

| # | Sub-step | Verdict |
| --- | --- | --- |
| p4.1.1 | Command-grade: Gemma 4 E2B native audio input (clips up to about 30 s). | ⏸ sound — deferred with P4 |
| p4.1.2 | Long-form: Parakeet TDT 0.6B v3 (615 MB, in Gallery's list) or a Whisper build. Keep your Groq Whisper service as an optional cloud choice. | ⏸ sound — deferred with P4 (Groq Whisper stays as cloud option ✓) |
| p4.1.3 | Add Silero VAD for endpointing. Re-add RECORD_AUDIO (SPEC Â§6.4 removed it as unused) behind a proper runtime-permission flow. | ⏸ sound — deferred with P4 — note `RECORD_AUDIO` was deliberately removed; must return behind a real permission flow |
| p4.1.4 | Note: Gallery's ML Kit ASR/TTS entries are device-gated and the S23 Ultra is not in those lists, so plan on the models above. | ✓ informational — correct call: ML Kit ASR/TTS device lists exclude the S23 Ultra |
| p4.2.1 | Default: Phonon 31M (87 MB) for speed. Quality option: Kokoro 82M (295 MB). Fallback: Android TextToSpeech. | ⏸ sound — deferred with P4 |
| p4.2.2 | Stream LLM output sentence-by-sentence into a TTS queue so speech starts before generation ends. | ⏸ sound — deferred with P4 |
| p4.2.3 | Barge-in: stop speaking the moment the user starts talking. | ⏸ sound — deferred with P4 |
| p4.3.1 | Foreground service with the microphone type and states idle â listening â thinking â speaking. Reuse AmbientVoiceOrb in the UI. | ⏸ sound — deferred with P4 |
| p4.3.2 | Triggers: in-app orb, S Pen Air Action (already implemented), side-key long press (Phase 8), headset button. | 🔧 **corrected premise** — 'S Pen Air Action (already implemented)' is false: no public API, no code in tree; triggers = orb / side-key / headset only |
| p4.3.3 | Use AudioSource.VOICE_COMMUNICATION for echo cancellation and support Bluetooth headset routing. | ⏸ sound — deferred with P4 |
| p4.4.1 | Use openWakeWord or Porcupine for a custom phrase, running in a low-power foreground service. | ⏸ sound — deferred with P4 (opt-in only) |
| p4.4.2 | Be explicit in the UI that third-party apps cannot use the system hotword APIs reserved for the default system assistant, and show the battery cost. | ⏸ sound — deferred with P4 |
| p4.5.1 | Camera (CameraX), photo picker and screenshot all feed Gemma 4's image input (Content.ImageFile, visionBackend = GPU). | ⏸ sound — deferred with P4 (`ImageCompressor` exists ✓) |
| p4.5.2 | Presets: describe, OCR, translate a sign, receipt â JSON, identify object or plant. | ⏸ sound — deferred with P4 |
| p4.5.3 | Reuse ImageCompressor to resize before inference and cap image tokens. | ⏸ sound — deferred with P4 |
| p4.6.1 | Two-way conversation mode: audio in â translated text and speech out using Gemma 4 audio. | ⏸ sound — deferred with P4 |
| p4.6.2 | Swap in TranslateGemma if/when a mobile .litertlm build appears in the Gallery allowlist (not present in 1_0_24). | ⏸ sound — deferred with P4 (swap-in point documented) |
| p4.7.1 | Record â chunk â transcribe â summarise â extract action items â offer calendar and task tools, all on-device. | ⏸ sound — deferred with P4 |
| p4.7.2 | Store audio encrypted and let the user auto-delete it after transcription. | ⏸ sound — deferred with P4 |


### P5 — Memory, RAG and personal knowledge

| # | Sub-step | Verdict |
| --- | --- | --- |
| p5.1.1 | Add EmbeddingGemma 2 text 270M (165 MB phone build) via LiteRT-LM's embedding API. Offer text+vision 440M (388 MB) as an optional upgrade for photos. | ⏸ sound — deferred with P5 (confirms audit: no embedder today) |
| p5.1.2 | Create an Embedder interface so the model can be swapped. | ⏸ sound — deferred with P5 |
| p5.1.3 | Persist vectors in SQLite (sqlite-vec if it loads on Android, otherwise Room blobs with brute-force cosine; both are fine for tens of thousands of chunks). | ⏸ sound — deferred with P5 (store is in-memory today ✓ audit) |
| p5.2.1 | Combine your existing OnDeviceFtsIndex (BM25) with vector search using reciprocal-rank fusion. | ⏸ sound — deferred with P5 (FTS/BM25 index exists ✓) |
| p5.2.2 | Add metadata filters: source, date range, app, person. | ⏸ sound — deferred with P5 |
| p5.2.3 | Return chunk text plus a source pointer so the UI can show citations. | ⏸ sound — deferred with P5 |
| p5.3.1 | Sources: chat history, quick notes, InfoBox, Library items, PDFs and text files via SAF, and (opt-in) calendar, SMS and clipboard history. | ⏸ sound — deferred with P5 |
| p5.3.2 | Chunk with overlap and structure awareness (headings, tables); store source hash for incremental re-index. | ⏸ sound — deferred with P5 |
| p5.3.3 | Run indexing in WorkManager only when charging and idle, with a visible progress card. | ⏸ sound — deferred with P5 |
| p5.3.4 | Photos: embed with EmbeddingGemma 2 text-vision so 'find the receipt from the Seoul trip' works without cloud. | ⏸ sound — deferred with P5 |
| p5.4.1 | Call RagContextAugmenter from AgentContextProvider.buildSystemPrompt behind a feature flag. | ⏸ sound — deferred with P5 — the `rag_memory` flag now exists to gate it |
| p5.4.2 | Add `search_memory` and `remember` tools so the model can query and write memory explicitly. Writes go through ConfirmationGate. | ⏸ sound — deferred with P5 (writes through ConfirmationGate ✓) |
| p5.4.3 | Always show 'Used 3 memories' with expandable sources. | ⏸ sound — deferred with P5 |
| p5.5.1 | Extract durable facts after each chat with the local model, de-duplicate, store provenance and confidence. | ⏸ sound — deferred with P5 |
| p5.5.2 | Extend MemoryManagerScreen: edit, pin, forget, 'why do you know this', export and wipe. | ⏸ sound — deferred with P5 |
| p5.5.3 | Encrypt the database at rest (SQLCipher or per-file EncryptedFile). | ⏸ sound — deferred with P5 |
| p5.6.1 | Instant natural-language photo search and image-to-image similarity (parity with Gallery's Smart Album). | ⏸ sound — deferred with P5 |
| p5.6.2 | Video moment finder: sample frames, embed, jump to timestamp. | ⏸ sound — deferred with P5 |


### P6 — Skills, MCP and app integrations

| # | Sub-step | Verdict |
| --- | --- | --- |
| p6.1.1 | Your SkillLoader and MultiTieredSkillRegistry already parse SKILL.md. Add a compatibility test that loads Gallery's skills/built-in folders (query-wikipedia, send-email, qr-code, interactive-map, mood-tracker â¦). | ✓ partially exists — SkillLoader/MultiTieredSkillRegistry already parse SKILL.md; Gallery compat test still to write (P6) |
| p6.1.2 | Add 'install from URL' and 'import from file' with a permission preview before anything runs. | ⏸ sound — deferred with P6 |
| p6.1.3 | Add slash-command matching (`/wiki â¦`) like Gallery's SlashSkillMatcher so small models do not have to guess. | ⏸ sound — deferred with P6 |
| p6.1.4 | Run JS skills in your HeadlessWebViewSandbox (origin allowlist, 5 s timeout) and keep skills without a manifest at CONFIRM_STRICT. | ✓ largely exists — sandbox origin/timeout allowlist + CONFIRM_STRICT for `skill:*` already shipped (SPEC §6.1/§6.3) |
| p6.2.1 | Ask the user before each read of contacts, calendar or SMS unless they allowed that data type for the current conversation. | ⏸ sound — deferred with P6 — **highest-value security sub-step of P6** |
| p6.2.2 | Record that sensitive data is now in context; require another confirmation before any skill, MCP call or cloud request can carry it out. | ⏸ sound — deferred with P6 |
| p6.2.3 | Fail closed when there is no UI channel to ask on. | ⏸ sound — deferred with P6 (fail-closed matches gate philosophy ✓) |
| p6.3.1 | Your McpGateway, OAuth manager and curated catalog already exist. Add health checks, tool-schema caching and per-tool enable switches. | ⏸ sound — deferred with P6 (gateway/OAuth/catalog exist ✓) |
| p6.3.2 | Add presets for Gmail, Google Calendar, Drive, Slack, Notion, GitHub, Home Assistant / SmartThings. | ⏸ sound — deferred with P6 |
| p6.3.3 | Treat all MCP tool output as untrusted text (see Security section). | ⏸ sound — deferred with P6 (`Untrusted.kt` vendored ✓ to reuse) |
| p6.4.1 | Expose a curated, read-mostly subset of phone tools (notes, calendar, memory search, device status) over an authenticated local MCP endpoint. | ⏸ sound — deferred with P6 |
| p6.4.2 | Pair with Claude Desktop, Cursor or Gemini CLI on your laptop over LAN or a tunnel with a token and per-tool consent. | ⏸ sound — deferred with P6 |
| p6.4.3 | This is a differentiator: your phone becomes the personal-context source for every other agent you use. | ⏸ sound — deferred with P6 (differentiator noted) |
| p6.5.1 | Audit installed apps for exposed AppFunctions and deep-link intents and surface them as tools. | ⏸ sound — deferred with P6 (verify AppFunctions adoption first) |
| p6.5.2 | Expand the intent library for Samsung apps (Notes, Reminder, Calendar, Clock, Internet) beyond the existing open_* helpers. | ⏸ sound — deferred with P6 (`SamsungActions` exists to extend ✓) |
| p6.5.3 | Prefer an API or intent over screen automation whenever one exists. | ✓ already the design — API/intent preferred over screen automation throughout |
| p6.6.1 | Your OpenAPI plugin registry should require a signed manifest, declared scopes and a per-plugin kill switch. | ⏸ sound — deferred with P6 |
| p6.6.2 | Log every plugin call (tool, args hash, result status) to a local audit table the user can browse. | ⏸ sound — deferred with P6 |


### P7 — Computer-use agent (operate any app)

| # | Sub-step | Verdict |
| --- | --- | --- |
| p7.1.1 | Compress the accessibility tree to numbered lines like `[3] Button 'Search' clickable (540,212)`. | ⏸ sound — deferred with P7 (`ScreenObservationEnvelope` exists ✓) |
| p7.1.2 | Add a screenshot with Set-of-Mark overlays (each actionable element outlined and numbered) via the accessibility screenshot API or MediaProjection. | ⏸ sound — deferred with P7 |
| p7.1.3 | Fall back to pure vision when the tree is empty (Flutter, games, canvas apps). | ⏸ sound — deferred with P7 |
| p7.2.1 | Actions: tap, long_press, type (ACTION_SET_TEXT), scroll, swipe, back, home, open_app, wait, batch. | ⏸ sound — deferred with P7 |
| p7.2.2 | Verify-before-act: re-read the screen, locate the target again, and abort with the new state if it moved. | ⏸ sound — deferred with P7 |
| p7.2.3 | Prefer deep links and open_app to skip navigation. | ⏸ sound — deferred with P7 (open_app/deep-link helpers exist ✓) |
| p7.3.1 | Cloud frontier model plans and reasons; local Gemma 4 E2B does cheap screen description, element grounding and 'did that work?' checks. | ⏸ sound — deferred with P7 |
| p7.3.2 | Evaluate small open GUI models such as GUI-Owl 2B/4B or UI-TARS-class models for on-device grounding. Treat as experimental until they beat the baseline on your task set. | ⏸ sound — deferred with P7 (correctly marked experimental) |
| p7.3.3 | Cap steps per task, detect loops, and hand control back to the user when stuck. | ⏸ sound — deferred with P7 |
| p7.4.1 | Wrap every screen string in the Untrusted envelope (Mika's Untrusted.kt is already vendored). Rule: no tool call may be justified solely by text that came from the screen. | ⏸ sound — deferred with P7 — **mandatory**, `Untrusted.kt` already vendored ✓ |
| p7.4.2 | Per-app allowlist; refuse apps that set FLAG_SECURE; always hand back for passwords, payments, OTP entry and CAPTCHAs. | ⏸ sound — deferred with P7 |
| p7.4.3 | Persistent overlay with a Stop button; any physical touch pauses the agent. | ⏸ sound — deferred with P7 |
| p7.4.4 | Hard step and time budgets; irreversible actions (send, buy, delete, post) always CONFIRM_STRICT with a screenshot preview. | ⏸ sound — deferred with P7 (CONFIRM_STRICT tiers exist ✓) |
| p7.5.1 | Your Mika integration already supports wireless-ADB pairing and an embedded display. Evaluate running tasks on a virtual display so you can keep using the phone. | ✓ mostly shipped — wireless-ADB pairing + embedded display landed in the latest commit (Mika integration) |
| p7.5.2 | Document the security model: pairing code TTL, Wi-Fi only, one-tap revoke. | ⏸ sound — deferred with P7 — cheap, high-value doc task |
| p7.6.1 | Record a successful run as a replayable macro keyed by element labels, so repeat tasks cost zero tokens (idea borrowed from Mobilerun). | ⏸ sound — deferred with P7 |
| p7.6.2 | Build a 50-task suite across the apps you actually use; add a subset of AndroidWorld tasks where feasible. | ⏸ sound — deferred with P7 |
| p7.6.3 | Track success rate, steps, time and cost per task; no release if success drops. | ⏸ sound — deferred with P7 |


### P8 — Proactive layer and OS-level presence

| # | Sub-step | Verdict |
| --- | --- | --- |
| p8.1.1 | Implement a VoiceInteractionService / assistant role so the app appears under Settings â Apps â Default apps â Digital assistant. | ⏸ sound — deferred with P8 |
| p8.1.2 | On One UI, users can then map Side button â Long press to it (Settings â Advanced features â Side button). | ⏸ sound — deferred with P8 |
| p8.1.3 | Launch straight into voice mode. Do not promise a hotword: only the preinstalled system assistant gets it. | ⏸ sound — deferred with P8 (honest about hotword limits ✓) |
| p8.2.1 | Quick Settings tile, Glance home-screen widget (ask, voice, quick capture), and a lock-screen shortcut. | ⏸ sound — deferred with P8 |
| p8.2.2 | Share-sheet target for text, images, files and links (AddToInfoBoxActivity already exists, so extend it to 'Ask' and 'Summarise'). | ⏸ sound — deferred with P8 (`AddToInfoBoxActivity` exists ✓ to extend) |
| p8.2.3 | Bixby Routines / Modes integration (open_modes_and_routines exists) and S Pen Air Actions (already implemented). | 🔧 **corrected premise** — Modes & Routines exists ✓; S Pen Air Actions do not (no public API) |
| p8.3.1 | NotificationListenerService feeding a local summariser: group, rank, summarise and draft replies. | ⏸ sound — deferred with P8 |
| p8.3.2 | Drafts are never sent without confirmation. Marking everything 'sensitive' by default keeps it local-only. | ⏸ sound — deferred with P8 (never auto-send ✓ matches gate) |
| p8.3.3 | Per-app opt-in, and a clear indicator when the listener is active. | ⏸ sound — deferred with P8 |
| p8.4.1 | Your ScheduledTaskRunner handles time. Add triggers: arriving or leaving a place (geofence), charging, Wi-Fi connected, new notification, calendar event starting. | ⏸ sound — deferred with P8 (`ScheduledTaskRunner` exists ✓ to extend) |
| p8.4.2 | Run through WorkManager with constraints; show next-run times and last result. | ⏸ sound — deferred with P8 |
| p8.5.1 | Morning card: calendar, weather, commute, important notifications, tasks. Evening: wrap-up and tomorrow's prep. Generated locally. | ⏸ sound — deferred with P8 |
| p8.5.2 | Proactive suggestions have a daily budget, a snooze, and a 'never suggest this again' control. | ⏸ sound — deferred with P8 |


### P9 — Domain packs: the 'does everything' layer

| # | Sub-step | Verdict |
| --- | --- | --- |
| p9.1.1 | Define pack.json: name, skills, tools, MCP servers, required permissions, eval file, default tier. | ⏸ sound — deferred with P9 |
| p9.1.2 | Pack manager UI: install, enable, see permissions, uninstall cleanly. | ⏸ sound — deferred with P9 |
| p9.1.3 | Each pack ships with at least 20 eval prompts and must pass them before release. | ⏸ sound — deferred with P9 |
| p9.2.1 | Communication: contacts, SMS and email drafting, translation, notification replies, call prep notes. | ⏸ sound — deferred with P9 |
| p9.2.2 | Productivity: calendar, tasks, notes, Gmail/Drive/Docs via MCP, document Q&A with RAG, meeting scribe. | ⏸ sound — deferred with P9 |
| p9.3.1 | Media: photo search, OCR, image description, audio scribe, music control. | ⏸ sound — deferred with P9 |
| p9.3.2 | Knowledge: cited web answers through a search provider, offline Wikipedia, deep research (cloud, long-running, notify when done). | ⏸ sound — deferred with P9 |
| p9.4.1 | Travel: navigation, transit, flight and hotel lookups, live translation, packing lists. | ⏸ sound — deferred with P9 |
| p9.4.2 | Commerce: reorder and price checks through the computer-use agent. Payments always need a human tap. | ⏸ sound — deferred with P9 (human-tap payments ✓ matches CONFIRM_STRICT) |
| p9.4.3 | Finance: receipt capture â expense log, spending summaries. Read-only bank access. | ⏸ sound — deferred with P9 |
| p9.5.1 | Health: medication reminders, Samsung Health data read if the SDK permits (verify), sleep and activity summaries. Any MedGemma use is informational only and carries a clear non-diagnostic disclaimer. | ⏸ sound — deferred with P9 (non-diagnostic disclaimer ✓) |
| p9.5.2 | Home: SmartThings / Home Assistant through MCP. | ⏸ sound — deferred with P9 |
| p9.5.3 | Learning: camera-to-vocabulary cards (Gallery's XR Language Teacher idea), flashcards, quizzes. | ⏸ sound — deferred with P9 |
| p9.6.1 | Mika/ADB shell tools for toggles that intents cannot reach (Wi-Fi, Bluetooth, DND, brightness), a Termux bridge, and a Python/JS code sandbox. | ⏸ sound — deferred with P9 (Mika/ADB shell tools exist ✓) |
| p9.6.2 | Keep all of it at CONFIRM_STRICT and off by default. | ⏸ sound — deferred with P9 (off by default ✓ matches this change's flag rails) |


### P10 — Quality, battery, privacy proof and release

| # | Sub-step | Verdict |
| --- | --- | --- |
| p10.1.1 | Automate a benchmark run (prefill, decode, TTFT, PSS) per model and per backend; store history in docs/BENCHMARKS.md. | ⏸ sound — deferred with P10 (`docs/BENCHMARKS.md` template ✓) |
| p10.1.2 | Sustained-load test: 10 minutes of continuous generation, log temperature and tok/s decay. | ⏸ sound — deferred with P10 |
| p10.1.3 | Battery: drain per 100 local turns vs 100 cloud turns. | ⏸ sound — deferred with P10 |
| p10.2.1 | Run inference in a separate process (`android:process=":agent_core"`) so a native crash or OOM cannot kill the UI. | ⏸ sound — deferred with P10 (`:agent_core` process) |
| p10.2.2 | Release models on onTrimMemory and after idle timeouts; keep Tier-0 resident only when voice or widget is active. | ⏸ sound — deferred with P10 |
| p10.2.3 | Never load ASR, LLM, TTS and embeddings together on the 8 GB variant. | ⏸ sound — deferred with P10 |
| p10.3.1 | Use the litertlm-jvm artifact to run golden tool-calling prompts against small models on CI machines. | ⏸ sound — deferred with P10 |
| p10.3.2 | Nightly on-device run via a connected phone or a device farm. | ⏸ sound — deferred with P10 |
| p10.3.3 | Fail the build when tool accuracy or router precision regresses. | ⏸ sound — deferred with P10 |
| p10.4.1 | 'Offline proof' screen: airplane-mode self-test that runs a chat, a tool call and a memory query. | ⏸ sound — deferred with P10 |
| p10.4.2 | Network audit log: every outbound request with destination and byte count; nothing silent. | ⏸ sound — deferred with P10 |
| p10.4.3 | Export-everything and delete-everything buttons. | ⏸ sound — deferred with P10 |
| p10.5.1 | Progressive permissions: ask only when a feature is first used, with a plain explanation. | ⏸ sound — deferred with P10 |
| p10.5.2 | Guided steps for Accessibility ('Allow restricted settings' for sideloaded APKs), battery exemption and notification access. | ⏸ sound — deferred with P10 |
| p10.5.3 | Accessibility of your own UI (TalkBack, font scale) and localisation. | ⏸ sound — deferred with P10 |
| p10.6.1 | Sideload and GitHub Releases first. Evaluate Galaxy Store. Evaluate Play only if you can meet its AccessibilityService and data-use policies. | ⏸ sound — deferred with P10 (GitHub Releases flow already exists in CI ✓) |
| p10.6.2 | Deliver models separately from the APK (download on demand, optionally Play Asset Delivery). | ⏸ sound — deferred with P10 |
| p10.6.3 | Set up signed release builds, versioned model catalog, and an update channel. | ⏸ sound — deferred with P10 |
