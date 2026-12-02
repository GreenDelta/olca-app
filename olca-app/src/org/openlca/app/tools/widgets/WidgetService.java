package org.openlca.app.tools.widgets;

import java.util.Optional;

import org.eclipse.ui.PlatformUI;
import org.openlca.app.db.AppDataSync;
import org.openlca.app.db.Libraries;
import org.openlca.commons.Res;
import org.openlca.core.database.IDatabase;
import org.openlca.core.library.reader.LibReaderRegistry;
import org.slf4j.LoggerFactory;

/// Manages the internal widget server of the application: there is at most
/// one server, which is started when it is first needed, e.g. when a widget
/// is opened or the MCP server is started with the widget tools. It keeps
/// running until its database is closed; then it is stopped, which also
/// closes the widget editors.
public final class WidgetService {

	private static WidgetServer current;

	private WidgetService() {
	}

	/// Returns the running widget server of the given database or starts a
	/// new one. This can be called from any thread.
	public static synchronized Res<WidgetServer> getOrStart(IDatabase db) {
		if (db == null)
			return Res.error("no database is opened");
		if (current != null) {
			if (current.db() == db)
				return Res.ok(current);
			stopCurrent();
		}
		// we own the library readers; they are disposed with the server
		LibReaderRegistry libraries = Libraries.readersForCalculation()
			.orElse(null);
		var sync = new AppDataSync(PlatformUI.getWorkbench().getDisplay());
		var res = WidgetServer.start(db, libraries, sync);
		if (!res.isError()) {
			current = res.value();
		}
		return res;
	}

	/// Returns the currently running widget server, if any.
	public static synchronized Optional<WidgetServer> current() {
		return Optional.ofNullable(current);
	}

	/// Stops the widget server if it is connected to the given database,
	/// e.g. when this database is closed.
	public static synchronized void stopIfConnectedTo(IDatabase db) {
		if (current != null && current.db() == db) {
			stopCurrent();
		}
	}

	private static void stopCurrent() {
		var server = current;
		current = null;
		try {
			server.stop();
		} catch (Exception e) {
			LoggerFactory.getLogger(WidgetService.class)
				.error("failed to stop widget server", e);
		}
	}
}
