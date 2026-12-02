package org.openlca.app.tools.widgets;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

import org.eclipse.swt.SWT;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorSite;
import org.eclipse.ui.PartInitException;
import org.eclipse.ui.forms.IManagedForm;
import org.eclipse.ui.forms.editor.FormPage;
import org.openlca.app.editors.Editors;
import org.openlca.app.editors.SimpleEditorInput;
import org.openlca.app.editors.SimpleFormEditor;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.util.Actions;
import org.openlca.app.util.Desktop;
import org.openlca.app.util.UI;

/// Shows a widget in the browser of openLCA. The widget is loaded from the
/// URL of a running [WidgetServer]. The static methods of this class can be
/// called from any thread.
public class WidgetEditor extends SimpleFormEditor {

	private static final String ID = "editors.WidgetEditor";

	private Input input;
	private Browser browser;

	/// Opens the given widget, or activates its editor if it is already open.
	public static void open(Widget widget, String url) {
		var input = new Input(widget, url);
		Display.getDefault().asyncExec(() -> Editors.open(input, ID));
	}

	/// Reloads the editors of the widget with the given ID, if open.
	public static void reload(String widgetId) {
		Display.getDefault().asyncExec(() -> forEach(editor -> {
			if (editor.input.widgetId.equals(widgetId)) {
				editor.browser.refresh();
			}
		}));
	}

	/// Returns the IDs of the widgets that are currently open.
	public static Set<String> openWidgetIds() {
		var ids = new HashSet<String>();
		Display.getDefault().syncExec(
			() -> forEach(editor -> ids.add(editor.input.widgetId)));
		return ids;
	}

	private static void forEach(Consumer<WidgetEditor> fn) {
		for (var ref : Editors.getReferences()) {
			if (ref.getEditor(false) instanceof WidgetEditor editor
				&& editor.browser != null
				&& !editor.browser.isDisposed()) {
				fn.accept(editor);
			}
		}
	}

	@Override
	public void init(IEditorSite site, IEditorInput input)
		throws PartInitException {
		super.init(site, input);
		if (!(input instanceof Input widgetInput))
			throw new PartInitException("not a widget: " + input);
		this.input = widgetInput;
		setPartName(input.getName());
		setTitleImage(Icon.MCP.get());
	}

	@Override
	protected FormPage getPage() {
		return new Page();
	}

	private static class Input extends SimpleEditorInput {

		private final String widgetId;
		private final String url;

		Input(Widget widget, String url) {
			super("widget:" + widget.id(), widget.name());
			this.widgetId = widget.id();
			this.url = url;
		}
	}

	private class Page extends FormPage {

		Page() {
			super(WidgetEditor.this, "WidgetEditor.Page", "Widget");
		}

		@Override
		protected void createFormContent(IManagedForm mform) {
			var form = UI.header(mform, input.getName(), Icon.MCP.get());
			var body = form.getBody();
			body.setLayout(new FillLayout());
			browser = new Browser(body, SWT.NONE);
			browser.setJavascriptEnabled(true);
			browser.setUrl(input.url);

			var toolbar = form.getToolBarManager();
			toolbar.add(Actions.create("Reload", Icon.REFRESH.descriptor(),
				() -> browser.refresh()));
			toolbar.add(Actions.create("Open in web browser",
				Icon.MCP.descriptor(), () -> Desktop.browse(input.url)));
			form.updateToolBar();
		}
	}
}
