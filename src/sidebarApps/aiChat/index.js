import "./style.scss";
import tag from "html-tag-js";
import appSettings from "lib/settings";
import { globalSession } from "lib/ai/manager";
import { ANTHROPIC_MODELS } from "lib/ai/providers/anthropic";
import { OPENAI_MODELS } from "lib/ai/providers/openai";
import { GEMINI_MODELS } from "lib/ai/providers/gemini";

const PROVIDER_MODELS = {
	anthropic: ANTHROPIC_MODELS,
	openai: OPENAI_MODELS,
	"openai-compatible": [],
	gemini: GEMINI_MODELS,
};

export default [
	"smart_toy",   // icon class from Acode's icon font
	"ai-chat",     // id
	"AI Chat",     // title
	initApp,       // init function
	true,          // prepend (show near top)
	onSelected,    // onSelected
];

let $container;

function initApp(el) {
	$container = el;
	$container.classList.add("ai-chat");

	const $toolbar = renderToolbar();
	const $messages = tag("div", { className: "ai-chat__messages" });
	const $inputArea = renderInputArea($messages);

	$container.append($toolbar, $messages, $inputArea);
	renderEmptyState($messages);
}

function onSelected() {
	// Auto-focus input when tab is selected
	const $input = $container?.querySelector(".ai-chat__input");
	if ($input) setTimeout(() => $input.focus(), 100);
}

// ─── Toolbar ──────────────────────────────────────────────────────────────────

function renderToolbar() {
	const $toolbar = tag("div", { className: "ai-chat__toolbar" });

	const $modelSelect = buildModelSelect();

	const $settingsBtn = tag("button", {
		className: "ai-chat__icon-btn icon settings",
		title: "AI Settings",
		onclick: openAISettings,
	});

	const $clearBtn = tag("button", {
		className: "ai-chat__icon-btn icon delete",
		title: "Clear conversation",
		onclick: () => {
			globalSession.clearHistory();
			const $messages = $container.querySelector(".ai-chat__messages");
			$messages.innerHTML = "";
			renderEmptyState($messages);
		},
	});

	$toolbar.append($modelSelect, $settingsBtn, $clearBtn);
	return $toolbar;
}

function buildModelSelect() {
	const aiSettings = appSettings.value.ai ?? {};
	const provider = aiSettings.provider ?? "anthropic";
	const providerCfg = aiSettings.providers?.[provider] ?? {};

	const $select = tag("select", { className: "ai-chat__model-select" });

	function populateModels(prov) {
		$select.innerHTML = "";
		const models = PROVIDER_MODELS[prov] ?? [];
		const currentModel = (appSettings.value.ai?.providers?.[prov] ?? {}).model ?? "";

		if (!models.length) {
			// For openai-compatible, show current model or placeholder
			const $opt = tag("option", { value: currentModel || "custom", textContent: currentModel || "Custom model" });
			$select.append($opt);
		} else {
			for (const m of models) {
				const $opt = tag("option", { value: m.id, textContent: m.label });
				if (m.id === currentModel) $opt.selected = true;
				$select.append($opt);
			}
		}
	}

	populateModels(provider);

	$select.addEventListener("change", () => {
		const prov = appSettings.value.ai?.provider ?? "anthropic";
		const ai = { ...(appSettings.value.ai ?? {}) };
		ai.providers = { ...(ai.providers ?? {}) };
		ai.providers[prov] = { ...(ai.providers[prov] ?? {}), model: $select.value };
		appSettings.update("ai", ai);
	});

	// Refresh model list when provider changes
	appSettings.on("update:ai", () => {
		const prov = appSettings.value.ai?.provider ?? "anthropic";
		populateModels(prov);
	});

	return $select;
}

// ─── Input area ───────────────────────────────────────────────────────────────

function renderInputArea($messages) {
	const $area = tag("div", { className: "ai-chat__input-area" });

	// Attachment strip
	let attachedContent = "";
	const $attachStrip = tag("div", { className: "ai-chat__attach-strip" });
	const $attachIcon = tag("span", { textContent: "📄 " });
	const $attachName = tag("span", { className: "ai-chat__attach-name" });
	const $attachRemove = tag("button", {
		className: "ai-chat__attach-remove",
		textContent: "✕",
		onclick: () => {
			attachedContent = "";
			$attachStrip.classList.remove("visible");
		},
	});
	$attachStrip.append($attachIcon, $attachName, $attachRemove);

	// Input row
	const $row = tag("div", { className: "ai-chat__row" });

	const $attachBtn = tag("button", {
		className: "ai-chat__icon-btn icon insert_drive_file",
		title: "Attach active file",
		onclick: async () => {
			const em = window.editorManager;
			const file = em?.activeFile;
			if (!file) {
				showToastOrAlert("No active file to attach");
				return;
			}
			attachedContent = em?.editor?.state?.doc?.toString() ?? "";
			$attachName.textContent = file.filename || file.name || "(untitled)";
			$attachStrip.classList.add("visible");
		},
	});

	const $input = tag("textarea", {
		className: "ai-chat__input",
		placeholder: "Ask anything about your code…",
		rows: 2,
	});

	// Auto-grow
	$input.addEventListener("input", () => {
		$input.style.height = "auto";
		$input.style.height = `${Math.min($input.scrollHeight, 120)}px`;
	});

	// Send on Ctrl+Enter
	$input.addEventListener("keydown", (e) => {
		if ((e.ctrlKey || e.metaKey) && e.key === "Enter") {
			e.preventDefault();
			doSend();
		}
	});

	let streaming = false;
	const $sendBtn = tag("button", {
		className: "ai-chat__send-btn icon send",
		title: "Send (Ctrl+Enter)",
		onclick: () => {
			if (streaming) {
				globalSession.abort();
			} else {
				doSend();
			}
		},
	});

	async function doSend() {
		const text = $input.value.trim();
		if (!text || streaming) return;

		$input.value = "";
		$input.style.height = "";
		const attached = attachedContent;
		attachedContent = "";
		$attachStrip.classList.remove("visible");

		// Remove empty state if present
		const $empty = $messages.querySelector(".ai-chat__empty");
		if ($empty) $empty.remove();

		// User bubble
		appendUserMessage($messages, text);

		streaming = true;
		$sendBtn.classList.add("abort");
		$sendBtn.classList.remove("icon", "send");
		$sendBtn.classList.add("icon", "stop");
		$sendBtn.title = "Stop";

		// Assistant bubble (streaming target)
		const { $bubble, $toolArea, commit } = createAssistantBubble($messages);

		try {
			for await (const chunk of globalSession.send(text, attached)) {
				switch (chunk.type) {
					case "text":
						appendText($bubble, chunk.text);
						$messages.scrollTop = $messages.scrollHeight;
						break;
					case "tool_start":
						appendToolCall($toolArea, chunk.name, chunk.input, null);
						$messages.scrollTop = $messages.scrollHeight;
						break;
					case "tool_end":
						updateToolCallResult($toolArea, chunk.name, chunk.result);
						break;
					case "error":
						appendErrorBubble($messages, chunk.message);
						$bubble.remove();
						$toolArea.remove();
						break;
					case "done":
						break;
				}
			}
		} catch (e) {
			appendErrorBubble($messages, e.message);
		} finally {
			commit();
			streaming = false;
			$sendBtn.classList.remove("abort", "stop");
			$sendBtn.classList.add("icon", "send");
			$sendBtn.title = "Send (Ctrl+Enter)";
			$messages.scrollTop = $messages.scrollHeight;
		}
	}

	$row.append($attachBtn, $input, $sendBtn);
	$area.append($attachStrip, $row);

	const hint = tag("div", {
		style: "font-size:10px;color:var(--border-color);text-align:right;margin-top:2px;",
		textContent: "Ctrl+Enter to send",
	});
	$area.append(hint);

	return $area;
}

// ─── Message rendering ────────────────────────────────────────────────────────

function renderEmptyState($messages) {
	const $empty = tag("div", { className: "ai-chat__empty" });
	const $icon = tag("div", { className: "ai-chat__empty-icon", textContent: "🤖" });
	const $text = tag("div", {
		className: "ai-chat__empty-text",
		textContent: "Ask me anything about your code. I can read files, make edits, and run commands.",
	});
	$empty.append($icon, $text);
	$messages.append($empty);
}

function appendUserMessage($messages, text) {
	const $msg = tag("div", { className: "ai-msg ai-msg--user" });
	const $bubble = tag("div", { className: "ai-msg__bubble", textContent: text });
	$msg.append($bubble);
	$messages.append($msg);
	$messages.scrollTop = $messages.scrollHeight;
}

function createAssistantBubble($messages) {
	const $toolArea = tag("div", { style: "display:flex;flex-direction:column;gap:4px;align-self:flex-start;max-width:92%;" });
	const $msg = tag("div", { className: "ai-msg ai-msg--assistant" });
	const $bubble = tag("div", { className: "ai-msg__bubble" });
	$bubble.style.minHeight = "20px";
	$msg.append($bubble);
	$messages.append($toolArea, $msg);

	let full = "";
	return {
		$bubble,
		$toolArea,
		commit: () => {
			if (!full.trim() && !$toolArea.children.length) $msg.remove();
		},
	};
}

function appendText($bubble, text) {
	// Simple text accumulation — the bubble uses pre-wrap
	$bubble.textContent = ($bubble.textContent ?? "") + text;
}

function appendToolCall($toolArea, name, input, result) {
	const id = `tc-${Date.now()}-${Math.random().toString(36).slice(2)}`;
	const $tc = tag("div", { className: "ai-tool-call", id });

	const $header = tag("div", {
		className: "ai-tool-call__header",
		onclick: () => $body.classList.toggle("expanded"),
	});

	const $spinner = result === null
		? tag("div", { className: "ai-tool-call__spinner" })
		: tag("span", { textContent: "✓", style: "color:var(--success-text-color)" });

	const $label = tag("span", { textContent: `⚙ ${name}` });
	$header.append($spinner, $label);

	const $body = tag("div", { className: "ai-tool-call__body" });
	const inputText = JSON.stringify(input, null, 2);
	const $pre = tag("pre", { textContent: inputText });
	$body.append($pre);

	if (result !== null) {
		const $res = tag("pre", { textContent: `\n─── result ───\n${result}`, style: "border-top:1px solid var(--border-color)" });
		$body.append($res);
		$body.classList.add("expanded");
	}

	$tc.append($header, $body);
	$toolArea.append($tc);
	return id;
}

function updateToolCallResult($toolArea, name, result) {
	// Find the last tool call without a result
	const $tcs = $toolArea.querySelectorAll(".ai-tool-call");
	for (let i = $tcs.length - 1; i >= 0; i--) {
		const $tc = $tcs[i];
		const $header = $tc.querySelector(".ai-tool-call__header");
		if ($header?.querySelector(".ai-tool-call__spinner")) {
			// Replace spinner with check
			const $spinner = $header.querySelector(".ai-tool-call__spinner");
			$spinner.replaceWith(tag("span", { textContent: "✓", style: "color:var(--success-text-color)" }));

			// Add result to body
			const $body = $tc.querySelector(".ai-tool-call__body");
			const $res = tag("pre", {
				textContent: `\n─── result ───\n${result}`,
				style: "border-top:1px solid var(--border-color)",
			});
			$body.append($res);
			$body.classList.add("expanded");
			return;
		}
	}
}

function appendErrorBubble($messages, message) {
	const $msg = tag("div", { className: "ai-msg ai-msg--error" });
	const $bubble = tag("div", { className: "ai-msg__bubble", textContent: `⚠ ${message}` });
	$msg.append($bubble);
	$messages.append($msg);
}

// ─── Settings shortcut ────────────────────────────────────────────────────────

async function openAISettings() {
	const { default: openAISettingsPage } = await import("settings/ai");
	openAISettingsPage();
}

function showToastOrAlert(msg) {
	if (window.toast) window.toast(msg);
	else alert(msg);
}
