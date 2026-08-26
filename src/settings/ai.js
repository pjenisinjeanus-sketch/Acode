import settingsPage from "components/settingsPage";
import appSettings from "lib/settings";
import { ANTHROPIC_MODELS } from "lib/ai/providers/anthropic";
import { OPENAI_MODELS } from "lib/ai/providers/openai";
import { GEMINI_MODELS } from "lib/ai/providers/gemini";

const PROVIDERS = [
	["anthropic", "Anthropic (Claude)"],
	["openai", "OpenAI"],
	["openai-compatible", "OpenAI-compatible"],
	["gemini", "Google Gemini"],
];

const MODEL_MAP = {
	anthropic: ANTHROPIC_MODELS.map((m) => [m.id, m.label]),
	openai: OPENAI_MODELS.map((m) => [m.id, m.label]),
	"openai-compatible": [],
	gemini: GEMINI_MODELS.map((m) => [m.id, m.label]),
};

export default function openAISettingsPage() {
	const ai = () => appSettings.value.ai ?? {};
	const prov = () => ai().provider ?? "anthropic";
	const provCfg = () => ai().providers?.[prov()] ?? {};

	function saveAI(patch) {
		const current = { ...(appSettings.value.ai ?? {}) };
		Object.assign(current, patch);
		appSettings.update("ai", current);
	}

	function saveProvider(key, value) {
		const current = { ...(appSettings.value.ai ?? {}) };
		current.providers = { ...(current.providers ?? {}) };
		current.providers[prov()] = { ...(current.providers[prov()] ?? {}), [key]: value };
		appSettings.update("ai", current);
	}

	const items = [
		// ── Provider ──────────────────────────────────────────────────────
		{
			key: "provider",
			text: "AI Provider",
			info: "Select which AI provider to use for the chat assistant and inline completions.",
			value: prov(),
			get valueText() { return PROVIDERS.find(([id]) => id === prov())?.[1] ?? prov(); },
			get select() { return PROVIDERS; },
		},
		// ── API Key ───────────────────────────────────────────────────────
		{
			key: "apiKey",
			text: "API Key",
			info: "Your API key for the selected provider. For Anthropic, get yours at console.anthropic.com. Note: Claude Pro (claude.ai) subscriptions are separate from API access.",
			get value() {
				const key = provCfg().apiKey ?? "";
				return key ? `${key.slice(0, 6)}${"•".repeat(Math.max(0, key.length - 6))}` : "(not set)";
			},
			prompt: "Enter API key",
			promptType: "text",
		},
		// ── Model ─────────────────────────────────────────────────────────
		{
			key: "model",
			text: "Model",
			info: "Model to use for chat and agentic tasks. For openai-compatible providers, type the model name directly.",
			get value() { return provCfg().model ?? ""; },
			get select() {
				const models = MODEL_MAP[prov()] ?? [];
				return models.length ? models : undefined;
			},
			get prompt() {
				return MODEL_MAP[prov()]?.length ? undefined : "Enter model name";
			},
			promptType: "text",
		},
		// ── Base URL (openai-compatible only) ─────────────────────────────
		{
			key: "baseUrl",
			text: "Base URL",
			info: "Base URL for OpenAI-compatible providers (e.g. http://localhost:11434/v1 for Ollama).",
			get value() { return prov() === "openai-compatible" ? (provCfg().baseUrl || "(not set)") : "N/A"; },
			prompt: "Enter base URL",
			promptType: "text",
		},
		// ── Max Tokens ────────────────────────────────────────────────────
		{
			key: "maxTokens",
			text: "Max output tokens",
			info: "Maximum tokens the model can generate per response. Higher values allow longer answers.",
			get value() { return ai().maxTokens ?? 8192; },
			prompt: "Enter max tokens (256–65536)",
			promptType: "number",
			promptOptions: {
				test(value) {
					const n = Number(value);
					return Number.isInteger(n) && n >= 256 && n <= 65536;
				},
			},
		},
		// ── System Prompt ─────────────────────────────────────────────────
		{
			key: "systemPrompt",
			text: "Custom system prompt",
			info: "Override the default system prompt. Leave blank to use the built-in prompt that describes Acode's tools.",
			get value() {
				const sp = ai().systemPrompt ?? "";
				return sp ? `${sp.slice(0, 40)}…` : "(default)";
			},
			prompt: "Enter custom system prompt (leave blank to reset)",
			promptType: "text",
		},
		// ── Inline Completion ─────────────────────────────────────────────
		{
			key: "inlineCompletionEnabled",
			text: "Inline code completion",
			info: "Enable AI-powered ghost-text suggestions as you type. Accept with Tab, dismiss with Escape.",
			get checkbox() { return ai().inlineCompletionEnabled !== false; },
		},
		{
			key: "inlineCompletionDebounceMs",
			text: "Completion delay (ms)",
			info: "How long to wait after you stop typing before requesting an inline suggestion.",
			get value() { return ai().inlineCompletionDebounceMs ?? 600; },
			prompt: "Enter delay in ms (200–2000)",
			promptType: "number",
			promptOptions: {
				test(value) {
					const n = Number(value);
					return Number.isInteger(n) && n >= 200 && n <= 2000;
				},
			},
		},
	];

	const page = settingsPage("AI Settings", items, callback, undefined, {
		preserveOrder: true,
		infoAsDescription: true,
		valueInTail: true,
	});

	appSettings.uiSettings["ai-settings"] = page;
	page.show();

	function callback(key, value) {
		switch (key) {
			case "provider":
				saveAI({ provider: value });
				break;
			case "apiKey": {
				// Don't save if user typed the masked version back
				if (!value || value.includes("•")) break;
				saveProvider("apiKey", value);
				break;
			}
			case "model":
				saveProvider("model", value);
				break;
			case "baseUrl":
				if (prov() === "openai-compatible") saveProvider("baseUrl", value);
				break;
			case "maxTokens":
				saveAI({ maxTokens: Number(value) });
				break;
			case "systemPrompt":
				saveAI({ systemPrompt: value });
				break;
			case "inlineCompletionEnabled":
				saveAI({ inlineCompletionEnabled: value });
				break;
			case "inlineCompletionDebounceMs":
				saveAI({ inlineCompletionDebounceMs: Number(value) });
				break;
		}
	}

	return page;
}
