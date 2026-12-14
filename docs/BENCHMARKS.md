# Benchmarks — Galaxy S23 Ultra baseline

Roadmap step 0.5 / P10.1: every later phase must not regress these numbers.
Fill in **on the physical device** (this file is a template; the sandbox has no phone).

Device under test:

| Field | Value |
| --- | --- |
| Model number | SM-S918B |
| RAM variant | `MemTotal` 7.4 GB (reported, not marketing capacity) → classified **EIGHT_GB** |
| SoC | SM8550 (verified via `getprop ro.soc.model`) |
| Android / One UI version | Android 17 (SDK 37) / One UI 9.0 (`ro.build.version.oneui` = 90000) |
| Free storage | 79.4 GB (`StatFs` on `filesDir`, in-app probe) |
| Build under test | local debug APK, 86 MB, arm64-v8a only (HEAD `8badcdf` + uncommitted P1 work) |

Measured 2026-12-14 on the attached device. The 7.4 GB `MemTotal` matters: classify
against ~7/11 GB, not 8/12 GB, or this device is wrongly treated as 12 GB class.

## Cloud-only baseline (before any local engine lands)

| Metric | Value | How measured |
| --- | --- | --- |
| Cold start (launcher → first frame) | | `adb shell am start -W com.edgehybrid.agent/.MainActivity` |
| Idle PSS after 30 s | | `adb shell dumpsys meminfo com.edgehybrid.agent` |
| Cloud time-to-first-token (p50) | | in-app telemetry, 10 turns |
| Cloud full-turn latency (p50) | | in-app telemetry, 10 turns |
| Battery drop over 20 chat turns | | `adb shell dumpsys battery` before/after |
| Debug APK size | | `ls -la app/build/outputs/apk/debug/` |

## Local inference (fill during P1)

| Model | Backend | TTFT (512 tok prompt) | Prefill tok/s | Decode tok/s | Peak PSS | Notes |
| --- | --- | --- | --- | --- | --- | --- |
| Gemma 3 1B (int4) | NPU/GPU/CPU | | | | | initial target ≥ 10 tok/s decode |
| Gemma 4 E2B (`gemma-4-E2B-it.litertlm`, 2.4 GB) | NPU→GPU→CPU | — | — | — | — | **LMK killed the app during load** (`signal 9`, `lmkd` reaped pid); no tokens measured. Not viable on this 8 GB-class device in the main process. |
| Qwen3-0.6B (ungated substitute, 585 MB) | GPU | — | — | — | — | Loaded and generated on-device; answer quality poor with the full 79-tool system prompt. Not a roadmap target model. |
| FunctionGemma 270M (Tier-0) | CPU | | | | | p50 < 400 ms per tool decision; repo gated for this HF account (403) |
| EmbeddingGemma 2 270M (P5) | CPU | | | | | indexing throughput; repo gated for this HF account (403) |

Gemma 3 1B and FunctionGemma files on `litert-community` returned HTTP 403 for the
available HF account (not on the authorized list), so their targets remain unmeasured.
Gemma 4 E2B was accessible but too large for the main process here — separate-process
inference (`P10.2`, `:agent_core`) is a prerequisite before retrying.

## Sustained load (P10.1)

| Metric | Target | Value |
| --- | --- | --- |
| 10 min continuous generation — decode retention | ≥ 60 % of initial | |
| Temperature / throttle notes | | |
| Battery: 100 local turns vs 100 cloud turns | record both | |

## Regression rule

CI cannot run these; they are recorded here per release. A phase ships only if it does
not regress the cloud baseline and its own local targets above.
