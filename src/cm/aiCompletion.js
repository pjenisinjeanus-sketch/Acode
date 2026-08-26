import { StateField, StateEffect } from "@codemirror/state";
import { Decoration, EditorView, ViewPlugin, WidgetType, keymap } from "@codemirror/view";
import appSettings from "lib/settings";

// ── State ──────────────────────────────────────────────────────────────────────

const setSuggestion = StateEffect.define();
const clearSuggestion = StateEffect.define();

const suggestionField = StateField.define({
	create: () => ({ text: "", pos: 0 }),
	update(value, tr) {
		for (const effect of tr.effects) {
			if (effect.is(setSuggestion)) return effect.value;
			if (effect.is(clearSuggestion)) return { text: "", pos: 0 };
		}
		// Clear on any doc change
		if (tr.docChanged && value.text) return { text: "", pos: 0 };
		return value;
	},
});

// ── Ghost text widget ──────────────────────────────────────────────────────────

class GhostTextWidget extends WidgetType {
	constructor(text) {
		super();
		this.text = text;
	}

	toDOM() {
		const span = document.createElement("span");
		span.className = "cm-ai-ghost";
		span.textContent = this.text;
		return span;
	}

	ignoreEvent() { return true; }
}

const ghostDecoration = StateField.define({
	create: () => Decoration.none,
	update(decos, tr) {
		const suggestion = tr.state.field(suggestionField);
		if (!suggestion.text) return Decoration.none;
		const deco = Decoration.widget({
			widget: new GhostTextWidget(suggestion.text),
			side: 1,
		}).range(suggestion.pos);
		return Decoration.set([deco]);
	},
	provide: (f) => EditorView.decorations.from(f),
});

// ── Ghost text theme ───────────────────────────────────────────────────────────

const ghostTheme = EditorView.baseTheme({
	".cm-ai-ghost": {
		color: "var(--border-color, #888)",
		opacity: "0.7",
		fontStyle: "italic",
		pointerEvents: "none",
		whiteSpace: "pre",
	},
});

// ── Async completion fetch ─────────────────────────────────────────────────────

async function fetchCompletion(prefix, suffix, signal) {
	const ai = appSettings.value.ai ?? {};
	const providerName = ai.provider ?? "anthropic";
	const provCfg = ai.providers?.[providerName] ?? {};
	const model = provCfg.model ?? "";
	const apiKey = provCfg.apiKey ?? "";

	if (!apiKey && providerName !== "openai-compatible") return "";

	// Limit context size for speed
	const prefixSlice = prefix.slice(-2000);
	const suffixSlice = suffix.slice(0, 500);

	const prompt = `Complete the following code. Output ONLY the completion text, no explanation, no markdown.\n\n<prefix>\n${prefixSlice}\n</prefix>\n<suffix>\n${suffixSlice}\n</suffix>\n\nCompletion:`;

	try {
		if (providerName === "anthropic") {
			return await fetchAnthropicCompletion(apiKey, model, prompt, signal);
		}
		if (providerName === "openai" || providerName === "openai-compatible") {
			const baseUrl = provCfg.baseUrl ?? "https://api.openai.com";
			return await fetchOpenAICompletion(apiKey, model, prompt, baseUrl, signal);
		}
		if (providerName === "gemini") {
			return await fetchGeminiCompletion(apiKey, model, prompt, signal);
		}
	} catch (e) {
		if (e.name === "AbortError") return null;
		console.warn("[AI inline]", e.message);
	}
	return "";
}

async function fetchAnthropicCompletion(apiKey, model, prompt, signal) {
	const res = await fetch("https://api.anthropic.com/v1/messages", {
		method: "POST",
		signal,
		headers: {
			"content-type": "application/json",
			"x-api-key": apiKey,
			"anthropic-version": "2023-06-01",
		},
		body: JSON.stringify({
			model: model || "claude-haiku-4-5-20251001",
			max_tokens: 150,
			temperature: 0,
			messages: [{ role: "user", content: prompt }],
		}),
	});
	if (!res.ok) return "";
	const data = await res.json();
	const text = data?.content?.[0]?.text ?? "";
	return text.split("\n")[0]; // Only first line for inline
}

async function fetchOpenAICompletion(apiKey, model, prompt, baseUrl, signal) {
	const headers = { "content-type": "application/json" };
	if (apiKey) headers["authorization"] = `Bearer ${apiKey}`;

	const res = await fetch(`${baseUrl.replace(/\/$/, "")}/v1/chat/completions`, {
		method: "POST",
		signal,
		headers,
		body: JSON.stringify({
			model: model || "gpt-4o",
			max_tokens: 150,
			temperature: 0,
			messages: [{ role: "user", content: prompt }],
		}),
	});
	if (!res.ok) return "";
	const data = await res.json();
	const text = data?.choices?.[0]?.message?.content ?? "";
	return text.split("\n")[0];
}

async function fetchGeminiCompletion(apiKey, model, prompt, signal) {
	const usedModel = model || "gemini-2.0-flash";
	const res = await fetch(
		`https://generativelanguage.googleapis.com/v1beta/models/${usedModel}:generateContent?key=${apiKey}`,
		{
			method: "POST",
			signal,
			headers: { "content-type": "application/json" },
			body: JSON.stringify({
				contents: [{ parts: [{ text: prompt }] }],
				generationConfig: { maxOutputTokens: 150, temperature: 0 },
			}),
		},
	);
	if (!res.ok) return "";
	const data = await res.json();
	const text = data?.candidates?.[0]?.content?.parts?.[0]?.text ?? "";
	return text.split("\n")[0];
}

// ── ViewPlugin: debounce & request ────────────────────────────────────────────

function makeCompletionPlugin() {
	return ViewPlugin.fromClass(
		class {
			constructor(view) {
				this.view = view;
				this._timer = null;
				this._abort = null;
			}

			update(update) {
				if (!update.docChanged && !update.selectionSet) return;

				const ai = appSettings.value.ai ?? {};
				if (!ai.inlineCompletionEnabled) {
					this._clearSuggestion();
					return;
				}

				this._schedule(ai.inlineCompletionDebounceMs ?? 600);
			}

			_schedule(ms) {
				clearTimeout(this._timer);
				this._abort?.abort();
				this._abort = null;
				this._timer = setTimeout(() => this._request(), ms);
			}

			async _request() {
				const view = this.view;
				const state = view.state;
				const cursor = state.selection.main;
				if (!cursor.empty) return; // Don't suggest when text is selected

				const pos = cursor.head;
				const doc = state.doc;
				const prefix = doc.sliceString(0, pos);
				const suffix = doc.sliceString(pos);

				this._abort = new AbortController();
				const suggestion = await fetchCompletion(prefix, suffix, this._abort.signal);

				if (suggestion === null) return; // Aborted
				if (!suggestion.trim()) {
					this._clearSuggestion();
					return;
				}

				// Only apply if cursor hasn't moved
				if (view.state.selection.main.head !== pos) return;

				view.dispatch({ effects: setSuggestion.of({ text: suggestion, pos }) });
			}

			_clearSuggestion() {
				clearTimeout(this._timer);
				this._abort?.abort();
				this._abort = null;
				this.view.dispatch({ effects: clearSuggestion.of(null) });
			}

			destroy() {
				clearTimeout(this._timer);
				this._abort?.abort();
			}
		},
	);
}

// ── Keymap ────────────────────────────────────────────────────────────────────

const completionKeymap = keymap.of([
	{
		key: "Tab",
		run(view) {
			const { text, pos } = view.state.field(suggestionField);
			if (!text) return false;

			view.dispatch({
				changes: { from: pos, insert: text },
				effects: clearSuggestion.of(null),
			});
			return true;
		},
	},
	{
		key: "Escape",
		run(view) {
			const { text } = view.state.field(suggestionField);
			if (!text) return false;
			view.dispatch({ effects: clearSuggestion.of(null) });
			return true;
		},
	},
]);

// ── Public extension ──────────────────────────────────────────────────────────

export function aiInlineCompletion() {
	return [
		suggestionField,
		ghostDecoration,
		ghostTheme,
		completionKeymap,
		makeCompletionPlugin(),
	];
}
