package org.openlca.app.tools.mcp;

import java.util.Optional;

import org.openlca.app.db.Libraries;
import org.openlca.app.tools.CallHistory;
import org.openlca.app.tools.CallHistory.Call;
import org.openlca.app.tools.widgets.Widget;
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

	public static final int DEFAULT_PORT = 8090;

	private static McpService current;

	private final McpServer server;
	private final boolean readOnly;
	private final String widgetId;
	private final LibReaderRegistry libraries;
	private final CallHistory history = new CallHistory();

	private McpService(
		McpServer server, Builder config, LibReaderRegistry libraries
	) {
		this.server = server;
		this.readOnly = config.readOnly;
		this.widgetId = config.widget != null ? config.widget.id() : null;
		this.libraries = libraries;
		server.addListener(this::record);
	}

	private void record(ToolCallEvent e) {
		history.add(new Call(e.time(), e.tool(), e.isError(), e.millis()));
	}

	/// Returns a builder for starting a new MCP server for the given database.
	public static Builder of(IDatabase db) {
		return new Builder(db);
	}

	private static synchronized Res<McpService> start(Builder config) {
		if (current != null)
			return Res.error(
				"an MCP server is already running on port " + current.port());
		if (config.readOnly && config.widget != null)
			return Res.error("the widget tools are not available in read-only "
				+ "mode, as widgets can change data");

		// the library readers for calculations; we own them and dispose them
		// when the server is stopped
		var libraries = Libraries.readersForCalculation().orElse(null);
		var res = endpointOf(config, libraries)
			.then(mcp -> McpServer.of(mcp).withPort(config.port).start())
			.then(server -> Res.ok(new McpService(server, config, libraries)));
		if (res.isError()) {
			if (libraries != null) {
				libraries.dispose();
			}
			return res;
		}
		current = res.value();
		if (config.widget != null) {
			WidgetService.current().ifPresent(w -> w.open(config.widget));
		}
		return res;
	}

	/// Creates the MCP endpoint with the tools of the application and, if a
	/// widget is given, the widget tools; the widget server is started if
	/// needed.
	private static Res<McpEndpoint.Builder> endpointOf(
		Builder config, LibReaderRegistry libraries
	) {
		var mcp = McpEndpoint.of(config.db)
			.withSync(config.sync)
			.withReadOnly(config.readOnly)
			.withLibraries(libraries)
			.withExtensions(AppMcpExtensions.all());
		if (config.widget == null)
			return Res.ok(mcp);
		return WidgetService.getOrStart(config.db)
			.then(widgets -> Res.ok(
				mcp.withExtension(new WidgetTools(widgets, config.widget.id()))));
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

	/// Configures and starts a new MCP server; see [McpService#of(IDatabase)].
	public static final class Builder {

		private final IDatabase db;
		private int port = DEFAULT_PORT;
		private DataSync sync = DataSync.NONE;
		private boolean readOnly;
		private Widget widget;

		private Builder(IDatabase db) {
			this.db = db;
		}

		public Builder withPort(int port) {
			this.port = port;
			return this;
		}

		/// Synchronizes the data changes of the tools with the application,
		/// e.g. with open editors.
		public Builder withSync(DataSync sync) {
			if (sync != null) {
				this.sync = sync;
			}
			return this;
		}

		/// In read-only mode, the tools that change data are not available for
		/// the agent; this cannot be combined with a widget.
		public Builder withReadOnly(boolean readOnly) {
			this.readOnly = readOnly;
			return this;
		}

		/// Sets the widget on which the agent works, or `null` for no widget.
		/// With a widget, the widget tools are added for this widget (see
		/// [WidgetTools]), and the widget is opened in openLCA. It runs on the
		/// widget server of the application (see [WidgetService]), which is
		/// started if needed.
		public Builder withWidget(Widget widget) {
			this.widget = widget;
			return this;
		}

		/// Starts the server. Returns an error if a server is already running
		/// or the server could not be started.
		public Res<McpService> start() {
			return McpService.start(this);
		}
	}
}
