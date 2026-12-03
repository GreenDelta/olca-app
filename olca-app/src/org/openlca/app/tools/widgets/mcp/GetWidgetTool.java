package org.openlca.app.tools.widgets.mcp;

import org.openlca.app.tools.widgets.WidgetEditor;
import org.openlca.app.tools.widgets.Widgets;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Returns the widget on which the agent works, with its files and whether it
/// is open in openLCA.
class GetWidgetTool implements McpTool {

	private final String widgetId;

	GetWidgetTool(String widgetId) {
		this.widgetId = widgetId;
	}

	@Override
	public String name() {
		return "get_widget";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var widget = Widgets.get(widgetId).orElse(null);
		if (widget == null)
			return ToolResults.error("the widget does not exist anymore");
		var obj = new JsonObject();
		obj.addProperty("id", widget.id());
		obj.addProperty("name", widget.name());
		obj.addProperty("description", widget.description());
		obj.addProperty("openInOpenLCA",
			WidgetEditor.openWidgetIds().contains(widget.id()));
		var files = new JsonArray();
		Widgets.filesOf(widget.id()).forEach(files::add);
		obj.add("files", files);
		return ToolResults.json(obj);
	}
}
