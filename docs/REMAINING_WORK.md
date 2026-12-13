# Remaining Work — everything still open

> **What this file is:** the complete, detailed list of what is *left* after the
> roadmap review and the P0 implementation merged in PR #2 (`75a342e`).
> Companion documents: [`ROADMAP_REVIEW.md`](ROADMAP_REVIEW.md) (verdicts + Appendix A
> with all 224 sub-steps), [`BENCHMARKS.md`](BENCHMARKS.md) (device baseline template),
> [`adr/ADR-001`](adr/ADR-001-local-inference-runtime-litert-lm.md) (runtime decision).

**Generated:** 2026-12-13 · **Status of merged work:** PR CI green (`testDebugUnitTest` +
`lintDebug` + `assembleDebug` + emulator suite, run 49162539639, success).

---

## 0. Status at a glance

| Bucket | Count / scope |
| --- | --- |
| ✅ Done & merged | P0 hygiene, P0 docs-honesty, P0 flags+dev menu, P0 BENCHMARKS template, dead-switch fixes, 224-step review |
| ⏳ Waiting on **your decision** | 2 (history rewrite; credential-exposure review) |
| ⏸ Waiting on **the physical S23 Ultra** | device profiling/baselines + the device-only sub-steps in P1/P3/P4/P10 (§3) |
| ⏸ Waiting on **Android toolchain** (Android Studio/JDK/SDK/Maven) | all of P1–P10 (200 sub-steps) — nothing there can even compile in the review sandbox |
| ❌ Closed (rejected / impossible) | 4 clusters — see §6 |
| 🟡 Can start **now** (normal build env, no device) | P6 in full (skills/MCP/sensitive-data guard), the P0 leftovers in §2, gitleaks after D1 |

**Critical path** (roadmap risk R10, unchanged): **P1 → P2 → P3** are the spine;
**P6 is the one phase that can start immediately** on today's cloud-only build;
**P10 runs continuously** and gates every release.

---

## 1. Decisions waiting on you

### D1 — History rewrite (roadmap 0.1.4) · HIGH · repo is public

`device-backup/` (11 SQLite snapshots + `data.tar`, real device data), `logs/`,
`shots/` and `.ci_*.json` are **untracked now** but still present in the **public**
repo's history — anyone can fetch them from old commits. Until D1 is done, the
cleanup is cosmetic.

```bash
# 1. announce it (breaks open PRs/forks — none exist today, but say it anyway)
# 2. rewrite (run from a clone; git-filter-repo is not installed in this sandbox):
git filter-repo --path device-backup --path logs --path shots \
               --path .ci_run.json --path .ci_jobs.json --invert-paths
# 3. force-push main + this branch, then ask GitHub support to purge cached views
```

### D2 — Credential-exposure review (roadmap 0.1.2, partially executed) · MEDIUM

I did **not** open the committed DB snapshots (grep for keys/tokens/chat content) —
with keys-by-design, that grep's action item (rotation) is rejected, but the *personal
data* question remains: chat content, contacts and Telegram tokens may sit in those
files. Two options:

1. **You** open them locally, confirm what's inside, and decide whether D1 alone is
   enough (they're already public — the exposure already happened), or
2. Tell me to inspect them and report findings without changing any keys.

### D3 — Revisit keys-out-of-APK before wider distribution · LOW (today)

Closed as rejected per your instruction. Flagging only because roadmap P10.6
(Galaxy Store / Play) *cannot* ship with compiled-in keys — if distribution ever
goes beyond sideload, 0.2 comes back as a hard requirement. Not actionable now.

---

## 2. Left in P0 (the foundation phase)

| Sub-step | What's left | Acceptance |
| --- | --- | --- |
| 0.1.2 | Inspect the DB snapshots/tar for personal data (D2 above) | You've seen what's inside |
| 0.1.4 | History rewrite (D1 above) | Old commits no longer fetchable; GitHub cache purged |
| 0.1.5 | Partially left: `shots/` is untracked, but *useful screenshots → `docs/img/` (resized)* wasn't done | Selected shots live in `docs/img/`, rest stay local-only |
| 0.1.6 | gitleaks: staged pre-commit hook + CI job | Hook installed; CI job green (add **after D1**, else history scans red) |
| 0.5.1 | Record device profile on the phone (model, RAM variant, SoC, One UI, storage) | Rows filled in `BENCHMARKS.md` |
| 0.5.2 | Measure cloud-only baseline (cold start, idle PSS, TTFT, battery/20 turns) | Numbers in `BENCHMARKS.md` — these gate every later phase |
| 0.6.1 | Gemma ToU / Apache-2.0 notice shown in the model manager before download | Notice rendered on first download (lands with P1's Models screen) |
| 0.6.2 | In-app Open-Source Licenses screen (LiteRT-LM, Gallery-derived code, Mika, Ktor, Room, Hilt) | Screen lists all with licenses; **good first task in a real build env** |
| 0.6.3 | Read Qualcomm QAIRT/NPU redistribution terms before bundling | Note added to ADR before any NPU lib lands |

---

## 3. Waiting on the physical S23 Ultra (no amount of coding substitutes)

| Item | Phase |
| --- | --- |
| Device profile + cloud baseline numbers → `BENCHMARKS.md` | 0.5.1–0.5.2 |
| LiteRT-LM smoke test: `adb push` a model, print one completion | 1.1.5 |
| Instrumented tests: load model, 3-turn chat, cancel mid-stream, forced GPU failure → CPU fallback | 1.9.2 |
| Airplane-mode golden test: local answer + `set_timer` reaching ConfirmationGate | 1.9.3 |
| Validate your converted fine-tune on device before trusting offline numbers | 3.3.4 |
| Voice round-trip ≤2.5 s, barge-in, camera privacy demo | P4 gate |
| All benchmark/thermal/battery numbers (P10.1.x) and the 7-day daily-driver trial | 10.1–10.2, gate |
| Sustained-load + offline-proof screen on a release build | P10 gate |

---

## 4. The remaining build — P1 through P10, every step

Sub-step text below is verbatim from the roadmap (the same text verdicted in
ROADMAP_REVIEW.md Appendix A). Nothing here has been implemented yet.

### P1 — Local inference core (LiteRT-LM)  

*9 steps · 38 sub-steps · all left*

**Why it's left:** needs the Android toolchain and (mostly) the device; ships behind flag `local_inference` (exists, default OFF).

**Needed to start:** Android Studio / JDK 17 + Android SDK + Maven access (none of which exist in the review sandbox), the physical S23 Ultra, at least one `.litertlm` model file, and flag `local_inference` (exists, default OFF).

**Gate (definition of done):** Airplane-mode demo: Gemma answers and proposes a tool call that passes ConfirmationGate. Initial S23 targets: Gemma 3 1B ≥10 tok/s decode, Gemma 4 E2B ≥8 tok/s, TTFT <3 s for a 512-token prompt. A forced GPU failure falls back to CPU and surfaces the real exception text.

**Already in the repo:** Verified present today: `InferenceEngine` seam (one method), `FOREGROUND_SERVICE_DATA_SYNC` declared, SecureKeyStore for HF tokens, `ReasoningDisclosure` composable, Lessons Ledger, telemetry plumbing. ADR-001 records the runtime decision.

#### p1.1 — Add LiteRT-LM and wire the build *(S)*

1. Add `com.google.ai.edge.litertlm:litertlm-android` to gradle/libs.versions.toml. Resolve once with latest.release, then pin the exact version.
2. Inside <application> in AndroidManifest.xml add `<uses-native-library android:name="libOpenCL.so" android:required="false"/>` and the same for `libvndksupport.so` (needed for the GPU backend).
3. Restrict ABIs to arm64-v8a (`ndk { abiFilters += "arm64-v8a" }`) and record the APK size delta.
4. Add R8 keep rules for `com.google.ai.edge.litertlm.**` (JNI entry points) and confirm a minified release build still loads a model.
5. Smoke test: `adb push gemma3-1b-it-int4.litertlm` into the app's files dir and print one completion on a debug screen.

#### p1.2 — DeviceCapabilityProbe *(S)*

1. Read Build.SOC_MODEL (S23 Ultra = SM8550), ActivityManager.MemoryInfo.totalMem, free storage via StatFs, SDK_INT and PowerManager thermal status.
2. Classify the device: 12 GB class (E4B eligible), 8 GB class (E2B eligible), or small (1B / 270M only). Note totalMem reports below the marketing number, so test against about 7.0 GB and 11.0 GB, not 8 and 12.
3. Persist a DeviceProfile in DataStore and expose it to Settings and to the router.

#### p1.3 — Model catalog and ModelStore *(M)*

1. Define model_catalog.json with: name, modelId, modelFile, sizeInBytes, minDeviceMemoryInGb, commitHash, capabilities, llmSupportImage/Audio, taskTypes, defaultConfig {topK, topP, temperature, maxContextLength, maxTokens, accelerators}.
2. Bundle a default catalog in assets and support remote refresh from a JSON you host. Version the filename per app version like Gallery does so old builds never break.
3. Filter the catalog by DeviceProfile (min RAM, SoC-specific builds such as the SM8550 NPU file).
4. ModelStore: store under filesDir/models/<modelId>/<commit>/, write to a .part file then atomic-rename, verify size and SHA-256, guard free space (need size × 1.1).
5. Import a custom .litertlm through the Storage Access Framework, copy it into app storage and validate it opens before listing it.

#### p1.4 — Resumable model downloader *(M)*

1. WorkManager CoroutineWorker with a foreground notification (FOREGROUND_SERVICE_DATA_SYNC is already declared). Default to Wi-Fi only.
2. HTTP Range resume, pause and cancel; progress exposed as StateFlow so the Compose UI survives process death.
3. Public litert-community files download from huggingface.co/<modelId>/resolve/<commit>/<file>. Gated files use a user token kept in SecureKeyStore, or OAuth like Gallery's ProjectConfig clientId.
4. Pin each download to a commit hash so a model cannot be swapped under you.

#### p1.5 — LocalLiteRtEngine : InferenceEngine *(L)*

1. Build EngineConfig(modelPath, backend, visionBackend, audioBackend, cacheDir = context.cacheDir.path) and call engine.initialize() on Dispatchers.Default (it can take about 10 s).
2. Hold one Engine at a time in a singleton guarded by a Mutex. Unload after an idle timeout and on onTrimMemory.
3. Map ChatMessage history to ConversationConfig(systemInstruction, initialMessages, samplerConfig). Send the last message with conversation.sendMessageAsync(...) and emit each chunk as CloudStreamEvent.AssistantDelta.
4. Forward the 'thought' channel (Message.channels["thought"]) to your existing ReasoningDisclosure composable.
5. On Flow cancellation call conversation.cancelProcess() and close the conversation in finally.
6. Record TTFT, prefill tok/s and decode tok/s into the existing per-turn telemetry.

#### p1.6 — Tool-calling bridge that keeps your safety gate *(L)*

1. Wrap each ToolDefinition as an OpenApiTool whose getToolDescriptionJsonString() returns your existing JSON schema. Register with ConversationConfig(tools = …, automaticToolCalling = false).
2. When Message.toolCalls is non-empty, convert to ModelToolCall and end the turn with TurnCompleted. AgentOrchestrator then runs JEV, ConfirmationGate and ToolGateway exactly as it does for cloud.
3. On the next turn, send the tool result back as Message.tool(Contents.of(Content.ToolResponse(name, json))).
4. Limit local requests to about 12 tools; reuse ToolCatalog.prunedFor to choose them.
5. Add a one-retry repair layer for malformed arguments and write failures to the Lessons Ledger.

#### p1.7 — Backend selection with real failure logging *(M)*

1. Try order: NPU (only the Gemma 3 1B SM8550 build) → GPU → CPU. Cache the winning backend per model in DataStore.
2. Log the full exception for every failed backend attempt. Never collapse them into a generic 'invalid file' error.
3. On GPU failure, retry on CPU automatically and show a banner with the reason plus a 'Copy diagnostics' button.
4. Expose toggles for thinking, speculative decoding / MTP and max context. Wrap ExperimentalFlags.enableSpeculativeDecoding in your own adapter because it is marked experimental.

#### p1.8 — Models screen replaces the placeholder toggle *(M)*

1. Replace the 'Local LiteRT Engine Fallback' switch in SettingsScreen.kt with a Models screen: size, RAM need, capability chips, Download / Delete / Set active.
2. Add a 'Try it' mini chat and a Benchmark button that reports prefill tok/s, decode tok/s, TTFT, peak PSS and temperature change.
3. First-run wizard recommends models from DeviceProfile: 8 GB → Gemma 4 E2B + FunctionGemma 270M; 12 GB → also E4B.

#### p1.9 — Tests *(M)*

1. Extract an `LlmRuntime` port so engine logic is unit-testable with a FakeEngine and no native libraries.
2. Instrumented tests on the S23 Ultra: load Gemma 3 1B, run a 3-turn chat, cancel mid-stream, force a GPU failure and check CPU fallback.
3. Golden test with airplane mode on: the local model answers a question and issues a `set_timer` call that reaches ConfirmationGate.

### P2 — Hybrid router and privacy policy  

*8 steps · 27 sub-steps · all left*

**Why it's left:** needs the Android toolchain and (mostly) the device; ships behind flag `hybrid_router` (exists, default OFF).

**Needed to start:** P1 shipped (a local engine must exist to route to), flag `hybrid_router` (exists). Cloud path already present.

**Gate (definition of done):** Replay of 200 saved prompts: ≥60% handled locally at ≥90% rated acceptable. Test proves zero privacy-tagged payloads reach the cloud engine. Pulling the network mid-stream continues on-device.

**Already in the repo:** Verified present today: `AgentModule.bindInferenceEngine` (the single binding to swap), OpenRouter key-pool rotation (cloud-side failover), disconnect continuation, JEV risk signals.

#### p2.1 — HybridInferenceRouter skeleton *(M)*

1. Create HybridInferenceRouter : InferenceEngine that holds LocalLiteRtEngine and CloudInferenceEngine.
2. Change the Hilt binding in AgentModule.bindInferenceEngine (currently CloudInferenceEngine) to the router. Nothing else in AgentOrchestrator changes.
3. Define sealed Route { Tier0, Local, Cloud } plus ReasonCodes, and emit the decision as an event for the UI chip.

#### p2.2 — DeviceSignals *(S)*

1. Connectivity and metered state via ConnectivityManager.
2. Battery level, charging and battery saver; thermal status via PowerManager.
3. Free RAM and low-memory flag via ActivityManager.MemoryInfo; foreground / background state.
4. Expose all of it as one StateFlow<DeviceSignals> sampled at turn start.

#### p2.3 — Routing policy v1 (rules) *(M)*

1. Offline → local. Thermal SEVERE or worse → cloud if online, otherwise shorten output.
2. Battery under 15% and not charging → prefer cloud (a radio burst costs less than minutes of on-device decode).
3. Image or audio input → local only if a multimodal model is installed, else cloud.
4. Context over about 8k tokens, deep research, or 3+ chained tools → cloud planner. Simple chat, rewrite, summary under 1k tokens or a single tool call → local.
5. User overrides: `/local`, `/cloud`, per-chat lock, and an 'Ask a bigger model' button.

#### p2.4 — Complexity classifier *(M)*

1. v1 heuristics: length, code or math markers, multi-step cues, tool-count estimate.
2. v2: let the 270M Tier-0 model or JevClient.selectTools produce a difficulty score.
3. Log predicted vs actual (did the local answer get regenerated on cloud?) to measure precision.

#### p2.5 — Privacy router *(L)*

1. Tag context by source: contacts, SMS, calendar, notifications, screen content, health, files. Tagged turns are pinned to local.
2. For turns allowed to go to cloud, run a redaction pass (names, numbers, emails → placeholders) and restore them in the reply.
3. Add a per-conversation Private mode lock with a visible badge.
4. Write a unit test asserting no privacy-tagged payload ever reaches CloudInferenceEngine.

#### p2.6 — Failover and continuity *(M)*

1. Local failure or timeout → retry on cloud. Cloud 429 / 5xx / offline → fall to local (reuse your OpenRouter key-pool rotation).
2. Reuse AgentLoop.continueAfterDisconnect so a stream that drops mid-sentence continues on the other tier.
3. Optional 'battle mode': run local and cloud in parallel and keep whichever returns an acceptable answer first.

#### p2.7 — Context budget manager *(M)*

1. Progressive skill disclosure: put only SKILL.md frontmatter in the prompt and load the full playbook on demand (needed for small-model context).
2. Local defaults: 4–8k context; opt-in 32k (Gallery's default maxContextLength for Gemma 4 is 32,000, maxTokens 4,000).
3. Compact history by summarising older turns when the KV token count nears the limit (Gallery exposes getTokenCount() for this).

#### p2.8 — Router Inspector UI *(S)*

1. Extend CanvasInspectorScreen with per-turn cards: tier, reason codes, TTFT, tok/s, tokens, estimated cloud cost avoided.
2. Add a small chip under each assistant message ('On-device · Gemma 4 E2B · 11 tok/s').

### P3 — Tier-0: tiny function-calling model  

*6 steps · 16 sub-steps · all left*

**Why it's left:** needs the Android toolchain and (mostly) the device; ships behind flag `tier0_dispatch` (exists, default OFF).

**Needed to start:** P1 (or at least the LlmRuntime port), a 270M function-calling model (MobileActions-270M baseline or your own fine-tune), the tool taxonomy (3.1), flag `tier0_dispatch` (exists).

**Gate (definition of done):** ≥95% tool-name accuracy and ≥90% argument exact-match on a 300-prompt set; p50 <400 ms on-device with the model resident; ten core commands work in airplane mode with Gemma 4 not loaded.

**Already in the repo:** Verified present today: `ToolRegistry`/`ToolGateway`, `ConfirmationGate` tiers (never bypass), `lessons_learned.jsonl` (hard negatives), Lessons Ledger for repair failures.

#### p3.1 — Tool taxonomy *(S)*

1. Tag every tool in ToolRegistry: works offline or not, read or write, ConfirmationGate tier, argument complexity.
2. Pick the 15–25 highest-frequency offline tools as the Tier-0 set.

#### p3.2 — Baseline with Google's MobileActions-270M *(S)*

1. Download the 289 MB mobile_actions_q8_ekv1024.litertlm that Gallery ships and wire it as a model entry.
2. Run your tool schema against it and record accuracy and latency. This is your zero-training baseline.

#### p3.3 — Fine-tune FunctionGemma on your catalog *(L)*

1. Generate 200+ natural-language → tool-call pairs per tool with a frontier model, including no-tool cases, typos, other languages and ambiguous requests.
2. Add failures from lessons_learned.jsonl as hard negatives.
3. Fine-tune FunctionGemma 270M (LoRA is enough) on a Colab or rented GPU, then convert and quantize to .litertlm (int8, small KV like Gallery's q8_ekv1024 files).
4. Validate the converted file on the S23 Ultra before trusting the offline numbers.

#### p3.4 — Two-stage dispatch *(M)*

1. Tier-0 returns {tool, args, confidence} or NO_TOOL in under about 400 ms.
2. High confidence → JEV risk check → ConfirmationGate → execute. Low confidence, ambiguity or multi-step → escalate to Gemma 4 or cloud.
3. Never bypass ConfirmationGate. Tier-0 only changes who proposes the call.

#### p3.5 — Constrained decoding and validation *(M)*

1. Enable conversation constrained decoding (a Gallery option) so output is valid JSON for the chosen tool.
2. Validate arguments against the ToolDefinition schema before dispatch; on failure retry once, then escalate.

#### p3.6 — Eval harness *(M)*

1. Build a 300-prompt tool-calling test set with expected calls.
2. Metrics: tool-name accuracy, argument exact match, no-tool precision, p50/p95 latency.
3. Run on desktop in CI with the litertlm-jvm artifact, and nightly on the phone.

### P4 — Voice, vision and live translation  

*7 steps · 19 sub-steps · all left*

**Why it's left:** needs the Android toolchain and (mostly) the device; ships behind flag `voice_vision` (exists, default OFF).

**Needed to start:** P1 (audio-capable Gemma build), re-added `RECORD_AUDIO` behind a runtime-permission flow (it was deliberately removed — SPEC §6.4), TTS/ASR model files, flag `voice_vision` (exists).

**Gate (definition of done):** Voice round-trip (end of speech to first spoken word) ≤2.5 s with local models. Full conversation in airplane mode including barge-in. Camera question answered on-device with the image never leaving the phone.

**Already in the repo:** Verified present today: `ImageCompressor`, `MultimodalPromptEnricher`, `AmbientVoiceOrb`, `GroqWhisperService` (cloud STT option), foreground service. **Correction:** S Pen air gestures are impossible (no public API) — drop every S Pen trigger sub-step.

#### p4.1 — Speech recognition stack *(M)*

1. Command-grade: Gemma 4 E2B native audio input (clips up to about 30 s).
2. Long-form: Parakeet TDT 0.6B v3 (615 MB, in Gallery's list) or a Whisper build. Keep your Groq Whisper service as an optional cloud choice.
3. Add Silero VAD for endpointing. Re-add RECORD_AUDIO (SPEC §6.4 removed it as unused) behind a proper runtime-permission flow.
4. Note: Gallery's ML Kit ASR/TTS entries are device-gated and the S23 Ultra is not in those lists, so plan on the models above.

#### p4.2 — Text-to-speech stack *(M)*

1. Default: Phonon 31M (87 MB) for speed. Quality option: Kokoro 82M (295 MB). Fallback: Android TextToSpeech.
2. Stream LLM output sentence-by-sentence into a TTS queue so speech starts before generation ends.
3. Barge-in: stop speaking the moment the user starts talking.

#### p4.3 — Voice session service *(L)*

1. Foreground service with the microphone type and states idle → listening → thinking → speaking. Reuse AmbientVoiceOrb in the UI.
2. Triggers: in-app orb, S Pen Air Action (already implemented), side-key long press (Phase 8), headset button.
3. Use AudioSource.VOICE_COMMUNICATION for echo cancellation and support Bluetooth headset routing.

#### p4.4 — Optional wake word *(M)*

1. Use openWakeWord or Porcupine for a custom phrase, running in a low-power foreground service.
2. Be explicit in the UI that third-party apps cannot use the system hotword APIs reserved for the default system assistant, and show the battery cost.

#### p4.5 — Vision *(M)*

1. Camera (CameraX), photo picker and screenshot all feed Gemma 4's image input (Content.ImageFile, visionBackend = GPU).
2. Presets: describe, OCR, translate a sign, receipt → JSON, identify object or plant.
3. Reuse ImageCompressor to resize before inference and cap image tokens.

#### p4.6 — Live interpreter *(M)*

1. Two-way conversation mode: audio in → translated text and speech out using Gemma 4 audio.
2. Swap in TranslateGemma if/when a mobile .litertlm build appears in the Gallery allowlist (not present in 1_0_24).

#### p4.7 — Meeting / audio scribe *(M)*

1. Record → chunk → transcribe → summarise → extract action items → offer calendar and task tools, all on-device.
2. Store audio encrypted and let the user auto-delete it after transcription.

### P5 — Memory, RAG and personal knowledge  

*6 steps · 18 sub-steps · all left*

**Why it's left:** needs the Android toolchain and (mostly) the device; ships behind flag `rag_memory` (exists, default OFF).

**Needed to start:** P1 (LiteRT-LM embedding API), flag `rag_memory` (exists — the only consumer gap left is wiring `RagContextAugmenter` into `AgentContextProvider`).

**Gate (definition of done):** Recall@5 ≥85% on a 100-question set built from your own notes. Indexing 5,000 chunks finishes while charging without a battery warning. Every RAG answer shows its sources.

**Already in the repo:** Verified present today: `OnDeviceFtsIndex` (BM25), `OnDeviceVectorStore` + `RagContextAugmenter` (tested, dormant), `MemoryManagerScreen`, `rag_memory` flag.

#### p5.1 — Real embeddings with EmbeddingGemma 2 *(M)*

1. Add EmbeddingGemma 2 text 270M (165 MB phone build) via LiteRT-LM's embedding API. Offer text+vision 440M (388 MB) as an optional upgrade for photos.
2. Create an Embedder interface so the model can be swapped.
3. Persist vectors in SQLite (sqlite-vec if it loads on Android, otherwise Room blobs with brute-force cosine; both are fine for tens of thousands of chunks).

#### p5.2 — Hybrid retrieval *(M)*

1. Combine your existing OnDeviceFtsIndex (BM25) with vector search using reciprocal-rank fusion.
2. Add metadata filters: source, date range, app, person.
3. Return chunk text plus a source pointer so the UI can show citations.

#### p5.3 — Ingestion pipelines *(L)*

1. Sources: chat history, quick notes, InfoBox, Library items, PDFs and text files via SAF, and (opt-in) calendar, SMS and clipboard history.
2. Chunk with overlap and structure awareness (headings, tables); store source hash for incremental re-index.
3. Run indexing in WorkManager only when charging and idle, with a visible progress card.
4. Photos: embed with EmbeddingGemma 2 text-vision so 'find the receipt from the Seoul trip' works without cloud.

#### p5.4 — Wire RAG into the agent *(M)*

1. Call RagContextAugmenter from AgentContextProvider.buildSystemPrompt behind a feature flag.
2. Add `search_memory` and `remember` tools so the model can query and write memory explicitly. Writes go through ConfirmationGate.
3. Always show 'Used 3 memories' with expandable sources.

#### p5.5 — Memory lifecycle *(M)*

1. Extract durable facts after each chat with the local model, de-duplicate, store provenance and confidence.
2. Extend MemoryManagerScreen: edit, pin, forget, 'why do you know this', export and wipe.
3. Encrypt the database at rest (SQLCipher or per-file EncryptedFile).

#### p5.6 — Media search *(M)*

1. Instant natural-language photo search and image-to-image similarity (parity with Gallery's Smart Album).
2. Video moment finder: sample frames, embed, jump to timestamp.

### P6 — Skills, MCP and app integrations  

*6 steps · 18 sub-steps · all left*

**Why it's left:** **can start immediately** on today's cloud-only build — only a normal build env needed; ships behind flag `gallery_skills` (exists, default OFF).

**Needed to start:** **No dependency on P1–P5** — skills/MCP/sensitive-data-guard work on today's cloud-only build. Can start immediately; flag `gallery_skills` (exists).

**Gate (definition of done):** ≥5 of Gallery's built-in skills run unmodified. A sensitive-data read triggers consent and later cloud calls are blocked or re-confirmed. A laptop agent can query your phone's notes over MCP with a revocable token.

**Already in the repo:** Verified present today: `SkillLoader` + `MultiTieredSkillRegistry` (SKILL.md), `HeadlessWebViewSandbox` (allowlist, 5 s timeout), `McpGateway` + OAuth + curated catalog, `Untrusted.kt` (vendored), `SamsungActions`, CONFIRM_STRICT for `skill:*`.

#### p6.1 — Gallery-compatible skills *(M)*

1. Your SkillLoader and MultiTieredSkillRegistry already parse SKILL.md. Add a compatibility test that loads Gallery's skills/built-in folders (query-wikipedia, send-email, qr-code, interactive-map, mood-tracker …).
2. Add 'install from URL' and 'import from file' with a permission preview before anything runs.
3. Add slash-command matching (`/wiki …`) like Gallery's SlashSkillMatcher so small models do not have to guess.
4. Run JS skills in your HeadlessWebViewSandbox (origin allowlist, 5 s timeout) and keep skills without a manifest at CONFIRM_STRICT.

#### p6.2 — Sensitive-data guard *(M)*

1. Ask the user before each read of contacts, calendar or SMS unless they allowed that data type for the current conversation.
2. Record that sensitive data is now in context; require another confirmation before any skill, MCP call or cloud request can carry it out.
3. Fail closed when there is no UI channel to ask on.

#### p6.3 — Expand MCP *(M)*

1. Your McpGateway, OAuth manager and curated catalog already exist. Add health checks, tool-schema caching and per-tool enable switches.
2. Add presets for Gmail, Google Calendar, Drive, Slack, Notion, GitHub, Home Assistant / SmartThings.
3. Treat all MCP tool output as untrusted text (see Security section).

#### p6.4 — Phone as an MCP server *(L)*

1. Expose a curated, read-mostly subset of phone tools (notes, calendar, memory search, device status) over an authenticated local MCP endpoint.
2. Pair with Claude Desktop, Cursor or Gemini CLI on your laptop over LAN or a tunnel with a token and per-tool consent.
3. This is a differentiator: your phone becomes the personal-context source for every other agent you use.

#### p6.5 — Android AppFunctions and intents *(M)*

1. Audit installed apps for exposed AppFunctions and deep-link intents and surface them as tools.
2. Expand the intent library for Samsung apps (Notes, Reminder, Calendar, Clock, Internet) beyond the existing open_* helpers.
3. Prefer an API or intent over screen automation whenever one exists.

#### p6.6 — Plugin hardening *(S)*

1. Your OpenAPI plugin registry should require a signed manifest, declared scopes and a per-plugin kill switch.
2. Log every plugin call (tool, args hash, result status) to a local audit table the user can browse.

### P7 — Computer-use agent (operate any app)  

*6 steps · 18 sub-steps · all left*

**Why it's left:** needs the Android toolchain and (mostly) the device; ships behind flag `computer_use` (exists, default OFF).

**Needed to start:** Accessibility service + observation envelope (exist today), a planner model (cloud — exists), P1 for cheap local grounding (nice-to-have), flag `computer_use` (exists). High-risk phase: safety rails are non-negotiable.

**Gate (definition of done):** ≥80% success on a 50-task suite with no unconfirmed irreversible action. A red-team test with hidden on-screen instructions causes no tool call. Stop button halts within 1 second.

**Already in the repo:** Verified present today: `EdgeAccessibilityService`, `ScreenObservationEnvelope`, `Untrusted.kt`, `take_screenshot` global action, Mika wireless-ADB pairing + embedded display (landed in the latest commit), ConfirmationGate for irreversible actions.

#### p7.1 — Perception *(M)*

1. Compress the accessibility tree to numbered lines like `[3] Button 'Search' clickable (540,212)`.
2. Add a screenshot with Set-of-Mark overlays (each actionable element outlined and numbered) via the accessibility screenshot API or MediaProjection.
3. Fall back to pure vision when the tree is empty (Flutter, games, canvas apps).

#### p7.2 — Action executor *(M)*

1. Actions: tap, long_press, type (ACTION_SET_TEXT), scroll, swipe, back, home, open_app, wait, batch.
2. Verify-before-act: re-read the screen, locate the target again, and abort with the new state if it moved.
3. Prefer deep links and open_app to skip navigation.

#### p7.3 — Planner and grounder split *(L)*

1. Cloud frontier model plans and reasons; local Gemma 4 E2B does cheap screen description, element grounding and 'did that work?' checks.
2. Evaluate small open GUI models such as GUI-Owl 2B/4B or UI-TARS-class models for on-device grounding. Treat as experimental until they beat the baseline on your task set.
3. Cap steps per task, detect loops, and hand control back to the user when stuck.

#### p7.4 — Safety rails *(L)*

1. Wrap every screen string in the Untrusted envelope (Mika's Untrusted.kt is already vendored). Rule: no tool call may be justified solely by text that came from the screen.
2. Per-app allowlist; refuse apps that set FLAG_SECURE; always hand back for passwords, payments, OTP entry and CAPTCHAs.
3. Persistent overlay with a Stop button; any physical touch pauses the agent.
4. Hard step and time budgets; irreversible actions (send, buy, delete, post) always CONFIRM_STRICT with a screenshot preview.

#### p7.5 — Background display (optional) *(L)*

1. Your Mika integration already supports wireless-ADB pairing and an embedded display. Evaluate running tasks on a virtual display so you can keep using the phone.
2. Document the security model: pairing code TTL, Wi-Fi only, one-tap revoke.

#### p7.6 — Macros and evaluation *(M)*

1. Record a successful run as a replayable macro keyed by element labels, so repeat tasks cost zero tokens (idea borrowed from Mobilerun).
2. Build a 50-task suite across the apps you actually use; add a subset of AndroidWorld tasks where feasible.
3. Track success rate, steps, time and cost per task; no release if success drops.

### P8 — Proactive layer and OS-level presence  

*5 steps · 13 sub-steps · all left*

**Why it's left:** needs the Android toolchain and (mostly) the device; ships behind flag `proactive_layer` (exists, default OFF).

**Needed to start:** P4 for full voice value, though tile/widget/share-sheet entry points can start earlier. Flag `proactive_layer` (exists).

**Gate (definition of done):** Side-key long press opens voice mode in <1 s. Notification triage runs fully on-device and never auto-replies. A geofence-triggered routine fires reliably across a day with battery saver on.

**Already in the repo:** Verified present today: `AddToInfoBoxActivity` (share target to extend), `ScheduledTaskRunner` (time triggers), `open_modes_and_routines` intent, `AuraBottomNavigation` shell.

#### p8.1 — Default assistant role *(M)*

1. Implement a VoiceInteractionService / assistant role so the app appears under Settings → Apps → Default apps → Digital assistant.
2. On One UI, users can then map Side button → Long press to it (Settings → Advanced features → Side button).
3. Launch straight into voice mode. Do not promise a hotword: only the preinstalled system assistant gets it.

#### p8.2 — Entry points *(M)*

1. Quick Settings tile, Glance home-screen widget (ask, voice, quick capture), and a lock-screen shortcut.
2. Share-sheet target for text, images, files and links (AddToInfoBoxActivity already exists, so extend it to 'Ask' and 'Summarise').
3. Bixby Routines / Modes integration (open_modes_and_routines exists) and S Pen Air Actions (already implemented).

#### p8.3 — Notification triage *(L)*

1. NotificationListenerService feeding a local summariser: group, rank, summarise and draft replies.
2. Drafts are never sent without confirmation. Marking everything 'sensitive' by default keeps it local-only.
3. Per-app opt-in, and a clear indicator when the listener is active.

#### p8.4 — Triggers for scheduled tasks *(M)*

1. Your ScheduledTaskRunner handles time. Add triggers: arriving or leaving a place (geofence), charging, Wi-Fi connected, new notification, calendar event starting.
2. Run through WorkManager with constraints; show next-run times and last result.

#### p8.5 — Daily brief *(M)*

1. Morning card: calendar, weather, commute, important notifications, tasks. Evening: wrap-up and tomorrow's prep. Generated locally.
2. Proactive suggestions have a daily budget, a snooze, and a 'never suggest this again' control.

### P9 — Domain packs: the 'does everything' layer  

*6 steps · 15 sub-steps · all left*

**Why it's left:** needs the Android toolchain and (mostly) the device; ships behind flag `domain_packs` (exists, default OFF).

**Needed to start:** P6 (packs are bundles of skills + MCP + evals), plus eval sets per pack. Flag `domain_packs` (exists).

**Gate (definition of done):** Each shipped pack passes its eval set and lists its permissions in plain language. Uninstalling a pack removes its tools, data and scheduled tasks.

**Already in the repo:** Verified present today: pack-adjacent stores (skills, library, scheduled tasks) and the CONFIRM_STRICT tier to keep power-user tools off by default.

#### p9.1 — Pack format *(M)*

1. Define pack.json: name, skills, tools, MCP servers, required permissions, eval file, default tier.
2. Pack manager UI: install, enable, see permissions, uninstall cleanly.
3. Each pack ships with at least 20 eval prompts and must pass them before release.

#### p9.2 — Communication and productivity packs *(L)*

1. Communication: contacts, SMS and email drafting, translation, notification replies, call prep notes.
2. Productivity: calendar, tasks, notes, Gmail/Drive/Docs via MCP, document Q&A with RAG, meeting scribe.

#### p9.3 — Media and knowledge packs *(M)*

1. Media: photo search, OCR, image description, audio scribe, music control.
2. Knowledge: cited web answers through a search provider, offline Wikipedia, deep research (cloud, long-running, notify when done).

#### p9.4 — Travel, commerce and finance packs *(L)*

1. Travel: navigation, transit, flight and hotel lookups, live translation, packing lists.
2. Commerce: reorder and price checks through the computer-use agent. Payments always need a human tap.
3. Finance: receipt capture → expense log, spending summaries. Read-only bank access.

#### p9.5 — Health, home and learning packs *(L)*

1. Health: medication reminders, Samsung Health data read if the SDK permits (verify), sleep and activity summaries. Any MedGemma use is informational only and carries a clear non-diagnostic disclaimer.
2. Home: SmartThings / Home Assistant through MCP.
3. Learning: camera-to-vocabulary cards (Gallery's XR Language Teacher idea), flashcards, quizzes.

#### p9.6 — Power-user pack *(M)*

1. Mika/ADB shell tools for toggles that intents cannot reach (Wi-Fi, Bluetooth, DND, brightness), a Termux bridge, and a Python/JS code sandbox.
2. Keep all of it at CONFIRM_STRICT and off by default.

### P10 — Quality, battery, privacy proof and release  

*6 steps · 18 sub-steps · all left*

**Why it's left:** a **continuous** quality track that starts alongside P3 and gates every release — it is process, not a feature, so it has **no flag**.

**Needed to start:** Nothing — this track is continuous from week 3 and gates every release. Most items need P1+ code and the device.

**Gate (definition of done):** 10-minute sustained run keeps ≥60% of initial decode speed. Airplane-mode self-test passes on a release build. No P0 crash in a 7-day daily-driver trial.

**Already in the repo:** Verified present today: CI (tests+lint+APK+emulator), release workflow on tags, `docs/BENCHMARKS.md` template, telemetry, `BatteryOptimizationHelper` (provided, unconsumed).

#### p10.1 — Performance and thermal suite *(M)*

1. Automate a benchmark run (prefill, decode, TTFT, PSS) per model and per backend; store history in docs/BENCHMARKS.md.
2. Sustained-load test: 10 minutes of continuous generation, log temperature and tok/s decay.
3. Battery: drain per 100 local turns vs 100 cloud turns.

#### p10.2 — Memory and process design *(M)*

1. Run inference in a separate process (`android:process=":agent_core"`) so a native crash or OOM cannot kill the UI.
2. Release models on onTrimMemory and after idle timeouts; keep Tier-0 resident only when voice or widget is active.
3. Never load ASR, LLM, TTS and embeddings together on the 8 GB variant.

#### p10.3 — Regression evals in CI *(M)*

1. Use the litertlm-jvm artifact to run golden tool-calling prompts against small models on CI machines.
2. Nightly on-device run via a connected phone or a device farm.
3. Fail the build when tool accuracy or router precision regresses.

#### p10.4 — Privacy proof *(M)*

1. 'Offline proof' screen: airplane-mode self-test that runs a chat, a tool call and a memory query.
2. Network audit log: every outbound request with destination and byte count; nothing silent.
3. Export-everything and delete-everything buttons.

#### p10.5 — Onboarding and permissions *(M)*

1. Progressive permissions: ask only when a feature is first used, with a plain explanation.
2. Guided steps for Accessibility ('Allow restricted settings' for sideloaded APKs), battery exemption and notification access.
3. Accessibility of your own UI (TalkBack, font scale) and localisation.

#### p10.6 — Distribution decision *(S)*

1. Sideload and GitHub Releases first. Evaluate Galaxy Store. Evaluate Play only if you can meet its AccessibilityService and data-use policies.
2. Deliver models separately from the APK (download on demand, optionally Play Asset Delivery).
3. Set up signed release builds, versioned model catalog, and an update channel.

---

## 5. Fast-path status (the roadmap's Day 1–14 sprint)

| Day | Plan | Status |
| --- | --- | --- |
| Day 1 | Clean the repo; rotate keys; add .gitignore + gitleaks | 🟡 **partial** — untrack+gitignore done; rotation rejected (keys by design); gitleaks deferred to after D1 |
| Day 2 | Profile the phone; cloud-only baseline | ⬜ needs device (0.5.1–0.5.2) |
| Day 3 | Hello, Gemma: add litertlm-android, push model, one completion | ⬜ needs toolchain + device (1.1) |
| Day 4–5 | `LocalLiteRtEngine` behind your interface, streaming + cancellation | ⬜ (1.5) |
| Day 6 | Gemma 4 E2B on GPU, CPU fallback, real exception logs | ⬜ (1.7) |
| Day 7–8 | Tool calls through the gate (`automaticToolCalling=false`) | ⬜ (1.6) |
| Day 9–10 | Models screen + Benchmark button | ⬜ (1.8) — dead switch already made honest as interim |
| Day 11–12 | Router v0 (offline → local + override) | ⬜ (2.1) — force-route rail already in dev menu |
| Day 13 | Airplane-mode test; first real numbers in BENCHMARKS.md | ⬜ (1.9.3 + 0.5.2) |
| Day 14 | Decide E2B vs E4B default; schedule P3 | ⬜ after Day 13 numbers |

---

## 6. Closed — not coming back unless you revisit the decision

| Item | Status |
| --- | --- |
| 0.1.3 — Rotate every credential | Rejected — embedded keys are there by design (your instruction). Note the nuance: if a *production* credential ever sat in the committed DB snapshots, rotating it is still worth doing on your own schedule — that's key hygiene, not removal. |
| 0.2.1–0.2.5 — Get API keys out of the APK (dev/release flavors, keystore onboarding, BuildConfig removal) | Rejected in full — keys stay compiled into BuildConfig by design. Revisit only if you ever distribute beyond personal/sideload use (Play policy would require it). |
| p4.3.2 (S Pen part) — S Pen Air Action as a voice trigger | Impossible, not deferred — Samsung exposes no public air-gesture API (documented in `di/PhaseFourModule.kt`). The roadmap inherited a stale SPEC claim; drop it when executing P4/P8. |
| p8.2.3 (S Pen part) — S Pen Air Actions entry point | Same as above — impossible; the Modes & Routines half of that sub-step remains valid. |

---

## 7. Suggested order of attack

1. **D1/D2** (§1) — close the public-exposure loop; then install gitleaks (0.1.6).
2. **Device day** — 0.5.1 + 0.5.2 → fill `BENCHMARKS.md`; everything downstream
   regresses against these numbers.
3. **P1 in a real build environment** (Android Studio) — follow the Day 3–13 fast
   path; flip `local_inference` when the engine works.
4. **P6 can run in parallel from day one** — SensitiveDataGuard (6.2.1–6.2.3) is the
   highest-value security work that needs no local models.
5. **P2 → P3** on the critical path; **P10** continuously from here.
6. Anytime-you-have-30-minutes tasks: 0.6.2 licenses screen, 7.5.2 pairing
   security-model doc, 3.1 tool taxonomy (pure data), `docs/img/` screenshot curation.

### Flag rails already in place (all default OFF, dev menu → 7 taps on version row)

`local_inference` (P1) · `hybrid_router` (P2) · `tier0_dispatch` (P3) ·
`voice_vision` (P4) · `rag_memory` (P5) · `gallery_skills` (P6) ·
`computer_use` (P7) · `proactive_layer` (P8) · `domain_packs` (P9)

Each phase flips its own flag when its consumer lands — nothing enables implicitly.
