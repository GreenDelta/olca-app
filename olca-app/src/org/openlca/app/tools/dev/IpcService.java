package org.openlca.app.tools.dev;

import java.util.Optional;

import org.openlca.app.tools.CallHistory;
import org.openlca.app.tools.CallHistory.Call;
import org.openlca.commons.Res;
import org.openlca.core.database.IDatabase;
import org.openlca.core.services.DataSync;
import org.openlca.core.services.ServerConfig;
import org.openlca.ipc.RpcCallEvent;
import org.openlca.ipc.Server;
import org.slf4j.LoggerFactory;

/// Manages the IPC server of the openLCA application, like the `McpService`
/// for the MCP server: there is at most one running server, which is managed
/// via the static methods of this class. It keeps running when the IPC dialog
/// is closed and is stopped when its database is closed.
///
/// The server is either an IPC (JSON-RPC) or a gRPC server. Data changes are
/// synchronized with the application and the recent calls are kept only for
/// the IPC server, not for the gRPC server.
public final class IpcService {

	private static IpcService current;

	private final ServerConfig config;
	private final Server ipc;
	private final org.openlca.proto.io.server.Server grpc;
	private final CallHistory history = new CallHistory();

	private IpcService(
		ServerConfig config, Server ipc, org.openlca.proto.io.server.Server grpc
	) {
		this.config = config;
		this.ipc = ipc;
		this.grpc = grpc;
		if (ipc != null) {
			ipc.dispatcher().addListener(this::record);
		}
	}

	private void record(RpcCallEvent e) {
		history.add(new Call(e.time(), e.method(), e.isError(), e.millis()));
	}

	/// Starts a new server with the given configuration. Returns an error if
	/// a server is already running or the server could not be started. The
	/// service owns the configuration: it is disposed when the server is
	/// stopped or could not be started.
	///
	/// @param withGrpc if `true`, a gRPC server is started instead of an IPC
	///                 server
	/// @param sync     synchronizes the data changes of the IPC server with
	///                 the application; not used for gRPC
	public static synchronized Res<IpcService> start(
		ServerConfig config, boolean withGrpc, DataSync sync
	) {
		if (current != null) {
			config.dispose();
			return Res.error(
				"an IPC server is already running on port " + current.port());
		}
		var res = withGrpc
			? startGrpc(config)
			: startIpc(config, sync);
		if (!res.isError()) {
			current = res.value();
		}
		return res;
	}

	private static Res<IpcService> startIpc(ServerConfig config, DataSync sync) {
		var ipc = new Server(config).withDefaultHandlers(sync);
		var res = ipc.start();
		if (res.isError()) {
			ipc.stop(); // also disposes the configuration
			return res.castError();
		}
		return Res.ok(new IpcService(config, ipc, null));
	}

	private static Res<IpcService> startGrpc(ServerConfig config) {
		var grpc = new org.openlca.proto.io.server.Server(config);
		// `start` blocks until the server is stopped; thus, errors like an
		// already used port are only logged in that thread
		new Thread(grpc::start, "olca-grpc-" + config.port()).start();
		return Res.ok(new IpcService(config, null, grpc));
	}

	/// Returns the currently running server, if any.
	public static synchronized Optional<IpcService> current() {
		return Optional.ofNullable(current);
	}

	/// Stops the currently running server, if any. Errors are logged, so that
	/// this can be safely called when the database is closed.
	public static synchronized void stopCurrent() {
		if (current == null)
			return;
		var service = current;
		current = null;
		try {
			if (service.ipc != null) {
				service.ipc.stop();
			} else {
				service.grpc.stop();
			}
		} catch (Exception e) {
			LoggerFactory.getLogger(IpcService.class)
				.error("failed to stop IPC server", e);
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
		return config.db();
	}

	public int port() {
		return config.port();
	}

	public boolean isGrpc() {
		return grpc != null;
	}

	public boolean allowsBrowserAccess() {
		return config.allowBrowser();
	}

	public boolean isSharedInNetwork() {
		return config.host().isEmpty();
	}

	/// Returns the recent calls of the server; this is always empty for a
	/// gRPC server.
	public CallHistory history() {
		return history;
	}
}
