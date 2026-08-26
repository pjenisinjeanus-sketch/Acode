import appSettings from "lib/settings";
import { AnthropicProvider } from "./providers/anthropic";
import { OpenAIProvider, OpenAICompatibleProvider } from "./providers/openai";
import { GeminiProvider } from "./providers/gemini";
import { getTools } from "./tools";

const MAX_TOOL_ITERATIONS = 20;

function createProvider(name, cfg) {
	switch (name) {
		case "anthropic": return new AnthropicProvider(cfg);
		case "openai": return new OpenAIProvider(cfg);
		case "openai-compatible": return new OpenAICompatibleProvider(cfg);
		case "gemini": return new GeminiProvider(cfg);
		default: return null;
	}
}

/**
 * Manages a single AI chat session — message history, tool execution,
 * and provider selection.
 */
export class AISession {
	constructor() {
		/** @type {object[]} messages in Anthropic format */
		this.messages = [];
		this._abortController = null;
	}

	get settings() {
		return appSettings.value.ai ?? {};
	}

	get activeProviderName() {
		return this.settings.provider ?? "anthropic";
	}

	get activeProvider() {
		const name = this.activeProviderName;
		const cfg = this.settings.providers?.[name] ?? {};
		return createProvider(name, cfg);
	}

	get model() {
		const name = this.activeProviderName;
		return this.settings.providers?.[name]?.model ?? defaultModels[name] ?? "";
	}

	get systemPrompt() {
		return this.settings.systemPrompt ?? buildDefaultSystemPrompt();
	}

	isConfigured() {
		return this.activeProvider?.isConfigured() ?? false;
	}

	abort() {
		this._abortController?.abort();
	}

	clearHistory() {
		this.messages = [];
	}

	/**
	 * Send a user message and yield response events.
	 * Yields: { type: "text", text } | { type: "tool_start", name, input } |
	 *         { type: "tool_end", name, result } | { type: "error", message } |
	 *         { type: "done" }
	 */
	async *send(userMessage, attachedContent = "") {
		const provider = this.activeProvider;
		if (!provider?.isConfigured()) {
			yield { type: "error", message: "AI provider not configured. Open Settings → AI to add your API key." };
			return;
		}

		this._abortController = new AbortController();
		const { definitions: toolDefs, execute: executeTool } = getTools();

		// Build user content
		let content = userMessage;
		if (attachedContent) content += `\n\n---\n${attachedContent}`;

		this.messages.push({ role: "user", content });

		let iterations = 0;
		while (iterations < MAX_TOOL_ITERATIONS) {
			iterations++;

			const assistantBlocks = [];
			let currentText = "";

			try {
				const stream = provider.stream(this.messages, toolDefs, {
					model: this.model,
					system: this.systemPrompt,
					maxTokens: this.settings.maxTokens ?? 8192,
				});

				for await (const chunk of stream) {
					if (this._abortController?.signal?.aborted) {
						yield { type: "done" };
						return;
					}

					if (chunk.type === "text") {
						currentText += chunk.text;
						yield { type: "text", text: chunk.text };
					} else if (chunk.type === "tool_use") {
						if (currentText) {
							assistantBlocks.push({ type: "text", text: currentText });
							currentText = "";
						}
						assistantBlocks.push({ type: "tool_use", id: chunk.id, name: chunk.name, input: chunk.input });
					} else if (chunk.type === "done") {
						if (currentText) {
							assistantBlocks.push({ type: "text", text: currentText });
						}
						if (chunk.stop_reason !== "tool_use") {
							this.messages.push({ role: "assistant", content: assistantBlocks.length ? assistantBlocks : currentText });
							yield { type: "done" };
							return;
						}
					}
				}
			} catch (e) {
				if (e.name === "AbortError") {
					yield { type: "done" };
					return;
				}
				yield { type: "error", message: e.message };
				return;
			}

			// We had tool calls — execute them
			const toolUseBlocks = assistantBlocks.filter((b) => b.type === "tool_use");
			if (!toolUseBlocks.length) {
				this.messages.push({ role: "assistant", content: assistantBlocks });
				yield { type: "done" };
				return;
			}

			this.messages.push({ role: "assistant", content: assistantBlocks });

			// Execute all tool calls in parallel
			const toolResults = await Promise.all(
				toolUseBlocks.map(async (block) => {
					yield { type: "tool_start", name: block.name, input: block.input };
					try {
						const result = await executeTool(block.name, block.input);
						yield { type: "tool_end", name: block.name, result };
						return {
							type: "tool_result",
							tool_use_id: block.id,
							name: block.name,
							content: String(result),
						};
					} catch (e) {
						yield { type: "tool_end", name: block.name, result: `Error: ${e.message}` };
						return {
							type: "tool_result",
							tool_use_id: block.id,
							name: block.name,
							content: `Error: ${e.message}`,
						};
					}
				}),
			);

			// Flatten generator yields from tool execution (can't yield inside Promise.all)
			// — results are collected separately above with side-effect yields
			this.messages.push({ role: "user", content: toolResults });
		}

		yield { type: "error", message: `Reached maximum tool iterations (${MAX_TOOL_ITERATIONS}).` };
	}
}

// Re-implement send without the generator-in-Promise.all issue:
AISession.prototype.send = async function* send(userMessage, attachedContent = "") {
	const provider = this.activeProvider;
	if (!provider?.isConfigured()) {
		yield { type: "error", message: "AI provider not configured. Open Settings → AI to add your API key." };
		return;
	}

	this._abortController = new AbortController();
	const { definitions: toolDefs, execute: executeTool } = getTools();

	let content = userMessage;
	if (attachedContent) content += `\n\n---\nActive file content:\n${attachedContent}`;

	this.messages.push({ role: "user", content });

	for (let iteration = 0; iteration < MAX_TOOL_ITERATIONS; iteration++) {
		const assistantBlocks = [];
		let currentText = "";
		let toolUseBlocks = [];

		try {
			const stream = provider.stream(this.messages, toolDefs, {
				model: this.model,
				system: this.systemPrompt,
				maxTokens: this.settings.maxTokens ?? 8192,
			});

			for await (const chunk of stream) {
				if (this._abortController?.signal?.aborted) {
					yield { type: "done" };
					return;
				}

				if (chunk.type === "text") {
					currentText += chunk.text;
					yield chunk;
				} else if (chunk.type === "tool_use") {
					if (currentText) {
						assistantBlocks.push({ type: "text", text: currentText });
						currentText = "";
					}
					toolUseBlocks = [...toolUseBlocks, chunk];
					assistantBlocks.push({ type: "tool_use", id: chunk.id, name: chunk.name, input: chunk.input });
				} else if (chunk.type === "done") {
					if (currentText) {
						assistantBlocks.push({ type: "text", text: currentText });
					}
					if (chunk.stop_reason !== "tool_use") {
						this.messages.push({ role: "assistant", content: assistantBlocks.length ? assistantBlocks : (currentText || "") });
						yield { type: "done" };
						return;
					}
				}
			}
		} catch (e) {
			if (e.name === "AbortError") { yield { type: "done" }; return; }
			yield { type: "error", message: e.message };
			return;
		}

		if (!toolUseBlocks.length) {
			this.messages.push({ role: "assistant", content: assistantBlocks });
			yield { type: "done" };
			return;
		}

		this.messages.push({ role: "assistant", content: assistantBlocks });

		// Execute tool calls sequentially (simpler on mobile)
		const toolResults = [];
		for (const block of toolUseBlocks) {
			yield { type: "tool_start", name: block.name, input: block.input };
			let result;
			try {
				result = await executeTool(block.name, block.input);
			} catch (e) {
				result = `Error: ${e.message}`;
			}
			yield { type: "tool_end", name: block.name, result };
			toolResults.push({
				type: "tool_result",
				tool_use_id: block.id,
				name: block.name,
				content: String(result),
			});
		}

		this.messages.push({ role: "user", content: toolResults });
	}

	yield { type: "error", message: `Reached maximum tool iterations (${MAX_TOOL_ITERATIONS}).` };
};

const defaultModels = {
	anthropic: "claude-opus-5",
	openai: "gpt-4o",
	"openai-compatible": "llama3",
	gemini: "gemini-2.5-pro",
};

function buildDefaultSystemPrompt() {
	const folders = (window.addedFolder ?? []).map((f) => f.url || f.name).join(", ");
	return `You are an expert AI coding assistant integrated into Acode, a code editor for Android.
You have access to tools to read and write files, search code, list directories, and run terminal commands.
${folders ? `Current workspace: ${folders}` : "No workspace folders are open."}

Be concise and direct. When editing code, always read the file first to understand context. Prefer patch_file for surgical edits.`;
}

/** Singleton session for the chat sidebar */
export const globalSession = new AISession();
