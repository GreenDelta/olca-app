package org.openlca.app.tools.widgets.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.openlca.app.tools.widgets.WidgetServer;
import org.openlca.app.tools.widgets.Widgets;
import org.openlca.commons.Res;
import org.openlca.mcp.McpExtension;
import org.openlca.mcp.McpRegistry;
import org.openlca.mcp.tools.ToolArgs;

/// The MCP tools for building widgets. They are only registered when the MCP
/// server runs together with a [WidgetServer]. The definitions of the tools
/// are stored in `schemas/<tool name>.json` next to the tool classes.
///
/// The tools do not change the database, so they are also available when the
/// server runs in read-only mode. This is also true for `call_ipc`, as the IPC
/// server then rejects the methods that would change data.
public class WidgetTools implements McpExtension {

	/// The maximum size of texts that are returned to the agent.
	static final int MAX_TEXT_SIZE = 200 * 1024;

	private final WidgetServer server;

	public WidgetTools(WidgetServer server) {
		this.server = server;
	}

	@Override
	public void contribute(McpRegistry reg) {
		reg.instructions(resource("instructions.md"))
			.toolWithoutDataChanges(new ListWidgetsTool(server))
			.toolWithoutDataChanges(new CreateWidgetTool(server))
			.toolWithoutDataChanges(new ReadWidgetFileTool())
			.toolWithoutDataChanges(new WriteWidgetFileTool())
			.toolWithoutDataChanges(new DeleteWidgetFileTool())
			.toolWithoutDataChanges(new AddWidgetLibraryTool())
			.toolWithoutDataChanges(new GetIpcApiTool(server))
			.toolWithoutDataChanges(new CallIpcTool(server));
	}

	/// Returns the file of the arguments `widget_id` and `path`; see
	/// [Widgets#fileOf(String, String)].
	static Res<Path> fileOf(ToolArgs args) {
		return Widgets.fileOf(
			args.string("widget_id").orElse(null),
			args.string("path").orElse(null));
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
