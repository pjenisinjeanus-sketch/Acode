import fsOperation from "fileSystem";
import Url from "utils/Url";
import Path from "utils/Path";

/**
 * Returns the list of tool definitions and an executor function.
 * execute(name, input) -> string
 */
export function getTools() {
	const definitions = [
		{
			name: "read_file",
			description: "Read the contents of a file at the given path. Use relative paths from the workspace root.",
			input_schema: {
				type: "object",
				properties: {
					path: { type: "string", description: "File path to read (relative to workspace or absolute URI)" },
				},
				required: ["path"],
			},
		},
		{
			name: "write_file",
			description: "Write content to a file. Creates the file if it does not exist. Use this for creating new files or completely replacing file content.",
			input_schema: {
				type: "object",
				properties: {
					path: { type: "string", description: "File path to write" },
					content: { type: "string", description: "File content to write" },
				},
				required: ["path", "content"],
			},
		},
		{
			name: "patch_file",
			description: "Replace a specific string in a file with a new string. Use this for surgical edits instead of rewriting the whole file.",
			input_schema: {
				type: "object",
				properties: {
					path: { type: "string", description: "File path to edit" },
					old_string: { type: "string", description: "Exact string to find and replace" },
					new_string: { type: "string", description: "Replacement string" },
				},
				required: ["path", "old_string", "new_string"],
			},
		},
		{
			name: "list_files",
			description: "List files and directories in a given path.",
			input_schema: {
				type: "object",
				properties: {
					path: { type: "string", description: "Directory path to list" },
				},
				required: ["path"],
			},
		},
		{
			name: "search_in_files",
			description: "Search for a text string across all files in the workspace. Returns matching file paths and lines.",
			input_schema: {
				type: "object",
				properties: {
					query: { type: "string", description: "String or pattern to search for" },
					path: { type: "string", description: "Directory to search in (optional)" },
				},
				required: ["query"],
			},
		},
		{
			name: "get_open_files",
			description: "Get a list of currently open files in the editor with their paths.",
			input_schema: {
				type: "object",
				properties: {},
				required: [],
			},
		},
		{
			name: "get_active_file",
			description: "Get the content of the file currently open and active in the editor.",
			input_schema: {
				type: "object",
				properties: {},
				required: [],
			},
		},
		{
			name: "run_command",
			description: "Run a shell command in the terminal. Returns stdout and stderr. Only available when the terminal plugin is installed.",
			input_schema: {
				type: "object",
				properties: {
					command: { type: "string", description: "Shell command to execute" },
				},
				required: ["command"],
			},
		},
	];

	async function execute(name, input) {
		switch (name) {
			case "read_file": return readFile(input.path);
			case "write_file": return writeFile(input.path, input.content);
			case "patch_file": return patchFile(input.path, input.old_string, input.new_string);
			case "list_files": return listFiles(input.path);
			case "search_in_files": return searchInFiles(input.query, input.path);
			case "get_open_files": return getOpenFiles();
			case "get_active_file": return getActiveFile();
			case "run_command": return runCommand(input.command);
			default: return `Unknown tool: ${name}`;
		}
	}

	return { definitions, execute };
}

function resolveUrl(path) {
	// If already an absolute URI, use as-is
	if (/^[a-z][a-z0-9+\-.]*:\/\//i.test(path)) return path;

	// Try to find in open folders
	const folders = window.addedFolder ?? [];
	for (const folder of folders) {
		if (folder.url) return Url.join(folder.url, path);
	}

	// Fall back to DATA_STORAGE
	return Url.join(window.DATA_STORAGE ?? "", path);
}

async function readFile(path) {
	try {
		const url = resolveUrl(path);
		const content = await fsOperation(url).readFile("utf-8");
		return content || "(empty file)";
	} catch (e) {
		return `Error reading file: ${e.message}`;
	}
}

async function writeFile(path, content) {
	try {
		const url = resolveUrl(path);
		const fs = fsOperation(url);
		const exists = await fs.exists();

		if (exists) {
			await fs.writeFile(content);
		} else {
			// Create parent dirs + file
			const parentUrl = Url.join(url, "..");
			const name = Path.basename(url);
			await fsOperation(parentUrl).createFile(name, content);
		}

		// Refresh open file if this path is open
		if (window.editorManager) {
			const openFile = window.editorManager.getFile(url, "url");
			if (openFile) {
				openFile.session?.doc?.setValue(content);
			}
		}

		return `File written successfully: ${path}`;
	} catch (e) {
		return `Error writing file: ${e.message}`;
	}
}

async function patchFile(path, oldString, newString) {
	try {
		const url = resolveUrl(path);
		const content = await fsOperation(url).readFile("utf-8");
		if (!content.includes(oldString)) {
			return `Error: could not find the string to replace in ${path}`;
		}
		const updated = content.replace(oldString, newString);
		await fsOperation(url).writeFile(updated);

		if (window.editorManager) {
			const openFile = window.editorManager.getFile(url, "url");
			if (openFile) {
				openFile.session?.doc?.setValue(updated);
			}
		}
		return `File patched successfully: ${path}`;
	} catch (e) {
		return `Error patching file: ${e.message}`;
	}
}

async function listFiles(path) {
	try {
		const url = resolveUrl(path);
		const entries = await fsOperation(url).lsDir();
		if (!entries?.length) return "(empty directory)";
		return entries.map((e) => `${e.isDirectory ? "📁" : "📄"} ${e.name}`).join("\n");
	} catch (e) {
		return `Error listing files: ${e.message}`;
	}
}

async function searchInFiles(query, searchPath) {
	const results = [];
	const maxResults = 50;
	const folders = window.addedFolder ?? [];
	const searchRoots = searchPath
		? [resolveUrl(searchPath)]
		: folders.map((f) => f.url).filter(Boolean);

	if (!searchRoots.length) return "No workspace folders open.";

	const re = new RegExp(query, "gi");

	async function walkDir(url, depth = 0) {
		if (depth > 6 || results.length >= maxResults) return;
		try {
			const entries = await fsOperation(url).lsDir();
			for (const entry of entries) {
				if (results.length >= maxResults) return;
				const skip = ["node_modules", ".git", "dist", "build", ".gradle", "platforms"];
				if (skip.some((s) => entry.name === s)) continue;

				const entryUrl = Url.join(url, entry.name);
				if (entry.isDirectory) {
					await walkDir(entryUrl, depth + 1);
				} else {
					try {
						const content = await fsOperation(entryUrl).readFile("utf-8");
						const lines = content.split("\n");
						for (let i = 0; i < lines.length; i++) {
							if (re.test(lines[i])) {
								results.push(`${entry.name}:${i + 1}: ${lines[i].trim().slice(0, 120)}`);
								re.lastIndex = 0;
								if (results.length >= maxResults) return;
							}
						}
					} catch { /* skip unreadable */ }
				}
			}
		} catch { /* skip inaccessible */ }
	}

	for (const root of searchRoots) {
		await walkDir(root);
	}

	return results.length ? results.join("\n") : `No matches found for: ${query}`;
}

function getOpenFiles() {
	const em = window.editorManager;
	if (!em) return "Editor not available.";
	const files = em.files ?? [];
	if (!files.length) return "No files open.";
	return files.map((f, i) => `${i + 1}. ${f.filename || f.name || "(untitled)"} ${f.isUnsaved ? "(unsaved)" : ""}`).join("\n");
}

async function getActiveFile() {
	const em = window.editorManager;
	if (!em) return "Editor not available.";
	const file = em.activeFile;
	if (!file) return "No active file.";
	const content = em.editor?.state?.doc?.toString() ?? "";
	const name = file.filename || file.name || "(untitled)";
	return `File: ${name}\n\n${content}`;
}

async function runCommand(command) {
	if (typeof Executor === "undefined") {
		return "Terminal plugin not available. Install the Acode terminal plugin to run commands.";
	}
	try {
		const result = await Executor.execute(command, false);
		return result || "(no output)";
	} catch (e) {
		return `Command error: ${e.message}`;
	}
}
