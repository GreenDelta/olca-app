package org.openlca.app.tools.widgets.mcp;

import java.io.IOException;
import java.nio.file.Files;

import org.openlca.app.tools.widgets.Widget;
import org.openlca.app.tools.widgets.WidgetEditor;
import org.openlca.commons.Strings;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import com.google.gson.Gson;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Creates or overwrites a text file of a widget; the widget is then reloaded
/// in openLCA. A new `widget.json` file is checked before it is written, as
/// an invalid file would break the widget.
class WriteWidgetFileTool implements McpTool {

	private final Gson gson = new Gson();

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

		var id = args.string("widget_id").orElse("");
		if (file.value().getFileName().toString().equals("widget.json")) {
			var error = checkWidgetJson(id, content);
			if (error != null)
				return ToolResults.error(error);
		}

		try {
			Files.createDirectories(file.value().getParent());
			Files.writeString(file.value(), content);
		} catch (IOException e) {
			return ToolResults.error("failed to write file: " + e.getMessage());
		}
		WidgetEditor.reload(id);
		return ToolResults.text("saved " + args.string("path").orElse(""));
	}

	/// Returns an error message if the given content is not a valid
	/// `widget.json` file of the widget with the given ID, otherwise `null`.
	private String checkWidgetJson(String id, String content) {
		try {
			var widget = gson.fromJson(content, Widget.class);
			if (widget == null || !id.equals(widget.id()))
				return "invalid widget.json: the id must be the ID of the widget";
			if (Strings.isBlank(widget.name()))
				return "invalid widget.json: the widget must have a name";
			return null;
		} catch (Exception e) {
			return "invalid widget.json: " + e.getMessage();
		}
	}
}
