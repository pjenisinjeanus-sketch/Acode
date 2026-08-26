import { AIProvider } from "./base";

const GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
export const GEMINI_MODELS = [
	{ id: "gemini-2.5-pro", label: "Gemini 2.5 Pro" },
	{ id: "gemini-2.5-flash", label: "Gemini 2.5 Flash" },
	{ id: "gemini-2.0-flash", label: "Gemini 2.0 Flash" },
];

export class GeminiProvider extends AIProvider {
	get name() { return "gemini"; }
	get displayName() { return "Google Gemini"; }
	isConfigured() { return !!this.cfg?.apiKey; }

	async *stream(messages, tools = [], options = {}) {
		const { model = "gemini-2.5-pro", system, maxTokens = 8192 } = options;

		const body = {
			contents: this._toGeminiContents(messages),
			generationConfig: { maxOutputTokens: maxTokens },
		};
		if (system) {
			body.systemInstruction = { parts: [{ text: system }] };
		}
		if (tools.length) {
			body.tools = this._toGeminiTools(tools);
		}

		const url = `${GEMINI_BASE}/${model}:streamGenerateContent?alt=sse&key=${this.cfg.apiKey}`;
		const response = await fetch(url, {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify(body),
		});

		if (!response.ok) {
			const err = await response.json().catch(() => ({}));
			throw new Error(`Gemini API error ${response.status}: ${err?.error?.message ?? response.statusText}`);
		}

		for await (const event of this._parseSSE(response)) {
			const candidate = event.candidates?.[0];
			if (!candidate) continue;

			for (const part of candidate.content?.parts ?? []) {
				if (part.text) {
					yield { type: "text", text: part.text };
				} else if (part.functionCall) {
					yield {
						type: "tool_use",
						id: `gemini-${Date.now()}`,
						name: part.functionCall.name,
						input: part.functionCall.args ?? {},
					};
				}
			}

			if (candidate.finishReason) {
				yield {
					type: "done",
					stop_reason: candidate.finishReason === "STOP" ? "end_turn" : candidate.finishReason,
				};
			}
		}
	}
}
