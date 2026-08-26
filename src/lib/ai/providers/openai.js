import { AIProvider } from "./base";

export const OPENAI_MODELS = [
	{ id: "gpt-4o", label: "GPT-4o" },
	{ id: "gpt-4o-mini", label: "GPT-4o Mini" },
	{ id: "o3", label: "o3" },
	{ id: "o4-mini", label: "o4-mini" },
];

export class OpenAIProvider extends AIProvider {
	get name() { return "openai"; }
	get displayName() { return "OpenAI"; }

	get _baseUrl() {
		return (this.cfg?.baseUrl || "https://api.openai.com").replace(/\/$/, "");
	}

	isConfigured() { return !!this.cfg?.apiKey; }

	async *stream(messages, tools = [], options = {}) {
		const { model = "gpt-4o", system, maxTokens = 8192 } = options;

		const oaiMessages = [];
		if (system) oaiMessages.push({ role: "system", content: system });
		oaiMessages.push(...this._toOpenAIMessages(messages));

		const body = {
			model,
			max_tokens: maxTokens,
			stream: true,
			messages: oaiMessages,
		};
		if (tools.length) body.tools = this._toOpenAITools(tools);

		const response = await fetch(`${this._baseUrl}/v1/chat/completions`, {
			method: "POST",
			headers: {
				"Content-Type": "application/json",
				"Authorization": `Bearer ${this.cfg.apiKey}`,
			},
			body: JSON.stringify(body),
		});

		if (!response.ok) {
			const err = await response.json().catch(() => ({ error: { message: response.statusText } }));
			throw new Error(`OpenAI API error ${response.status}: ${err?.error?.message ?? response.statusText}`);
		}

		// Accumulate tool call deltas keyed by index
		const toolCalls = {}; // index -> { id, name, argsJson }

		for await (const event of this._parseSSE(response)) {
			const choice = event.choices?.[0];
			if (!choice) continue;

			const delta = choice.delta ?? {};

			if (delta.content) {
				yield { type: "text", text: delta.content };
			}

			if (delta.tool_calls) {
				for (const tc of delta.tool_calls) {
					const i = tc.index;
					if (!toolCalls[i]) {
						toolCalls[i] = { id: tc.id ?? "", name: tc.function?.name ?? "", argsJson: "" };
					}
					if (tc.id) toolCalls[i].id = tc.id;
					if (tc.function?.name) toolCalls[i].name = tc.function.name;
					if (tc.function?.arguments) toolCalls[i].argsJson += tc.function.arguments;
				}
			}

			if (choice.finish_reason) {
				// Emit accumulated tool calls
				for (const tc of Object.values(toolCalls)) {
					let input = {};
					try { input = JSON.parse(tc.argsJson); } catch { /* empty */ }
					yield { type: "tool_use", id: tc.id, name: tc.name, input };
				}
				yield { type: "done", stop_reason: choice.finish_reason === "tool_calls" ? "tool_use" : "end_turn" };
			}
		}
	}
}

/** OpenAI-compatible provider (Ollama, Groq, Together, LM Studio, etc.) */
export class OpenAICompatibleProvider extends OpenAIProvider {
	get name() { return "openai-compatible"; }
	get displayName() { return "OpenAI-Compatible"; }
	isConfigured() { return !!(this.cfg?.baseUrl); }
}
