# Waffil Provider and Image-Generation Research Audit

Audit date: 2026-11-29
Target baseline: main at 3711c84e8b60ce2f2c1b4257095d146f6f54b009

## Current Waffil baseline

- One Gemini transport currently handles both chat and image generation.
- Settings persist one Gemini API key and two model identifiers.
- API credentials are encrypted with AES-GCM using Android Keystore.
- AppContainer constructs Gemini directly; no provider registry or failover layer exists.
- Android manifest requests INTERNET only, disables backup and cleartext traffic.
- Existing Android CI workflow runs assembleDebug and testDebugUnitTest, but a successful run for the merged main commit has not yet been independently confirmed.

## Chat-provider project review

### oriveo/oriveo
- Public multi-provider BYOK client; README documents 15 native providers and compatible OpenAI/Anthropic/Gemini endpoints.
- Repository license: AGPL-3.0-or-later.
- Useful as an architecture/reference source for provider contracts, per-provider capabilities and credential separation.
- Do not copy source into Waffil unless the project explicitly accepts AGPL obligations; this audit uses it as a reference only.
- Project states users supply keys they own; it does not supply free third-party credentials.

### Minis233/miniichat
- Native Kotlin + Jetpack Compose, OpenAI-compatible endpoint client.
- Repository license reported as MIT.
- Useful reference for a smaller Kotlin provider-preset approach; inspect exact license and implementation files before copying any code.
- Does not provide API credentials or free hosted inference.

### Comfy-Org/ComfyUI
- Modular image-generation backend and workflow engine.
- Repository license: GPL-3.0.
- Not an Android library and not a hosted free API. It requires a compatible machine/server with model weights, or a paid hosted deployment.
- Treat as a separate image backend reached over HTTPS; do not bundle the Python runtime or large model weights in the Android APK.

### Civitai Developer Platform (strong candidate for a later hosted adapter)

- Official developer documentation describes an Orchestration API for image, audio, video and text workflows, including an anime-focused Anima image-generation ecosystem.
- The documented Anima endpoint uses a user Bearer token, supports prompt/negative prompt, dimensions, steps and LoRAs, and estimates a 1024×1024 image at roughly 9.6 Buzz under its example settings. This is paid/credit-metered, not a free unlimited endpoint.
- The same platform documents OpenAI-compatible chat completions, including image output modalities. Use its documented OAuth Authorization Code + PKCE flow for a mobile app rather than shipping a static personal token.
- The API may return moderation-blocked jobs. No assumption is made that every model or adult-content category is permitted; verify the current terms and moderation rules before enabling any content mode.
- Candidate status: technically promising for a combined hosted chat/image adapter; pending full terms, OAuth scope, pricing, and content-policy review.

## ComfyUI API and security

- Official `comfy-api-proxy` exposes the Comfy API v2 in front of self-hosted ComfyUI.
- Proxy defaults to loopback; if exposed beyond loopback, configure its bearer token or an authenticating reverse proxy.
- Comfy Cloud and Comfy API deployment require paid access according to the current official documentation. Self-hosting avoids the hosted API subscription but requires GPU/server resources and operating costs.
- Never expose an unauthenticated ComfyUI port to the public internet.

## Anime model candidates (license must be tracked per model)

- CagliostroLab/Animagine XL 4.0: its model card specifies the original CreativeML Open RAIL++-M license (not merely a generic OpenRAIL label); it states private use, modification and distribution are permitted subject to its use restrictions and notice requirements.
- 6chan/Pony-Diffusion-V6-XL: Hugging Face lists fair-ai-public-license-1.0-sd (FAIPL-1.0-SD); this is not interchangeable with OpenRAIL. Read the full license and model card before use.
- Model weights, training data, custom nodes and workflow files have independent terms. A permissive license on a workflow does not grant rights to its model weights or custom nodes.
- Prefer model sources with a clear upstream owner, explicit license file, model card, and checksum. Do not download arbitrary weight files from mirrors.

## API/auth contract findings

- Gemini currently placed its API key in the URL query string. The provider adapter now sends the key through the documented x-goog-api-key header, reducing exposure in URL logs.
- OpenAI-compatible APIs commonly use `Authorization: Bearer <user-owned-key>`; base URL, model id and provider capabilities must be explicit configuration, not inferred from a key.
- Comfy self-hosted proxy can use `Authorization: Bearer <configured-token>`.
- A public repository containing a key or endpoint does not establish permission to use it. No leaked or third-party credentials are included.

## Proposed Waffil architecture

1. `ChatProvider` and `ImageGenerationProvider` contracts, independent of any vendor.
2. `ProviderRegistry` keyed by stable provider IDs; each provider declares supported capabilities.
3. Provider-specific adapters (Gemini first; OpenAI-compatible chat adapter next; Comfy API image adapter only when a reachable authorized endpoint is configured).
4. Credential vault: provider ID + credential ID metadata; secret bytes remain in Android Keystore-backed encrypted storage.
5. Key rotation policy only across keys explicitly added by the user or authorized for this app:
   - invalid credential: quarantine that key;
   - rate limit: cooldown using Retry-After where available;
   - transient server/network error: bounded retry/backoff;
   - content-policy refusal, account restriction, quota/billing failure: do not use rotation to evade the provider's rules or billing controls.
6. No silent retries that can duplicate paid image-generation jobs; use idempotency support when the provider offers it.

## Not approved for integration yet

- No external custom-node pack is approved as a dependency yet. ComfyUI's own security policy describes custom nodes as arbitrary Python code trusted like other installed software; every node must receive an individual code and license review before use.
- No model weights are bundled or redistributed in this phase.
- No provider is represented as permitting explicit adult content unless its current official policy expressly allows the requested category. Provider/model policies and applicable law remain controlling.
