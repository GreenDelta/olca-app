package org.openlca.app.tools.widgets.mcp;

import org.openlca.commons.Strings;
import org.openlca.ipc.RpcDispatcher;
import org.openlca.ipc.RpcRequest;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import com.google.gson.Gson;
import com.google.gson.JsonPrimitive;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Calls an IPC method like a widget would do, e.g. so that the agent can
/// see the structure of the data before it writes code for it. The method is
/// called directly via a dispatcher of the widget server, which rejects the
/// methods that change data when the agent is in read-only mode. Large results
/// are truncated.
class CallIpcTool implements McpTool {

	private final RpcDispatcher dispatcher;
	private final Gson gson = new Gson();

	CallIpcTool(RpcDispatcher dispatcher) {
		this.dispatcher = dispatcher;
	}

	@Override
	public String name() {
		return "call_ipc";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var args = call.args();
		var method = args.string("method").orElse(null);
		if (Strings.isBlank(method))
			return ToolResults.error("no method given");
		var req = new RpcRequest();
		req.jsonrpc = "2.0";
		req.id = new JsonPrimitive(1);
		req.method = method;
		req.params = args.json("params").orElse(null);

		var resp = dispatcher.dispatch(req);
		if (resp.error != null)
			return ToolResults.error(
				"error " + resp.error.code + ": " + resp.error.message);
		var json = gson.toJson(resp.result);
		return json.length() <= WidgetTools.MAX_TEXT_SIZE
			? ToolResults.text(json)
			: ToolResults.text(json.substring(0, WidgetTools.MAX_TEXT_SIZE)
				+ "\n... (truncated, the result has " + json.length() + " characters)");
	}
}
