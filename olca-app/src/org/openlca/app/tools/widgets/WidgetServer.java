package org.openlca.app.tools.widgets;

import org.openlca.app.rcp.Workspace;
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

/// A server for widgets: an IPC server that also serves the widget files
/// under `/widgets/{id}/`. It runs on a free port of the loopback interface.
/// Only the widget pages of the server can call the IPC methods from a
/// browser; requests of other web pages are rejected. Widgets can always
/// change data, e.g. for data entry tools. In the application, the server is
/// managed by the [WidgetService].
///
/// ```
/// GET  /widgets/{id}/{path}  -> the files of the widgets
/// POST /                     -> the IPC JSON-RPC protocol
/// ```
public final class WidgetServer {

	/// Results that were not accessed for this time (in minutes) are disposed
	/// automatically, as widgets often do not dispose their results, e.g. when
	/// they are reloaded.
	private static final int RESULT_TIMEOUT = 30;

	private final Server ipc;
	private final IDatabase db;
	private final RpcDispatcher readOnlyDispatcher;

	private WidgetServer(Server ipc, IDatabase db, RpcDispatcher readOnly) {
		this.ipc = ipc;
		this.db = db;
		this.readOnlyDispatcher = readOnly;
	}

	/// Starts a new widget server on a free port.
	///
	/// @param db        the database of the server
	/// @param libraries the library readers; can be `null`. Note that they
	///                  are disposed when the server is stopped.
	/// @param sync      synchronizes data changes of the IPC methods with the
	///                  application, e.g. with open editors; can be `null`
	public static Res<WidgetServer> start(
		IDatabase db, LibReaderRegistry libraries, DataSync sync
	) {
		var config = ServerConfig.defaultOf(db)
			.withDataDir(Workspace.dataDir())
			.withPort(0)
			.withHost("127.0.0.1")
			.withLibraries(libraries)
			.withTimeout(RESULT_TIMEOUT)
			.get();
		var ipc = new Server(config)
			.withServlet("/widgets/*", new WidgetServlet());

		// we only register the data and result methods: `runtime/shutdown`
		// would close the database of the application, and `export/json-ld`
		// writes files at arbitrary locations
		var context = new HandlerContext(ipc, config, ipc.results(), sync);
		var data = new DataHandler(context);
		var results = new ResultHandler(context);
		ipc.register(data);
		ipc.register(results);

		// the same methods without data changes, for agents in read-only mode
		var readOnly = new RpcDispatcher(true);
		readOnly.register(data);
		readOnly.register(results);

		var res = ipc.start();
		if (res.isError()) {
			ipc.stop(); // also disposes the configuration
			return res.castError();
		}
		return Res.ok(new WidgetServer(ipc, db, readOnly));
	}

	/// Stops the server and closes the widget editors, as they cannot show
	/// their widgets without the server.
	public void stop() {
		WidgetEditor.closeAll();
		ipc.stop();
	}

	public IDatabase db() {
		return db;
	}

	public int port() {
		return ipc.getListeningPort();
	}

	/// The dispatcher of the IPC methods, e.g. for calling them directly from
	/// an agent. With `readOnly`, the methods that change data are rejected.
	public RpcDispatcher dispatcher(boolean readOnly) {
		return readOnly ? readOnlyDispatcher : ipc.dispatcher();
	}

	/// The URL of the given widget.
	public String urlOf(Widget widget) {
		return "http://127.0.0.1:" + port() + "/widgets/" + widget.id() + "/";
	}

	/// Opens the given widget in an editor.
	public void open(Widget widget) {
		WidgetEditor.open(widget, urlOf(widget));
	}
}
