package org.openlca.app.tools.widgets.mcp;

import org.openlca.app.tools.widgets.WidgetServer;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Describes the IPC methods with which a widget gets its data: the reference
/// in `ipc-api.md` and the methods that widgets can call on the server. In
/// read-only mode, it adds a note that the agent cannot call the methods that
/// change data with `call_ipc`; widgets can always call them.
class GetIpcApiTool implements McpTool {

	private final WidgetServer server;
	private final boolean readOnly;

	GetIpcApiTool(WidgetServer server, boolean readOnly) {
		this.server = server;
		this.readOnly = readOnly;
	}

	@Override
	public String name() {
		return "get_ipc_api";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var methods = server.dispatcher(false).methods().stream()
			.map(m -> "- `" + m + "`")
			.toList();
		var text = WidgetTools.resource("ipc-api.md")
			+ "\n\n## Available methods of the widget server\n\n"
			+ String.join("\n", methods);
		if (readOnly) {
			text += "\n\nYou are in read-only mode: with `call_ipc`, you can "
				+ "only call methods that do not change data. Widgets can call "
				+ "all methods.";
		}
		return ToolResults.text(text);
	}
}
