package org.openlca.app.tools.mcp;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.openlca.app.db.Libraries;
import org.openlca.app.tools.widgets.WidgetServer;
import org.openlca.commons.Res;
import org.openlca.core.database.IDatabase;
import org.openlca.core.library.reader.LibReaderRegistry;
import org.openlca.mcp.McpEndpoint;
import org.openlca.mcp.McpServer;
import org.openlca.mcp.ToolCallEvent;
import org.openlca.mcp.tools.DataSync;

/// Manages the MCP server of the openLCA application. The server itself is
/// implemented in the module `olca-mcp`; this class adds what the application
/// needs: there is at most one running server, which is managed via the
/// static methods of this class, the tools of the application are registered
/// as extensions (see [AppMcpExtensions]), and the recent tool calls are kept
/// for the MCP dialog.
///
/// The server reports the version of the openLCA MCP API
/// ([org.openlca.mcp.McpEndpoint#API_VERSION]), not the version of the
/// application.
public final class McpService {

	private static final int MAX_HISTORY = 200;

	private static McpService current;

	private final McpEndpoint endpoint;
	private final int port;
	private final boolean readOnly;
	private final Runnable stopServer;
	private final WidgetServer widgetServer;
	private final LibReaderRegistry libraries;
	private final ArrayDeque<ToolCallEvent> history = new ArrayDeque<>();

	private McpService(
		McpEndpoint endpoint, int port, boolean readOnly, Runnable stopServer,
		WidgetServer widgetServer, LibReaderRegistry libraries
	) {
		this.endpoint = endpoint;
		this.port = port;
		this.readOnly = readOnly;
		this.stopServer = stopServer;
		this.widgetServer = widgetServer;
		this.libraries = libraries;
		endpoint.addListener(this::record);
	}

	private void record(ToolCallEvent call) {
		synchronized (history) {
			history.addLast(call);
			if (history.size() > MAX_HISTORY) {
				history.removeFirst();
			}
		}
	}

	/// Starts a new MCP server for the given database and port. Returns an
	/// error if a server is already running or the server could not be
	/// started.
	///
	/// @param readOnly    if `true`, the tools and IPC methods that change
	///                    data are not available
	/// @param withWidgets if `true`, the MCP endpoint is mounted into a
	///                    [WidgetServer] that also serves the IPC protocol and
	///                    the widgets on the same port, and the widget tools
	///                    are added
	public static synchronized Res<McpService> start(
		IDatabase db, int port, DataSync sync,
		boolean readOnly, boolean withWidgets
	) {
		if (current != null)
			return Res.error(
				"an MCP server is already running on port " + current.port());
		// the library readers for calculations; we own them and dispose them
		// when the server is stopped
		var libraries = Libraries.readersForCalculation().orElse(null);

		Res<McpService> res;
		if (withWidgets) {
			var mcp = McpEndpoint.of(db)
				.withSync(sync)
				.withReadOnly(readOnly)
				.withLibraries(libraries)
				.withExtensions(AppMcpExtensions.all());
			res = WidgetServer.start(db, port, readOnly, libraries, mcp)
				.then(server -> Res.ok(new McpService(server.mcp(), port,
					readOnly, server::stop, server, libraries)));
		} else {
			res = McpServer.of(db)
				.withPort(port)
				.withSync(sync)
				.withReadOnly(readOnly)
				.withLibraries(libraries)
				.withExtensions(AppMcpExtensions.all())
				.start()
				.then(server -> Res.ok(new McpService(server.endpoint(), port,
					readOnly, server::stop, null, libraries)));
		}

		if (res.isError()) {
			if (libraries != null) {
				libraries.dispose();
			}
			return res;
		}
		current = res.value();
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
		// readers are not used anymore when we dispose them; note that a
		// widget server already disposes them, but disposing twice is fine
		service.stopServer.run();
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
		return endpoint.db();
	}

	public int port() {
		return port;
	}

	public boolean isReadOnly() {
		return readOnly;
	}

	public String url() {
		return "http://127.0.0.1:" + port + McpEndpoint.PATH;
	}

	/// Returns the widget server, if the MCP server was started with widgets.
	public Optional<WidgetServer> widgetServer() {
		return Optional.ofNullable(widgetServer);
	}

	/// Returns the most recent tool calls, oldest first.
	public List<ToolCallEvent> history() {
		synchronized (history) {
			return new ArrayList<>(history);
		}
	}

	public void addListener(Consumer<ToolCallEvent> listener) {
		endpoint.addListener(listener);
	}

	public void removeListener(Consumer<ToolCallEvent> listener) {
		endpoint.removeListener(listener);
	}
}
