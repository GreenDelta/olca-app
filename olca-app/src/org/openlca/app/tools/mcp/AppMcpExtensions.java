package org.openlca.app.tools.mcp;

import java.util.List;

import org.openlca.mcp.McpExtension;

/// The extensions of the MCP server that are registered by the openLCA
/// application, in addition to the core tools of the module `olca-mcp`. This
/// is the place for tools that need the application, e.g. to open editors or
/// to show pages in the user interface.
///
/// An extension registers its tools in the registry; the tool definitions are
/// stored by default in `schemas/<tool name>.json` next to the tool class:
///
/// ```java
/// McpExtension ext = reg -> reg.tool(new OpenEditorTool(reg.context()));
/// ```
final class AppMcpExtensions {

	private AppMcpExtensions() {
	}

	static List<McpExtension> all() {
		return List.of();
	}
}
