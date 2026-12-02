package org.openlca.app.tools.widgets.mcp;

import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Creates or overwrites a text file of a widget; the widget is then reloaded
/// in openLCA (see [WidgetTools#save]).
class WriteWidgetFileTool implements McpTool {

	@Override
	public String name() {
		return "write_widget_file";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var args = call.args();
		var file = WidgetTools.fileOf(args);
		if (file.isError())
			return ToolResults.error(file.error());
		// we do not use args.string, as it strips the content
		if (!(args.map().get("content") instanceof String content))
			return ToolResults.error("no content given");
		return WidgetTools.save(
			args.string("widget_id").orElse(""),
			args.string("path").orElse(""),
			file.value(),
			content);
	}
}
