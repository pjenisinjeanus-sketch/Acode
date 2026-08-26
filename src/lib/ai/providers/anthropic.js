import { AIProvider } from "./base";

const ANTHROPIC_API = "https://api.anthropic.com/v1/messages";
const ANTHROPIC_VERSION = "2023-06-01";
export const ANTHROPIC_MODELS = [
	{ id: "claude-opus-5", label: "Claude Opus 5" },
	{ id: "claude-sonnet-5", label: "Claude Sonnet 5" },
	{ id: "claude-sonnet-4-6", label: "Claude Sonnet 4.6" },
	{ id: "claude-haiku-4-5", label: "Claude Haiku 4.5" },
];

export class AnthropicProvider extends AIProvider {
	get name() { return "anthropic"; }
	get displayName() { return "Anthropic (Claude)"; }
	isConfigured() { return !!this.cfg?.apiKey; }

	async *stream(messages, tools = [], options = {}) {
		const { model = "claude-opus-5", system, maxTokens = 8192 } = options;

		const body = {
			model,
			max_tokens: maxTokens,
			stream: true,
			messages,
		};
		if (system) body.system = system;
		if (tools.length) body.tools = tools;

		const response = await fetch(ANTHROPIC_API, {
			method: "POST",
			headers: {
				"Content-Type": "application/json",
				"x-api-key": this.cfg.apiKey,
				"anthropic-version": ANTHROPIC_VERSION,
			},
			body: JSON.stringify(body),
		});

		if (!response.ok) {
			const err = await response.json().catch(() => ({ error: { message: response.statusText } }));
			throw new Error(`Anthropic API error ${response.status}: ${err?.error?.message ?? response.statusText}`);
		}

		// Track in-progress tool_use blocks
		const toolBlocks = {}; // index -> { id, name, inputJson }

		for await (const event of this._parseSSE(response)) {
			const { type } = event;

			if (type === "content_block_start") {
				const { index, content_block } = event;
				if (content_block.type === "tool_use") {
					toolBlocks[index] = { id: content_block.id, name: content_block.name, inputJson: "" };
				}
			} else if (type === "content_block_delta") {
				const { index, delta } = event;
				if (delta.type === "text_delta") {
					yield { type: "text", text: delta.text };
				} else if (delta.type === "input_json_delta" && toolBlocks[index]) {
					toolBlocks[index].inputJson += delta.partial_json;
				}
			} else if (type === "content_block_stop") {
				const block = toolBlocks[event.index];
				if (block) {
					let input = {};
					try { input = JSON.parse(block.inputJson); } catch { /* empty input */ }
					yield { type: "tool_use", id: block.id, name: block.name, input };
					delete toolBlocks[event.index];
				}
			} else if (type === "message_delta") {
				if (event.delta?.stop_reason) {
					yield { type: "done", stop_reason: event.delta.stop_reason };
				}
			}
		}
	}
}
