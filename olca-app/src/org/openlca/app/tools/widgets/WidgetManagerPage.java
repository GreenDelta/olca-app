package org.openlca.app.tools.widgets;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.jface.dialogs.InputDialog;
import org.eclipse.jface.viewers.ITableLabelProvider;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.program.Program;
import org.eclipse.ui.forms.IManagedForm;
import org.eclipse.ui.forms.editor.FormPage;
import org.openlca.app.M;
import org.openlca.app.components.FileChooser;
import org.openlca.app.db.Database;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.util.Actions;
import org.openlca.app.util.Desktop;
import org.openlca.app.util.MsgBox;
import org.openlca.app.util.Question;
import org.openlca.app.util.UI;
import org.openlca.app.viewers.Viewers;
import org.openlca.app.viewers.tables.Tables;

/// The page of the [WidgetManager]: a table with the widgets of the workspace
/// and the actions for managing them.
class WidgetManagerPage extends FormPage {

	private final List<Row> rows = new ArrayList<>();
	private TableViewer table;

	/// A row of the table; the number of files is read when the table is
	/// refreshed, not for each paint.
	private record Row(Widget widget, int files) {
	}

	WidgetManagerPage(WidgetManager editor) {
		super(editor, "WidgetManagerPage", "Widgets");
	}

	@Override
	protected void createFormContent(IManagedForm mform) {
		var form = UI.header(
			mform, "Widgets (experimental)", Icon.WIDGETS.get());
		var tk = mform.getToolkit();
		var body = UI.body(form, tk);
		var section = UI.section(body, tk, "Widgets");
		UI.gridData(section, true, true);
		var comp = UI.sectionClient(section, tk, 1);

		table = Tables.createViewer(comp,
			new String[]{M.Name, M.Description, "Files"}, new RowLabel());
		Tables.bindColumnWidths(table, 0.3, 0.6, 0.1);
		table.setInput(rows);

		Actions.bind(section,
			Actions.create("New widget", Icon.ADD.descriptor(), this::onNew),
			Actions.create("Import...", Icon.IMPORT.descriptor(), this::onImport),
			Actions.create("Refresh", Icon.REFRESH.descriptor(), this::refresh));
		Actions.bind(table,
			Actions.onOpen(this::onOpen),
			Actions.create("Open in web browser",
				Icon.BROWSER.descriptor(), this::onBrowse),
			Actions.create("Rename...", Icon.EDIT.descriptor(), this::onRename),
			Actions.create("Export...", Icon.EXPORT.descriptor(), this::onExport),
			Actions.create("Open folder", Icon.FOLDER_OPEN.descriptor(),
				this::onOpenFolder),
			Actions.onRemove(this::onDelete));
		Tables.onDoubleClick(table, _ -> onOpen());
		refresh();
	}

	private void refresh() {
		rows.clear();
		for (var widget : Widgets.all()) {
			rows.add(new Row(widget, Widgets.filesOf(widget.id()).size()));
		}
		table.refresh();
	}

	private Widget selected() {
		Row row = Viewers.getFirstSelected(table);
		return row != null ? row.widget() : null;
	}

	/// Returns the widget server for the active database; shows an error and
	/// returns `null` if no database is open or the server cannot be started.
	private WidgetServer server() {
		var db = Database.get();
		if (db == null) {
			MsgBox.error(M.NoDatabaseOpened, M.NeedOpenDatabase);
			return null;
		}
		var res = WidgetService.getOrStart(db);
		if (res.isError()) {
			MsgBox.error("Failed to start the widget server", res.error());
			return null;
		}
		return res.value();
	}

	private void onOpen() {
		var widget = selected();
		if (widget == null)
			return;
		var server = server();
		if (server != null) {
			server.open(widget);
		}
	}

	private void onBrowse() {
		var widget = selected();
		if (widget == null)
			return;
		var server = server();
		if (server != null) {
			Desktop.browse(server.urlOf(widget));
		}
	}

	private void onNew() {
		var name = askName("New widget", "New widget");
		if (name == null)
			return;
		var res = Widgets.create(name);
		if (res.isError()) {
			MsgBox.error("Failed to create widget", res.error());
			return;
		}
		refresh();
		if (Database.get() != null) {
			var server = server();
			if (server != null) {
				server.open(res.value());
			}
		}
	}

	private void onRename() {
		var widget = selected();
		if (widget == null)
			return;
		var name = askName("Rename widget", widget.name());
		if (name == null)
			return;
		var res = Widgets.rename(widget, name);
		if (res.isError()) {
			MsgBox.error("Failed to rename widget", res.error());
			return;
		}
		WidgetEditor.renamed(res.value());
		refresh();
	}

	private void onDelete() {
		var widget = selected();
		if (widget == null || !Question.askDelete(widget.name()))
			return;
		WidgetEditor.close(widget.id());
		var res = Widgets.delete(widget.id());
		if (res.isError()) {
			MsgBox.error("Failed to delete widget", res.error());
		}
		refresh();
	}

	private void onExport() {
		var widget = selected();
		if (widget == null)
			return;
		var file = FileChooser.forSavingFile(
			"Export widget", widget.name() + ".zip");
		if (file == null)
			return;
		var res = WidgetArchive.export(widget, file);
		if (res.isError()) {
			MsgBox.error("Failed to export widget", res.error());
		}
	}

	private void onImport() {
		WidgetImport.run().ifPresent(_ -> refresh());
	}

	private void onOpenFolder() {
		var widget = selected();
		if (widget == null)
			return;
		Widgets.dirOf(widget.id())
			.ifPresent(dir -> Program.launch(dir.toString()));
	}

	/// Asks for the name of a widget; returns `null` if the user cancelled.
	private String askName(String title, String initial) {
		var dialog = new InputDialog(UI.shell(), title, "Name:", initial,
			s -> s == null || s.isBlank() ? "The name cannot be empty" : null);
		return dialog.open() == Window.OK
			? dialog.getValue().strip()
			: null;
	}

	private static class RowLabel extends LabelProvider
		implements ITableLabelProvider {

		@Override
		public Image getColumnImage(Object obj, int col) {
			return col == 0 ? Icon.WIDGETS.get() : null;
		}

		@Override
		public String getColumnText(Object obj, int col) {
			if (!(obj instanceof Row(Widget widget, int files)))
				return null;
			return switch (col) {
				case 0 -> widget.name();
				case 1 -> widget.description();
				case 2 -> Integer.toString(files);
				default -> null;
			};
		}
	}
}
