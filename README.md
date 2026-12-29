# Edge Hybrid Agent (Android)

An intelligent on-device and cloud hybrid agent architecture for Android (optimized for Snapdragon 8 Gen 2 / Samsung Galaxy S23 Ultra and modern Android devices).

> **Honesty note (2026-12):** the cloud half of the hybrid architecture is shipped and
> tested; the **local inference engine and hybrid router are not in the tree yet** and
> RAG is wired but dormant. See the status table at the top of [SPEC.md](SPEC.md) and the
> full build plan in [docs/ROADMAP_REVIEW.md](docs/ROADMAP_REVIEW.md).

## Highlights & Features

1. **Hybrid Inference (cloud shipped, local pending)**:
   - **Cloud Tier (shipped)**: High-throughput SSE streaming inference engine connecting via OpenRouter, Anthropic, or direct Gemini API, with retry/backoff, key-pool rotation and disconnect continuation.
   - **Local Tier (planned, P1)**: MediaPipe / LiteRT-LM on-device inference harness for zero-latency, offline execution — rebuild plan in [docs/ROADMAP_REVIEW.md](docs/ROADMAP_REVIEW.md).
2. **TypeSafe JEV (System 1) Intelligent Routing & Guardrails**:
   - Pre-dispatch classification: evaluates prompt complexity, semantic risk, and token budget in under 50ms.
   - Safety guardrail: blocks destructive tool actions or data loss triggers before execution.
   - Post-generation reflection: detects hallucinations, unresolved TODOs, and false positives.
3. **Autonomous Self-Correcting Learning Ledger (On-Device Room DB)**:
   - Stores learned rules and failure patterns in a persistent SQLite database (`lessons_ledger`).
   - Automatically injects known constraints into subsequent prompts so the model never repeats mistakes.
4. **Extensible Tooling Ecosystem**:
   - **SKILL.md Bundles**: Parses Antigravity / Hermetic skill manifests and registers callable tools dynamically.
   - **Model Context Protocol (MCP)**: JSON-RPC 2.0 client for connecting to remote or local MCP tool servers.
5. **Modern Android Jetpack Compose UI**:
   - Dark/Light Material 3 adaptive UI.
   - Real-time token streaming with live cursor indicators.
   - Latency, token count, and active model telemetry.
   - EncryptedSharedPreferences (AES-256 GCM) for secure on-device credential storage.

## Project Structure

```
edge-hybrid-agent/
├── app/
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── assets/
│   │   │   ├── skills/               # bundled JS skills (calculator, device_info, web_extract)
│   │   │   └── licenses/mika/        # Apache-2.0 attribution for vendored Mika code
│   │   ├── aidl/                     # IMikaShell AIDL for the embedded display helper
│   │   └── java/
│   │       ├── com/edgehybrid/agent/
│   │       │   ├── EdgeHybridApp.kt
│   │       │   ├── MainActivity.kt           # tab-based Compose shell
│   │       │   ├── agent/                    # orchestrator, cloud engine, ConfirmationGate, policy
│   │       │   ├── jev/                      # JEV client, risk classifier, safety gate, cache
│   │       │   ├── flags/                    # FeatureFlags rails (every roadmap phase, default OFF)
│   │       │   ├── data/local/               # Room (chat, lessons, notes, vectors), SecureKeyStore
│   │       │   ├── di/                       # Hilt modules (incl. Phase*Module docs of removals)
│   │       │   ├── hardware/                 # accessibility service, vision compression
│   │       │   ├── mcp/                      # MCP gateway, OAuth, catalog, registry
│   │       │   ├── tool/                     # ToolRegistry, ToolGateway, SkillLoader, MCP router
│   │       │   ├── nativeactions/            # Android intent tools + ActionConfirmation
│   │       │   ├── systemactions/            # Samsung settings/modes actions
│   │       │   ├── sandbox/                  # HeadlessWebViewSandbox (JS skills)
│   │       │   ├── memory/ rag/ learning/    # FTS memory, vector RAG (dormant), lessons ledger
│   │       │   ├── scheduled/ service/       # scheduled tasks, foreground service
│   │       │   ├── skills/ plugins/ library/ infobox/   # user skills, OpenAPI plugins, stores
│   │       │   ├── phone/                    # wireless-ADB pairing, embedded display, background tools
│   │       │   └── ui/                       # chat, settings, hub, tools, skills, mcp, memory, ...
│   │       └── com/wangzan101/mika/          # vendored Mika helper (Apache-2.0): ADB, shell, display
│   └── build.gradle.kts                      # BuildConfig keys are compiled in BY DESIGN (personal build)
├── docs/
│   ├── ROADMAP_REVIEW.md                     # superapp roadmap: verdicts + build plan
│   ├── MOBILE_SUPERAPP_ADAPTATION_BLUEPRINT.md
│   ├── adr/                                  # architecture decision records
│   ├── archive/                             # historical conversation/CoT log
│   └── BENCHMARKS.md                         # device performance baselines (fill on device)
├── dashboard/                                # local Python status dashboard
├── tools/                                    # autonomous builder, device test, MCP probes
├── .github/workflows/                        # CI: unit tests, lint, APK, emulator tests
├── SPEC.md                                   # master spec (status table = source of truth)
└── build.gradle.kts / settings.gradle.kts / gradle/
```

## Getting Started

1. Open this directory in **Android Studio Hedgehog / Ladybug** or newer.
2. Build and run on a connected Android device running **API 34+ (Android 14+)** or an emulator.
3. In the Settings tab, enter your OpenRouter or Gemini API Key and TypeSafe JEV key.
   (Build-time keys may also be pre-seeded via `secrets.properties` — see
   `secrets.properties.example`. This is a personal/sideload build; compiled-in keys are
   intentional here.)

## Docs map

| Doc | What it is |
| --- | --- |
| [SPEC.md](SPEC.md) | Master engineering spec; §6 is the authoritative runtime security model |
| [docs/ROADMAP_REVIEW.md](docs/ROADMAP_REVIEW.md) | Review of the superapp roadmap + phased build plan |
| [docs/BENCHMARKS.md](docs/BENCHMARKS.md) | Performance baseline template for the S23 Ultra |
| [docs/adr/](docs/adr/) | Architecture decision records |
| [docs/archive/CONVERSATION_HISTORY_AND_ARCHITECTURE_COT.md](docs/archive/CONVERSATION_HISTORY_AND_ARCHITECTURE_COT.md) | Historical conversation & architecture CoT log (archived) |

## Security and verification notes

- GitHub Actions are pinned by commit SHA, and workflows use least-privilege permissions with `persist-credentials: false` except the builder job, which needs its checkout token to push a review branch.
- `tools/autonomous_builder.py` accepts file output only inside the repository, refuses paths under `.git`, and pushes generated commits to an `autonomous/phase-*` branch instead of `main`. Keys are read from environment variables, or from a file only when `EDGE_BUILDER_KEYS_FILE` is set.
- `dashboard/server.py` binds only to `127.0.0.1`, rejects non-loopback `Host` headers and sends no wildcard CORS header, so other websites cannot read local status data.
- `verify_live_api.py` sends the Gemini key in the `x-goog-api-key` header instead of a URL query string.
- Local checks: `python3 -m compileall tools dashboard verify_live_api.py`, `python3 test_tool_schemas.py`, `python3 test_sessions_and_sandbox.py`, `node tools/verify_sandbox.js`. Android unit tests, lint and instrumentation tests need the Android SDK or the GitHub Actions runner and were not run in this environment.
