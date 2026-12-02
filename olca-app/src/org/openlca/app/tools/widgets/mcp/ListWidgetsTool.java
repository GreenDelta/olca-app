package org.openlca.app.tools.widgets.mcp;

import org.openlca.app.tools.widgets.WidgetEditor;
import org.openlca.app.tools.widgets.WidgetServer;
import org.openlca.app.tools.widgets.Widgets;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Lists the widgets with their files and URLs. The widgets that are open in
/// openLCA are marked, so that the agent knows on which widget the user works.
class ListWidgetsTool implements McpTool {

	private final WidgetServer server;

	ListWidgetsTool(WidgetServer server) {
		this.server = server;
	}

	@Override
	public String name() {
		return "list_widgets";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var open = WidgetEditor.openWidgetIds();
		var array = new JsonArray();
		for (var widget : Widgets.all()) {
			var obj = new JsonObject();
			obj.addProperty("id", widget.id());
			obj.addProperty("name", widget.name());
			obj.addProperty("description", widget.description());
			obj.addProperty("url", server.urlOf(widget));
			obj.addProperty("openInOpenLCA", open.contains(widget.id()));
			var files = new JsonArray();
			Widgets.filesOf(widget.id()).forEach(files::add);
			obj.add("files", files);
			array.add(obj);
		}
		return ToolResults.json(array);
	}
}
