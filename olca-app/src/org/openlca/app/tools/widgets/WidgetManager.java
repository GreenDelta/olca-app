package org.openlca.app.tools.widgets;

import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorSite;
import org.eclipse.ui.PartInitException;
import org.eclipse.ui.forms.editor.FormPage;
import org.openlca.app.editors.Editors;
import org.openlca.app.editors.SimpleEditorInput;
import org.openlca.app.editors.SimpleFormEditor;
import org.openlca.app.rcp.images.Icon;

/// An editor for managing the widgets of the workspace: they can be opened,
/// created, renamed, deleted, exported, and imported.
public class WidgetManager extends SimpleFormEditor {

	private static final String ID = "WidgetManager";

	public static void open() {
		Editors.open(new SimpleEditorInput(ID, "Widgets"), ID);
	}

	@Override
	public void init(IEditorSite site, IEditorInput input)
		throws PartInitException {
		super.init(site, input);
		setTitleImage(Icon.WIDGETS.get());
	}

	@Override
	protected FormPage getPage() {
		return new WidgetManagerPage(this);
	}
}
