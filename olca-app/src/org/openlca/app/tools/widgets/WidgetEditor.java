package org.openlca.app.tools.widgets;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.swt.SWT;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorSite;
import org.eclipse.ui.PartInitException;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.forms.IManagedForm;
import org.eclipse.ui.forms.editor.FormPage;
import org.openlca.app.editors.Editors;
import org.openlca.app.editors.SimpleEditorInput;
import org.openlca.app.editors.SimpleFormEditor;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.util.Actions;
import org.openlca.app.util.Desktop;
import org.openlca.app.util.UI;

/// Shows a widget in the browser of openLCA. The widget is loaded from the URL
/// of a running [WidgetServer]. There is at most one editor per widget. The
/// static methods of this class can be called from any thread; they do not wait
/// for the UI thread.
public class WidgetEditor extends SimpleFormEditor {

	private static final String ID = "editors.WidgetEditor";

	/// The IDs of the widgets with an open editor. This set is maintained by the
	/// editors, so that server threads can read it without waiting for the UI
	/// thread.
	private static final Set<String> openIds = ConcurrentHashMap.newKeySet();

	private Input input;
	private Browser browser;

	/// The current URL of the widget; it changes when the widget is opened
	/// again from a server with another port.
	private String url;

	/// Opens the given widget with the given URL. If the widget is already
	/// open, its editor loads that URL and is activated.
	public static void open(Widget widget, String url) {
		inUI(() -> {
			var editor = find(widget.id());
			if (editor == null) {
				Editors.open(new Input(widget, url), ID);
				return;
			}
			editor.load(url);
			editor.getSite().getPage().activate(editor);
		});
	}

	/// Reloads the editor of the widget with the given ID, if open.
	public static void reload(String widgetId) {
		inUI(() -> {
			var editor = find(widgetId);
			if (editor != null) {
				editor.refresh();
			}
		});
	}

	/// Closes the editor of the widget with the given ID, if open, e.g. when
	/// the widget is deleted.
	public static void close(String widgetId) {
		inUI(() -> {
			var editor = find(widgetId);
			if (editor != null) {
				editor.close(false);
			}
		});
	}

	/// Updates the title of the editor of the given widget, if open.
	public static void renamed(Widget widget) {
		inUI(() -> {
			var editor = find(widget.id());
			if (editor != null) {
				editor.setPartName(widget.name());
			}
		});
	}

	/// Closes all widget editors, e.g. when the widget server is stopped.
	public static void closeAll() {
		inUI(() -> {
			for (var ref : Editors.getReferences()) {
				if (ref.getEditor(false) instanceof WidgetEditor) {
					Editors.close(ref);
				}
			}
		});
	}

	/// Returns the IDs of the widgets that are currently open.
	public static Set<String> openWidgetIds() {
		return Set.copyOf(openIds);
	}

	private static WidgetEditor find(String widgetId) {
		for (var ref : Editors.getReferences()) {
			if (ref.getEditor(false) instanceof WidgetEditor editor
				&& editor.input.widgetId.equals(widgetId))
				return editor;
		}
		return null;
	}

	/// Runs the given function asynchronously in the UI thread. We do not use
	/// `Display.getDefault()`, as it would create a new display in the calling
	/// thread when the application is already closed.
	private static void inUI(Runnable fn) {
		if (!PlatformUI.isWorkbenchRunning())
			return;
		var display = PlatformUI.getWorkbench().getDisplay();
		if (!display.isDisposed()) {
			display.asyncExec(fn);
		}
	}

	@Override
	public void init(IEditorSite site, IEditorInput input)
		throws PartInitException {
		super.init(site, input);
		if (!(input instanceof Input widgetInput))
			throw new PartInitException("not a widget: " + input);
		this.input = widgetInput;
		this.url = widgetInput.url;
		openIds.add(widgetInput.widgetId);
		setPartName(input.getName());
		setTitleImage(Icon.WIDGETS.get());
	}

	@Override
	public void dispose() {
		if (input != null) {
			openIds.remove(input.widgetId);
		}
		super.dispose();
	}

	@Override
	protected FormPage getPage() {
		return new Page();
	}

	/// Loads the given URL into the browser.
	private void load(String url) {
		this.url = url;
		if (browser != null && !browser.isDisposed()) {
			browser.setUrl(url);
		}
	}

	/// Reloads the current page of the browser, which can be another page of
	/// the widget than its start page.
	private void refresh() {
		if (browser != null && !browser.isDisposed()) {
			browser.refresh();
		}
	}

	/// The input of a widget editor. Inputs are equal when they have the same
	/// widget ID (see [SimpleEditorInput]); the URL is only the initial URL of
	/// a new editor.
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
			var form = UI.header(mform, input.getName(), Icon.WIDGETS.get());
			var body = form.getBody();
			body.setLayout(new FillLayout());
			browser = new Browser(body, SWT.NONE);
			browser.setJavascriptEnabled(true);
			browser.setUrl(url);

			var toolbar = form.getToolBarManager();
			toolbar.add(Actions.create("Reload", Icon.REFRESH.descriptor(),
				WidgetEditor.this::refresh));
			toolbar.add(Actions.create("Open in web browser",
				Icon.BROWSER.descriptor(), () -> Desktop.browse(url)));
			form.updateToolBar();
		}
	}
}
