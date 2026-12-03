package org.openlca.app.tools.mcp;

import java.util.Optional;

import org.openlca.app.db.Libraries;
import org.openlca.app.tools.CallHistory;
import org.openlca.app.tools.CallHistory.Call;
import org.openlca.app.tools.widgets.Widget;
import org.openlca.app.tools.widgets.WidgetServer;
import org.openlca.app.tools.widgets.WidgetService;
import org.openlca.app.tools.widgets.mcp.WidgetTools;
import org.openlca.commons.Res;
import org.openlca.core.database.IDatabase;
import org.openlca.core.library.reader.LibReaderRegistry;
import org.openlca.core.services.DataSync;
import org.openlca.mcp.McpEndpoint;
import org.openlca.mcp.McpServer;
import org.openlca.mcp.ToolCallEvent;

/// Manages the MCP server of the openLCA application. The server itself is
/// implemented in the module `olca-mcp`; this class adds what the application
/// needs: there is at most one running server, which is managed via the
/// static methods of this class, the tools of the application are registered
/// as extensions (see [AppMcpExtensions]), and the recent tool calls are kept
/// for the MCP dialog (see [CallHistory]).
///
/// The server reports the version of the openLCA MCP API
/// ([org.openlca.mcp.McpEndpoint#API_VERSION]), not the version of the
/// application.
public final class McpService {

	private static McpService current;

	private final McpServer server;
	private final boolean readOnly;
	private final String widgetId;
	private final LibReaderRegistry libraries;
	private final CallHistory history = new CallHistory();

	private McpService(
		McpServer server, boolean readOnly, String widgetId,
		LibReaderRegistry libraries
	) {
		this.server = server;
		this.readOnly = readOnly;
		this.widgetId = widgetId;
		this.libraries = libraries;
		server.addListener(this::record);
	}

	private void record(ToolCallEvent e) {
		history.add(new Call(e.time(), e.tool(), e.isError(), e.millis()));
	}

	/// Starts a new MCP server for the given database and port. Returns an
	/// error if a server is already running or the server could not be
	/// started.
	///
	/// @param readOnly if `true`, the tools that change data are not available
	///                 for the agent; this cannot be combined with a widget
	/// @param widget   the widget on which the agent works, or `null`; with a
	///                 widget, the widget tools are added for this widget (see
	///                 [WidgetTools]), and the widget is opened in openLCA. It
	///                 runs on the widget server of the application (see
	///                 [WidgetService]), which is started if needed.
	public static synchronized Res<McpService> start(
		IDatabase db, int port, DataSync sync, boolean readOnly, Widget widget
	) {
		if (current != null)
			return Res.error(
				"an MCP server is already running on port " + current.port());
		if (readOnly && widget != null)
			return Res.error("the widget tools are not available in read-only "
				+ "mode, as widgets can change data");
		// the library readers for calculations; we own them and dispose them
		// when the server is stopped
		var libraries = Libraries.readersForCalculation().orElse(null);
		var mcp = McpEndpoint.of(db)
			.withSync(sync)
			.withReadOnly(readOnly)
			.withLibraries(libraries)
			.withExtensions(AppMcpExtensions.all());
		WidgetServer widgets = null;
		if (widget != null) {
			var res = WidgetService.getOrStart(db);
			if (res.isError()) {
				if (libraries != null) {
					libraries.dispose();
				}
				return res.castError();
			}
			widgets = res.value();
			mcp.withExtension(new WidgetTools(widgets, widget.id()));
		}

		var res = McpServer.of(mcp)
			.withPort(port)
			.start()
			.then(server -> Res.ok(new McpService(server, readOnly,
				widget != null ? widget.id() : null, libraries)));
		if (res.isError()) {
			if (libraries != null) {
				libraries.dispose();
			}
			return res;
		}
		current = res.value();
		if (widgets != null) {
			widgets.open(widget);
		}
		return res;
	}

	/// Returns the currently running server, if any.
	public static synchronized Optional<McpService> current() {
		return Optional.ofNullable(current);
	}

	/// Stops the currently running server, if any.
	public static synchronized void stopCurrent() {
		if (current == null)
			return;
		var service = current;
		current = null;
		// stopping the server disposes the results first, so that the library
		// readers are not used anymore when we dispose them; the widget server
		// keeps running, as it is independent from the MCP server
		service.server.stop();
		if (service.libraries != null) {
			service.libraries.dispose();
		}
	}

	/// Stops the currently running server if it is connected to the given
	/// database, e.g. when this database is closed.
	public static synchronized void stopIfConnectedTo(IDatabase db) {
		if (current != null && current.db() == db) {
			stopCurrent();
		}
	}

	public IDatabase db() {
		return server.db();
	}

	public int port() {
		return server.port();
	}

	public boolean isReadOnly() {
		return readOnly;
	}

	public String url() {
		return server.url();
	}

	/// Returns the ID of the widget on which the agent works, if the server
	/// was started with the widget tools.
	public Optional<String> widgetId() {
		return Optional.ofNullable(widgetId);
	}

	/// Returns the recent tool calls of the server.
	public CallHistory history() {
		return history;
	}
}
