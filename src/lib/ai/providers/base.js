/**
 * Normalised message format (Anthropic-style internally).
 * role: "user" | "assistant"
 * content: string | ContentBlock[]
 *
 * ContentBlock:
 *   { type: "text", text: string }
 *   { type: "tool_use", id, name, input }
 *   { type: "tool_result", tool_use_id, content: string | ContentBlock[] }
 */

export class AIProvider {
	/** @param {object} cfg provider-specific config from appSettings */
	constructor(cfg) {
		this.cfg = cfg;
	}

	get name() {
		throw new Error("name not implemented");
	}

	get displayName() {
		throw new Error("displayName not implemented");
	}

	/** @returns {boolean} */
	isConfigured() {
		throw new Error("isConfigured not implemented");
	}

	/**
	 * Streams a response.
	 * Yields chunks: { type: "text", text } | { type: "tool_use", id, name, input } |
	 *                { type: "tool_result_needed", id, name, input } |
	 *                { type: "done", stop_reason }
	 *
	 * @param {object[]} messages
	 * @param {object[]} tools  Anthropic-format tool definitions
	 * @param {object} options  { model, system, maxTokens }
	 * @returns {AsyncGenerator}
	 */
	// eslint-disable-next-line require-yield
	async *stream(messages, tools = [], options = {}) {
		throw new Error("stream not implemented");
	}

	/** Parse an SSE stream into raw JSON objects */
	async *_parseSSE(response) {
		const reader = response.body.getReader();
		const decoder = new TextDecoder();
		let buf = "";

		while (true) {
			const { done, value } = await reader.read();
			if (done) break;
			buf += decoder.decode(value, { stream: true });
			const lines = buf.split("\n");
			buf = lines.pop();

			for (const line of lines) {
				if (line.startsWith("data: ")) {
					const data = line.slice(6).trim();
					if (data === "[DONE]") return;
					if (!data) continue;
					try {
						yield JSON.parse(data);
					} catch {
						// skip malformed
					}
				}
			}
		}
	}

	/** Convert internal (Anthropic-style) messages to OpenAI chat format */
	_toOpenAIMessages(messages) {
		const out = [];
		for (const msg of messages) {
			if (typeof msg.content === "string") {
				out.push({ role: msg.role, content: msg.content });
				continue;
			}
			// Handle tool_use blocks (assistant) and tool_result blocks (user)
			if (msg.role === "assistant") {
				const text = msg.content.filter((b) => b.type === "text").map((b) => b.text).join("");
				const calls = msg.content.filter((b) => b.type === "tool_use");
				if (calls.length) {
					out.push({
						role: "assistant",
						content: text || null,
						tool_calls: calls.map((c) => ({
							id: c.id,
							type: "function",
							function: { name: c.name, arguments: JSON.stringify(c.input) },
						})),
					});
				} else {
					out.push({ role: "assistant", content: text });
				}
			} else if (msg.role === "user") {
				const results = msg.content.filter((b) => b.type === "tool_result");
				if (results.length) {
					for (const r of results) {
						const content = typeof r.content === "string"
							? r.content
							: r.content.map((b) => b.text ?? "").join("");
						out.push({ role: "tool", tool_call_id: r.tool_use_id, content });
					}
				} else {
					const text = msg.content.map((b) => b.text ?? "").join("");
					out.push({ role: "user", content: text });
				}
			}
		}
		return out;
	}

	/** Convert internal tools to OpenAI function format */
	_toOpenAITools(tools) {
		return tools.map((t) => ({
			type: "function",
			function: {
				name: t.name,
				description: t.description,
				parameters: t.input_schema,
			},
		}));
	}

	/** Convert internal messages to Gemini format */
	_toGeminiContents(messages) {
		const out = [];
		for (const msg of messages) {
			const role = msg.role === "assistant" ? "model" : "user";
			if (typeof msg.content === "string") {
				out.push({ role, parts: [{ text: msg.content }] });
				continue;
			}
			const parts = [];
			for (const block of msg.content) {
				if (block.type === "text") {
					parts.push({ text: block.text });
				} else if (block.type === "tool_use") {
					parts.push({ functionCall: { name: block.name, args: block.input } });
				} else if (block.type === "tool_result") {
					const content = typeof block.content === "string"
						? block.content
						: block.content.map((b) => b.text ?? "").join("");
					parts.push({ functionResponse: { name: block.name ?? "tool", response: { result: content } } });
				}
			}
			if (parts.length) out.push({ role, parts });
		}
		return out;
	}

	/** Convert internal tools to Gemini function declaration format */
	_toGeminiTools(tools) {
		if (!tools.length) return [];
		return [{
			function_declarations: tools.map((t) => ({
				name: t.name,
				description: t.description,
				parameters: t.input_schema,
			})),
		}];
	}
}
