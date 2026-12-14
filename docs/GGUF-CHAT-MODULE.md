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

## Agent Skills GGUF and visual component checkpoint
- Separate Agent Skills · GGUF tile beside AI Chat · GGUF; shares private model/adapter files, no duplicate model.
- Deterministic bounded two-operand calculator (including decimal comma and explicit rounding for nonterminating division), /ram Android available RAM and thermal status, /ayuda. All run without neural inference, network, arbitrary code evaluation or new permissions. Other requests use isolated CPU GGUF on ARM64. Eight JVM tests added, pending CI.
- Original Agent Skills uses LiteRT ToolProvider, native tool-calling, constrained decoding and sessions. GGUF does not yet implement these; do not expose original tools, arbitrary code, MCP or device mutations as supported.
- Shared Gallery MessageSender, MessageBodyText (Markdown), MessageBubbleShape, theme colors, empty-state typography and SendButton now reused. Plus menu includes adapter selection, new chat and agent help. Full visual parity, voice, attachments, streaming and contextual chat remain unverified/not implemented for GGUF.
- Latest source checkpoint 7d9ae666ccb07ddce3be8585617c3b8a99413c5e; CI started on isolated branch, not a released APK.

## Native AI Chat / Agent Skills entry
- GQwen Intelligence appears as a local model entry inside the original AI Chat and Agent Skills model lists (including sectioned selection), with the Gallery navigation transition. Other models, their downloads, registry and LiteRT executors remain untouched.
- Home duplicate cards are suppressed when the corresponding original task is visible; fallback cards remain for missing tasks. GQwen uses the same isolated service, private file paths, optional adapter and existing Gallery message components. No model or adapter is copied by navigation.
- This is a separate GGUF route, not a full implementation of the LiteRT chat runtime. Streaming, contextual/persistent conversations, voice, attachments, GPU/NPU and full native tool calling remain pending. Build and device validation of this change are pending.
- Previous physical observations: four calculator checks (integer, natural language, decimal, rounded division), RAM, help and neural fallback passed on RedMagic; 210–211 MB app cache after two machine-production trials; neither 384-token trial completed, and LoRA benefit is unproven.
