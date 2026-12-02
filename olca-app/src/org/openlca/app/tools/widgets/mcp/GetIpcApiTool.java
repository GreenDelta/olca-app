package org.openlca.app.tools.widgets.mcp;

import org.openlca.app.tools.widgets.WidgetServer;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Describes the IPC methods with which a widget gets its data: the reference
/// in `ipc-api.md` and the methods that are available on the server, e.g.
/// without the methods that change data in read-only mode.
class GetIpcApiTool implements McpTool {

	private final WidgetServer server;

	GetIpcApiTool(WidgetServer server) {
		this.server = server;
	}

	@Override
	public String name() {
		return "get_ipc_api";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var methods = server.dispatcher().methods().stream()
			.map(m -> "- `" + m + "`")
			.toList();
		return ToolResults.text(WidgetTools.resource("ipc-api.md")
			+ "\n\n## Available methods of this server\n\n"
			+ String.join("\n", methods));
	}
}
