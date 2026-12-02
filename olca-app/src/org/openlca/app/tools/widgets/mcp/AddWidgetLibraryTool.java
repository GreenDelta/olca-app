package org.openlca.app.tools.widgets.mcp;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import org.openlca.app.tools.widgets.Widget;
import org.openlca.app.tools.widgets.WidgetEditor;
import org.openlca.app.tools.widgets.Widgets;
import org.openlca.commons.Res;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// Downloads a file of a library into the `libs` folder of a widget and
/// registers it in the `widget.json` file (see [CdnDownload]). This can be a
/// JavaScript or CSS file, but also another file of a package, e.g. a font.
class AddWidgetLibraryTool implements McpTool {

	@Override
	public String name() {
		return "add_widget_library";
	}

	@Override
	public CallToolResult call(ToolCall call) {
		var args = call.args();
		var id = args.string("widget_id").orElse(null);
		var widget = Widgets.get(id).orElse(null);
		if (widget == null)
			return ToolResults.error("the widget does not exist: " + id);
		var uri = CdnDownload.check(args.string("url").orElse(""));
		if (uri.isError())
			return ToolResults.error(uri.error());
		var path = args.string("path")
			.orElse(CdnDownload.defaultPathOf(uri.value()));
		if (path == null)
			return ToolResults.error("cannot derive a file name from the URL; "
				+ "please provide a path");
		var file = libraryFileOf(id, path);
		if (file.isError())
			return ToolResults.error(file.error());

		var data = CdnDownload.get(uri.value());
		if (data.isError())
			return ToolResults.error(data.error());
		var saved = save(widget, path, uri.value(), data.value(), file.value());
		if (saved.isError())
			return ToolResults.error(saved.error());
		WidgetEditor.reload(id);
		return ToolResults.text("saved the library as " + path + " ("
			+ data.value().length + " bytes); reference it with this relative path");
	}

	/// Returns the file of the library; it must be in the `libs` folder.
	private static Res<Path> libraryFileOf(String widgetId, String path) {
		var file = Widgets.fileOf(widgetId, path);
		var libs = Widgets.fileOf(widgetId, "libs");
		if (file.isError() || libs.isError()
			|| !file.value().startsWith(libs.value())
			|| file.value().equals(libs.value()))
			return Res.error("the path must be in the libs folder, "
				+ "e.g. libs/chart.umd.min.js");
		return file;
	}

	/// Writes the library file and registers it in the `widget.json` file.
	private static Res<Void> save(
		Widget widget, String path, URI uri, byte[] data, Path file
	) {
		try {
			Files.createDirectories(file.getParent());
			Files.write(file, data);
		} catch (IOException e) {
			return Res.error("failed to save library: " + e.getMessage());
		}
		var hash = CdnDownload.sha256(data);
		var lib = new Widget.Library(path, uri.toString(), hash);
		return Widgets.save(widget.withLibrary(lib));
	}
}
