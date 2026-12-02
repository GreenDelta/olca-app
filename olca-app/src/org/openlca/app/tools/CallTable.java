package org.openlca.app.tools;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.eclipse.jface.viewers.ITableLabelProvider;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.openlca.app.M;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.tools.CallHistory.Call;
import org.openlca.app.util.UI;
import org.openlca.app.viewers.tables.Tables;

/// A table that shows the calls of a [CallHistory], newest first, and that is
/// updated when new calls are added. The table fills the remaining space of
/// its parent and scrolls itself.
public class CallTable {

	private static final DateTimeFormatter TIME = DateTimeFormatter
		.ofPattern("HH:mm:ss")
		.withZone(ZoneId.systemDefault());

	private final Display display;
	private final TableViewer viewer;
	private final List<Call> rows = new ArrayList<>();
	private final Consumer<Call> listener = this::onCall;
	private CallHistory history;

	public CallTable(Composite parent) {
		display = parent.getDisplay();
		viewer = Tables.createViewer(parent,
			new String[]{M.Time, M.Name, M.Status},
			new RowLabel());
		UI.stretchXY(viewer.getTable());
		Tables.bindColumnWidths(viewer, 0.2, 0.5, 0.3);
		viewer.setInput(rows);
		viewer.getTable().addDisposeListener(_ -> unbind());
	}

	/// Shows the calls of the given history and listens for new calls until
	/// another history is shown or the table is disposed. With `null`, the
	/// table is cleared. Must be called in the UI thread.
	public void show(CallHistory history) {
		unbind();
		rows.clear();
		if (history != null) {
			rows.addAll(history.calls().reversed());
			history.addListener(listener);
			this.history = history;
		}
		viewer.refresh();
	}

	private void unbind() {
		if (history != null) {
			history.removeListener(listener);
			history = null;
		}
	}

	/// Called from the server threads; dispatches the update to the UI thread.
	private void onCall(Call call) {
		if (display.isDisposed())
			return;
		display.asyncExec(() -> {
			if (viewer.getTable().isDisposed())
				return;
			rows.addFirst(call);
			if (rows.size() > CallHistory.MAX_CALLS) {
				rows.removeLast();
			}
			viewer.refresh();
		});
	}

	private static class RowLabel extends LabelProvider
		implements ITableLabelProvider {

		@Override
		public Image getColumnImage(Object obj, int col) {
			if (col != 2 || !(obj instanceof Call call))
				return null;
			return call.isError()
				? Icon.ERROR.get()
				: Icon.ACCEPT.get();
		}

		@Override
		public String getColumnText(Object obj, int col) {
			if (!(obj instanceof Call call))
				return null;
			return switch (col) {
				case 0 -> TIME.format(call.time());
				case 1 -> call.name();
				case 2 -> (call.isError() ? M.Error : M.OK)
					+ " (" + call.millis() + " ms)";
				default -> null;
			};
		}
	}
}
