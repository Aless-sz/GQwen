# AI Chat · GGUF — experimental candidate
Base: gqwen-android a3e71ab2103d1dc79f838c722954e851d1b8a7f0. Separate branch gqwen-android-gguf-chat; main and existing application branches preserved.

## Implemented in source
- Separate Home card in LLM category; Gallery originals remain available.
- Model card for exact laboratory Gemma E4B Q4_K_M, 4.98 GB, download/verify or select local document.
- Separate LoRA v0.3 card, 34.9 MB, explicit private import via Android document picker (Drive if available); same installer and private directory as Settings pilot. No public adapter URL or credentials.
- Real byte progress, percentage, cancel, SHA-256 verified installer; no duplicate deliberate installation, no automatic download.
- Start chat, visible per-session messages, CPU response, cancel, RSS/tokens/end-to-end time. + LoRA shortcut returns to model selection. No LoRA mode and reuse of installed adapter.
- Existing isolated service, resource gates and hash verification retained.

## Limits and validation
Candidate only; not compiled or device-tested at this checkpoint. UI uses Gallery Material theme but is not verified visual parity. Existing inference is single-turn: visible transcript is not model context and not persisted. No streaming, multimodal, GPU, adaptive reasoning, or hybrid Colab implementation claimed. External model selection is temporary; private installed files reused. LoRA selection does not prove application until tested. Download cancellation on background retained. No release, no signing changes, no model weights or private Drive identifiers in GitHub.

## Next test gate
Existing free Linux public CI (no weights); check Kotlin compile, unit/instrumentation results, APK signature. Physical ARM64: install without deleting data; test home navigation, exact base and adapter reuse, both progress/cancel paths, bad file rejection, offline hello and programming, no-LoRA and LoRA, memory peak/temperature, stop/back and original Gallery regression. No merge until verification.
