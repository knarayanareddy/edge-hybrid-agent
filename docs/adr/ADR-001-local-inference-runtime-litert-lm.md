# ADR-001: Local inference runtime = LiteRT-LM

- **Status:** Accepted
- **Date:** 2026-12-13
- **Deciders:** repo owner, superapp roadmap review (`docs/ROADMAP_REVIEW.md`)

## Context

The repo claims "dual-tier hybrid inference", but the local tier was deleted with the
duplicate `core/inference` tree (`di/PhaseFiveModule.kt` documents the removal). Only
`CloudInferenceEngine` is bound in `di/AgentModule.kt`. We need a local runtime for the
S23 Ultra (Snapdragon 8 Gen 2 / SM8550, 8–12 GB RAM, Android 14–16) that:

1. runs Gemma-class models on GPU (and the SM8550 NPU build where available),
2. supports multimodal input, thinking mode and native tool calls,
3. exposes a Kotlin API we can wrap behind our own seam (`InferenceEngine` /
   a future `LlmRuntime` port) so upstream API churn cannot break the orchestrator,
4. keeps tool execution under our control — `ConfirmationGate` must stay the only path
   to side effects.

## Decision

Use **LiteRT-LM** (`com.google.ai.edge.litertlm:litertlm-android`) as the local runtime,
with `automaticToolCalling = false` so tool calls are proposed by the model but executed
only by our orchestrator, exactly like the cloud path.

Model plan (per the roadmap, to be validated by on-device benchmarks):

| Device class | Models |
| --- | --- |
| 8 GB (S23 Ultra 8 GB) | Gemma 4 E2B (chat/vision/audio), FunctionGemma 270M (Tier-0), Gemma 3 1B (NPU build) |
| 12 GB | also Gemma 4 E4B for "think harder offline" |

## Consequences

- The runtime sits behind our own interface; a future llama.cpp/GGUF or MLC adapter can
  be added without touching `AgentOrchestrator`.
- GPU init failures on Android 16 / One UI are a known upstream risk (e.g. OpenDroid
  issue #57); we mitigate with per-backend attempt logging, automatic CPU fallback, and a
  pinned library version.
- Model files ship outside the APK: pinned commit hash + SHA-256 in a versioned catalog,
  downloaded on demand (roadmap P1 steps 1.3–1.4).
- Google's Gemini Nano / AICore route is rejected: the S23 Ultra is not on the supported
  device list.

## Alternatives considered

- **MediaPipe Tasks GenAI (`tasks-genai`)**: the original Phase 5 plan. Superseded —
  LiteRT-LM is Google's production runtime for Gemma with newer model support, tool
  calling, thinking mode and NPU guidance.
- **llama.cpp / GGUF (PocketPal route)**: large model ecosystem, Hexagon support; keep
  as a possible second adapter behind the same port, not the first implementation.
- **Stay cloud-only**: rejected — offline operation and privacy pinning are the point of
  the superapp roadmap.
