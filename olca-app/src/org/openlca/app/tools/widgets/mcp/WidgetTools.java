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

/// The MCP tools for building a widget with a [WidgetServer]. The tools work
/// on a single widget that the user selected when starting the MCP server: they
/// take no widget ID, so that the agent cannot list or change other widgets.
/// The definitions of the tools are stored in `schemas/<tool name>.json` next
/// to the tool classes.
///
/// The widget tools are not available when the MCP server runs in read-only
/// mode: widgets have full access to the database, and so has the code that
/// the agent writes into a widget. Thus, `call_ipc` is also registered as a
/// tool that can change data.
public class WidgetTools implements McpExtension {

	/// The maximum size of texts that are returned to the agent.
	static final int MAX_TEXT_SIZE = 200 * 1024;

	private final WidgetServer server;
	private final String widgetId;

	/// @param widgetId the ID of the widget on which the agent works
	public WidgetTools(WidgetServer server, String widgetId) {
		this.server = server;
		this.widgetId = widgetId;
	}

	@Override
	public void contribute(McpRegistry reg) {
		reg.instructions(resource("instructions.md"))
			.tool(new GetWidgetTool(widgetId))
			.tool(new ReadWidgetFileTool(widgetId))
			.toolWithoutDataChanges(new WriteWidgetFileTool(widgetId))
			.toolWithoutDataChanges(new EditWidgetFileTool(widgetId))
			.toolWithoutDataChanges(new DeleteWidgetFileTool(widgetId))
			.toolWithoutDataChanges(new AddWidgetLibraryTool(widgetId))
			.tool(new GetIpcApiTool(server))
			.tool(new CallIpcTool(server.dispatcher()));
	}

	/// Returns the file of the argument `path` in the folder of the given
	/// widget; see [Widgets#fileOf(String, String)].
	static Res<Path> fileOf(String widgetId, ToolArgs args) {
		return Widgets.fileOf(widgetId, args.string("path").orElse(null));
	}

	/// Saves a text file with the given relative path in the folder of the
	/// widget and reloads the widget in openLCA. A `widget.json` file is checked
	/// first, as an invalid file would break the widget. The result contains
	/// the size of the saved file, so that the agent can see whether its
	/// content was complete.
	static CallToolResult save(String widgetId, String path, String content) {
		var res = Widgets.fileOf(widgetId, path);
		if (res.isError())
			return ToolResults.error(res.error());
		var file = res.value();
		boolean isMeta = file.getFileName().toString().equals("widget.json");
		if (isMeta) {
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
		if (isMeta) {
			// the agent may have changed the name of the widget
			Widgets.get(widgetId).ifPresent(WidgetEditor::renamed);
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
