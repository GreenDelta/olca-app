package org.openlca.app.tools.widgets.mcp;

import java.io.IOException;
import java.nio.file.Files;

import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Returns the content of a text file of a widget.
class ReadWidgetFileTool implements McpTool {

	private final String widgetId;

	ReadWidgetFileTool(String widgetId) {
		this.widgetId = widgetId;
	}

	@Override
	public String name() {
		return "read_widget_file";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var file = WidgetTools.fileOf(widgetId, call.args());
		if (file.isError())
			return ToolResults.error(file.error());
		try {
			if (!Files.isRegularFile(file.value()))
				return ToolResults.error("the file does not exist");
			if (Files.size(file.value()) > WidgetTools.MAX_TEXT_SIZE)
				return ToolResults.error("the file is too large to be read");
			return ToolResults.text(Files.readString(file.value()));
		} catch (IOException e) {
			return ToolResults.error("failed to read file: " + e.getMessage());
		}
	}
}
