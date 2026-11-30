package org.openlca.app.tools.mcp;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.openlca.core.database.IDatabase;
import org.openlca.mcp.McpServer;
import org.openlca.mcp.ToolCallEvent;
import org.openlca.mcp.tools.DataSync;
import org.osgi.framework.FrameworkUtil;

/// Manages the MCP server of the openLCA application. The server itself is
/// implemented in the module `olca-mcp`; this class adds what the application
/// needs: there is at most one running server, which is managed via the
/// static methods of this class, the tools of the application are registered
/// as extensions (see [AppMcpExtensions]), and the recent tool calls are kept
/// for the MCP dialog.
public final class McpService {

	private static final int MAX_HISTORY = 200;

	private static McpService current;

	private final McpServer server;
	private final ArrayDeque<ToolCallEvent> history = new ArrayDeque<>();

	private McpService(McpServer server) {
		this.server = server;
		server.addListener(this::record);
	}

	private void record(ToolCallEvent call) {
		synchronized (history) {
			history.addLast(call);
			if (history.size() > MAX_HISTORY) {
				history.removeFirst();
			}
		}
	}

	/// Starts a new MCP server for the given database and port. Throws an
	/// exception if a server is already running or the server could not be
	/// started.
	public static synchronized McpService start(
		IDatabase db, int port, DataSync sync
	) throws Exception {
		if (current != null)
			throw new IllegalStateException(
				"an MCP server is already running on port " + current.port());
		var server = McpServer.of(db)
			.withPort(port)
			.withSync(sync)
			.withVersion(versionOf())
			.withExtensions(AppMcpExtensions.all())
			.start();
		current = new McpService(server);
		return current;
	}

	private static String versionOf() {
		var bundle = FrameworkUtil.getBundle(McpService.class);
		return bundle != null
			? bundle.getVersion().toString()
			: null;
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
		service.server.stop();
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

	public String url() {
		return server.url();
	}

	/// Returns the most recent tool calls, oldest first.
	public List<ToolCallEvent> history() {
		synchronized (history) {
			return new ArrayList<>(history);
		}
	}

	public void addListener(Consumer<ToolCallEvent> listener) {
		server.addListener(listener);
	}

	public void removeListener(Consumer<ToolCallEvent> listener) {
		server.removeListener(listener);
	}
}
