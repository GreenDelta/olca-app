package org.openlca.app.tools.widgets;

import org.openlca.app.rcp.Workspace;
import org.openlca.app.tools.widgets.mcp.WidgetTools;
import org.openlca.commons.Res;
import org.openlca.core.database.IDatabase;
import org.openlca.core.library.reader.LibReaderRegistry;
import org.openlca.core.services.DataSync;
import org.openlca.core.services.ServerConfig;
import org.openlca.ipc.RpcDispatcher;
import org.openlca.ipc.Server;
import org.openlca.ipc.handlers.DataHandler;
import org.openlca.ipc.handlers.HandlerContext;
import org.openlca.ipc.handlers.ResultHandler;
import org.openlca.mcp.McpEndpoint;

/// A server for widgets: an IPC server that also serves the widget files
/// under `/widgets/{id}/` and, optionally, the MCP endpoint with the widget
/// tools under `/mcp`. All runs on the same port, and the server is only
/// bound to the loopback interface. Only the widget pages of the server can
/// call the IPC methods from a browser; requests of other web pages are
/// rejected.
///
/// ```
/// GET  /widgets/{id}/{path}  -> the files of the widgets
/// POST /                     -> the IPC JSON-RPC protocol
///      /mcp                  -> the MCP endpoint, if started with MCP
/// ```
public final class WidgetServer {

	/// Results that were not accessed for this time (in minutes) are disposed
	/// automatically, as widgets often do not dispose their results, e.g. when
	/// they are reloaded.
	private static final int RESULT_TIMEOUT = 30;

	private final Server ipc;
	private final int port;
	private McpEndpoint mcp;

	private WidgetServer(Server ipc, int port) {
		this.ipc = ipc;
		this.port = port;
	}

	/// Starts a new widget server.
	///
	/// @param db        the database of the server
	/// @param port      the port of the server
	/// @param readOnly  if `true`, the IPC methods that change something are
	///                  rejected
	/// @param libraries the library readers; can be `null`. Note that they
	///                  are disposed when the server is stopped.
	/// @param sync      synchronizes data changes of the IPC methods with the
	///                  application, e.g. with open editors; can be `null`
	/// @param mcp       the MCP endpoint to which the widget tools are added;
	///                  can be `null`, then the server runs without MCP
	public static Res<WidgetServer> start(
		IDatabase db, int port, boolean readOnly,
		LibReaderRegistry libraries, DataSync sync, McpEndpoint.Builder mcp
	) {
		var config = ServerConfig.defaultOf(db)
			.withDataDir(Workspace.dataDir())
			.withPort(port)
			.withHost("127.0.0.1")
			.withReadOnly(readOnly)
			.withLibraries(libraries)
			.withTimeout(RESULT_TIMEOUT)
			.get();
		var ipc = new Server(config)
			.withServlet("/widgets/*", new WidgetServlet());

		// we only register the data and result methods: `runtime/shutdown`
		// would close the database of the application, and `export/json-ld`
		// writes files at arbitrary locations
		var context = new HandlerContext(ipc, config, ipc.results(), sync);
		ipc.register(new DataHandler(context));
		ipc.register(new ResultHandler(context));

		var server = new WidgetServer(ipc, port);
		if (mcp != null) {
			try {
				server.mcp = mcp.withExtension(new WidgetTools(server)).build();
			} catch (Exception e) {
				ipc.stop(); // also disposes the configuration
				return Res.error("failed to create the MCP endpoint", e);
			}
			ipc.withServlet(McpEndpoint.PATH, server.mcp.servlet());
		}

		var res = ipc.start();
		if (res.isError()) {
			server.stop();
			return res.castError();
		}
		return Res.ok(server);
	}

	/// Stops the server and closes the widget editors, as they cannot show
	/// their widgets without the server.
	public void stop() {
		WidgetEditor.closeAll();
		if (mcp != null) {
			mcp.close();
		}
		ipc.stop();
	}

	public int port() {
		return port;
	}

	/// The MCP endpoint of the server, or `null` if it runs without MCP.
	public McpEndpoint mcp() {
		return mcp;
	}

	/// The dispatcher of the IPC methods, e.g. for calling them directly.
	public RpcDispatcher dispatcher() {
		return ipc.dispatcher();
	}

	/// The URL of the given widget.
	public String urlOf(Widget widget) {
		return "http://127.0.0.1:" + port + "/widgets/" + widget.id() + "/";
	}
}
