package org.openlca.app.tools;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.jface.viewers.ITableLabelProvider;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.openlca.app.M;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.util.UI;
import org.openlca.app.viewers.tables.Tables;

/// A table with the recent calls of a server, newest first, e.g. the tool
/// calls of the MCP server or the method calls of the IPC server. The table
/// fills the remaining space of its parent and scrolls itself.
public class CallTable {

	private static final int MAX_ROWS = 200;
	private static final DateTimeFormatter TIME = DateTimeFormatter
		.ofPattern("HH:mm:ss")
		.withZone(ZoneId.systemDefault());

	private final Display display;
	private final TableViewer viewer;
	private final List<Row> rows = new ArrayList<>();

	public CallTable(Composite parent) {
		display = parent.getDisplay();
		viewer = Tables.createViewer(parent,
			new String[]{M.Time, M.Name, M.Status},
			new RowLabel());
		UI.stretchXY(viewer.getTable());
		Tables.bindColumnWidths(viewer, 0.2, 0.5, 0.3);
		viewer.setInput(rows);
	}

	/// Adds a call to the table. This can be called from any thread, e.g. a
	/// server thread; the table is updated in the UI thread.
	public void add(Instant time, String name, boolean isError, long millis) {
		if (display.isDisposed())
			return;
		display.asyncExec(() -> {
			if (viewer.getTable().isDisposed())
				return;
			rows.addFirst(new Row(time, name, isError, millis));
			if (rows.size() > MAX_ROWS) {
				rows.removeLast();
			}
			viewer.refresh();
		});
	}

	/// Removes all calls from the table; must be called in the UI thread.
	public void clear() {
		rows.clear();
		viewer.refresh();
	}

	private record Row(Instant time, String name, boolean isError, long millis) {
	}

	private static class RowLabel extends LabelProvider
		implements ITableLabelProvider {

		@Override
		public Image getColumnImage(Object obj, int col) {
			if (col != 2 || !(obj instanceof Row row))
				return null;
			return row.isError()
				? Icon.ERROR.get()
				: Icon.ACCEPT.get();
		}

		@Override
		public String getColumnText(Object obj, int col) {
			if (!(obj instanceof Row row))
				return null;
			return switch (col) {
				case 0 -> TIME.format(row.time());
				case 1 -> row.name();
				case 2 -> (row.isError() ? M.Error : M.OK)
					+ " (" + row.millis() + " ms)";
				default -> null;
			};
		}
	}
}
