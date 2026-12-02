package org.openlca.app.tools.widgets.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.openlca.app.tools.widgets.Widget;
import org.openlca.app.tools.widgets.WidgetEditor;
import org.openlca.app.tools.widgets.WidgetServer;
import org.openlca.app.tools.widgets.Widgets;
import org.openlca.commons.Res;
import org.openlca.commons.Strings;
import org.openlca.mcp.McpExtension;
import org.openlca.mcp.McpRegistry;
import org.openlca.mcp.tools.ToolArgs;
import org.openlca.mcp.tools.ToolResults;

import com.google.gson.Gson;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// The MCP tools for building widgets with a [WidgetServer]. The definitions
/// of the tools are stored in `schemas/<tool name>.json` next to the tool
/// classes.
///
/// The tools do not change the database, so they are also available when the
/// MCP server runs in read-only mode. This is also true for `call_ipc`, as it
/// then rejects the IPC methods that would change data. The widgets
/// themselves can always change data.
public class WidgetTools implements McpExtension {

	/// The maximum size of texts that are returned to the agent.
	static final int MAX_TEXT_SIZE = 200 * 1024;

	private final WidgetServer server;
	private final boolean readOnly;

	/// @param readOnly if `true`, the agent cannot call IPC methods that
	///                 change data via `call_ipc`
	public WidgetTools(WidgetServer server, boolean readOnly) {
		this.server = server;
		this.readOnly = readOnly;
	}

	@Override
	public void contribute(McpRegistry reg) {
		reg.instructions(resource("instructions.md"))
			.toolWithoutDataChanges(new ListWidgetsTool(server))
			.toolWithoutDataChanges(new CreateWidgetTool(server))
			.toolWithoutDataChanges(new ReadWidgetFileTool())
			.toolWithoutDataChanges(new WriteWidgetFileTool())
			.toolWithoutDataChanges(new EditWidgetFileTool())
			.toolWithoutDataChanges(new DeleteWidgetFileTool())
			.toolWithoutDataChanges(new AddWidgetLibraryTool())
			.toolWithoutDataChanges(new GetIpcApiTool(server, readOnly))
			.toolWithoutDataChanges(new CallIpcTool(server.dispatcher(readOnly)));
	}

	/// Returns the file of the arguments `widget_id` and `path`; see
	/// [Widgets#fileOf(String, String)].
	static Res<Path> fileOf(ToolArgs args) {
		return Widgets.fileOf(
			args.string("widget_id").orElse(null),
			args.string("path").orElse(null));
	}

	/// Saves a text file of a widget and reloads the widget in openLCA. A
	/// `widget.json` file is checked first, as an invalid file would break the
	/// widget. The result contains the size of the saved file, so that the
	/// agent can see whether its content was complete.
	static CallToolResult save(
		String widgetId, String path, Path file, String content
	) {
		if (file.getFileName().toString().equals("widget.json")) {
			var error = checkWidgetJson(widgetId, content);
			if (error != null)
				return ToolResults.error(error);
		}
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, content);
		} catch (IOException e) {
			return ToolResults.error("failed to write file: " + e.getMessage());
		}
		WidgetEditor.reload(widgetId);
		return ToolResults.text("saved " + path + " (" + content.length()
			+ " characters, " + content.lines().count() + " lines)");
	}

	/// Returns an error message if the given content is not a valid
	/// `widget.json` file of the widget with the given ID, otherwise `null`.
	private static String checkWidgetJson(String id, String content) {
		try {
			var widget = new Gson().fromJson(content, Widget.class);
			if (widget == null || !id.equals(widget.id()))
				return "invalid widget.json: the id must be the ID of the widget";
			if (Strings.isBlank(widget.name()))
				return "invalid widget.json: the widget must have a name";
			return null;
		} catch (Exception e) {
			return "invalid widget.json: " + e.getMessage();
		}
	}

	/// Returns the content of the given resource file in this package, or an
	/// empty string if it does not exist.
	static String resource(String name) {
		try (var stream = WidgetTools.class.getResourceAsStream(name)) {
			return stream != null
				? new String(stream.readAllBytes(), StandardCharsets.UTF_8)
				: "";
		} catch (IOException e) {
			return "";
		}
	}
}
