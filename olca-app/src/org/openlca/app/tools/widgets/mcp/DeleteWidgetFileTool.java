package org.openlca.app.tools.widgets.mcp;

import java.io.IOException;
import java.nio.file.Files;

import org.openlca.app.tools.widgets.WidgetEditor;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Deletes a file of a widget; the `widget.json` file cannot be deleted.
class DeleteWidgetFileTool implements McpTool {

	private final String widgetId;

	DeleteWidgetFileTool(String widgetId) {
		this.widgetId = widgetId;
	}

	@Override
	public String name() {
		return "delete_widget_file";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var args = call.args();
		var file = WidgetTools.fileOf(widgetId, args);
		if (file.isError())
			return ToolResults.error(file.error());
		if (file.value().getFileName().toString().equals("widget.json"))
			return ToolResults.error("widget.json cannot be deleted");
		try {
			if (!Files.deleteIfExists(file.value()))
				return ToolResults.error("the file does not exist");
		} catch (IOException e) {
			return ToolResults.error("failed to delete file: " + e.getMessage());
		}
		WidgetEditor.reload(widgetId);
		return ToolResults.text("deleted " + args.string("path").orElse(""));
	}
}
