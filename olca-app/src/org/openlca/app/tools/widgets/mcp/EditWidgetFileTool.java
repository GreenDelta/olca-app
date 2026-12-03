package org.openlca.app.tools.widgets.mcp;

import java.io.IOException;
import java.nio.file.Files;

import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Replaces a text in a file of a widget. The text must occur exactly once in
/// the file, so that the agent changes the intended part. With this, an agent
/// does not need to write the complete file for a small change, which is
/// faster and avoids that large files are truncated by the output limit of
/// the agent.
class EditWidgetFileTool implements McpTool {

	private final String widgetId;

	EditWidgetFileTool(String widgetId) {
		this.widgetId = widgetId;
	}

	@Override
	public String name() {
		return "edit_widget_file";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var args = call.args();
		var file = WidgetTools.fileOf(widgetId, args);
		if (file.isError())
			return ToolResults.error(file.error());
		// we do not use args.string, as it strips the texts
		if (!(args.map().get("old_text") instanceof String oldText)
			|| oldText.isEmpty())
			return ToolResults.error("no old_text given");
		if (!(args.map().get("new_text") instanceof String newText))
			return ToolResults.error("no new_text given");

		String content;
		try {
			if (!Files.isRegularFile(file.value()))
				return ToolResults.error("the file does not exist");
			if (Files.size(file.value()) > WidgetTools.MAX_TEXT_SIZE)
				return ToolResults.error("the file is too large to be edited");
			content = Files.readString(file.value());
		} catch (IOException e) {
			return ToolResults.error("failed to read file: " + e.getMessage());
		}

		int count = countOf(content, oldText);
		if (count != 1)
			return ToolResults.error(count == 0
				? "old_text was not found in the file"
				: "old_text occurs " + count + " times in the file; add more "
					+ "surrounding text so that it is unique");
		return WidgetTools.save(
			widgetId,
			args.string("path").orElse(""),
			file.value(),
			content.replace(oldText, newText));
	}

	private static int countOf(String text, String part) {
		int count = 0;
		int idx = text.indexOf(part);
		while (idx >= 0) {
			count++;
			idx = text.indexOf(part, idx + part.length());
		}
		return count;
	}
}
