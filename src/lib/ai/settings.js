/**
 * Default AI settings that get merged into appSettings.
 */
export const AI_SETTINGS_DEFAULTS = {
	provider: "anthropic",
	maxTokens: 8192,
	systemPrompt: "",
	inlineCompletionEnabled: true,
	inlineCompletionDebounceMs: 600,
	providers: {
		anthropic: { apiKey: "", model: "claude-opus-5" },
		openai: { apiKey: "", model: "gpt-4o" },
		"openai-compatible": { apiKey: "", baseUrl: "", model: "llama3" },
		gemini: { apiKey: "", model: "gemini-2.5-pro" },
	},
};
