package org.openlca.app.tools.widgets;

import java.util.Optional;

import org.eclipse.jface.dialogs.MessageDialog;
import org.openlca.app.components.FileChooser;
import org.openlca.app.tools.widgets.WidgetArchive.LibraryState;
import org.openlca.app.util.MsgBox;
import org.openlca.app.util.UI;
import org.openlca.commons.Strings;

/// Imports a widget from a zip file in the user interface. Before the import,
/// the user sees what is imported and if the libraries were modified, and,
/// if the widget already exists, can replace it or import it as a copy.
class WidgetImport {

	private enum Choice {
		IMPORT, REPLACE, COPY, CANCEL
	}

	/// Runs the import and returns the imported widget, or an empty value if
	/// the import was cancelled or failed; errors are shown to the user.
	static Optional<Widget> run() {
		var file = FileChooser.open("*.zip");
		if (file == null)
			return Optional.empty();
		var pack = WidgetArchive.read(file);
		if (pack.isError()) {
			MsgBox.error("Failed to import widget", pack.error());
			return Optional.empty();
		}

		var choice = ask(pack.value());
		if (choice == Choice.CANCEL)
			return Optional.empty();
		if (choice == Choice.REPLACE) {
			WidgetEditor.close(pack.value().widget().id());
		}
		var res = WidgetArchive.importOf(pack.value(), choice == Choice.COPY);
		if (res.isError()) {
			MsgBox.error("Failed to import widget", res.error());
			return Optional.empty();
		}
		return Optional.of(res.value());
	}

	private static Choice ask(WidgetArchive.Package pack) {
		var checks = pack.checkLibraries();
		boolean modified = checks.stream()
			.anyMatch(check -> check.state() != LibraryState.OK);
		var widget = pack.widget();

		var text = new StringBuilder()
			.append("Name: ").append(widget.name()).append('\n');
		if (Strings.isNotBlank(widget.description())) {
			text.append("Description: ").append(widget.description()).append('\n');
		}
		text.append("Files: ").append(pack.files().size()).append("\n\n");

		text.append("Libraries:");
		if (checks.isEmpty()) {
			text.append(" none");
		}
		for (var check : checks) {
			var lib = check.library();
			text.append("\n  ").append(check.state()).append(": ")
				.append(lib.path()).append(" (").append(lib.url()).append(')');
		}
		if (modified) {
			text.append("\n\nSome libraries are missing or were modified after "
				+ "they were downloaded.");
		}
		if (pack.exists()) {
			text.append("\n\nA widget with the same ID already exists. You can "
				+ "replace it or import the widget as a copy.");
		}
		text.append("\n\nWidgets run JavaScript with access to your database. "
			+ "Only import widgets from sources you trust.");

		int kind = modified ? MessageDialog.WARNING : MessageDialog.QUESTION;
		if (pack.exists()) {
			int idx = new MessageDialog(UI.shell(), "Import widget", null,
				text.toString(), kind, 2, "Replace", "Import as copy", "Cancel")
				.open();
			return switch (idx) {
				case 0 -> Choice.REPLACE;
				case 1 -> Choice.COPY;
				default -> Choice.CANCEL;
			};
		}
		int idx = new MessageDialog(UI.shell(), "Import widget", null,
			text.toString(), kind, 1, "Import", "Cancel")
			.open();
		return idx == 0 ? Choice.IMPORT : Choice.CANCEL;
	}
}
