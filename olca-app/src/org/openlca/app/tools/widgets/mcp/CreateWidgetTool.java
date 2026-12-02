package org.openlca.app.tools.widgets.mcp;

import org.openlca.app.tools.widgets.WidgetEditor;
import org.openlca.app.tools.widgets.WidgetServer;
import org.openlca.app.tools.widgets.Widgets;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Creates a new widget from the template and opens it in openLCA.
class CreateWidgetTool implements McpTool {

	private final WidgetServer server;

	CreateWidgetTool(WidgetServer server) {
		this.server = server;
	}

	@Override
	public String name() {
		return "create_widget";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var name = call.args().string("name").orElse("New widget");
		var res = Widgets.create(name);
		if (res.isError())
			return ToolResults.error(res.error());
		var widget = res.value();
		var url = server.urlOf(widget);
		WidgetEditor.open(widget, url);
		return ToolResults.text("created widget " + widget.id()
			+ " with the files widget.json, index.html, and libs/; URL: " + url);
	}
}
