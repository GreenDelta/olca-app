package org.openlca.app.tools.mcp;

import java.util.List;

import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.ISharedImages;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.forms.FormDialog;
import org.eclipse.ui.forms.IManagedForm;
import org.eclipse.ui.forms.widgets.FormToolkit;
import org.openlca.app.App;
import org.openlca.app.M;
import org.openlca.app.db.AppDataSync;
import org.openlca.app.db.Database;
import org.openlca.app.preferences.FeatureFlag;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.tools.CallTable;
import org.openlca.app.tools.widgets.Widget;
import org.openlca.app.tools.widgets.Widgets;
import org.openlca.app.util.Controls;
import org.openlca.app.util.MsgBox;
import org.openlca.app.util.UI;

/// A dialog for starting and stopping the MCP server. In contrast to the IPC
/// dialog, the server keeps running when the dialog is closed; when the
/// dialog is opened again, it shows the state of the running server.
public class McpDialog extends FormDialog {

	private Text portText;
	private Button button;
	private Text urlText;
	private Button readOnlyCheck;
	/// The selection of the widget for the widget tools; `null` when the
	/// widget tooling is not enabled (see [FeatureFlag#WIDGETS]).
	private Combo widgetCombo;
	private Label statusLabel;
	private CallTable callTable;

	/// The widgets of the combo when the server is not running; the first two
	/// items of the combo are "(none)" and "New widget".
	private List<Widget> widgets = List.of();

	private McpService service;
	private Display display;

	public static int show() {
		if (Database.get() == null) {
			MsgBox.error(M.NoDatabaseOpened, M.NeedOpenDatabase);
			return Window.CANCEL;
		}
		return new McpDialog().open();
	}

	private McpDialog() {
		super(UI.shell());
		setBlockOnOpen(false);
		setShellStyle(SWT.CLOSE
				| SWT.MODELESS
				| SWT.BORDER
				| SWT.TITLE
				| SWT.RESIZE
				| SWT.MIN);
	}

	@Override
	protected void configureShell(Shell newShell) {
		super.configureShell(newShell);
		newShell.setText(M.McpServer);
		newShell.setImage(Icon.MCP.get());
	}

	@Override
	protected Point getInitialSize() {
		return new Point(650, 600);
	}

	@Override
	protected void createFormContent(IManagedForm mForm) {
		var tk = mForm.getToolkit();
		var body = UI.dialogBody(mForm.getForm(), tk);
		display = body.getDisplay();

		// port & start/stop button
		var comp = UI.composite(body, tk);
		UI.gridData(comp, true, false);
		UI.gridLayout(comp, 3);
		portText = UI.labeledText(comp, tk, M.Port);
		portText.setText(Integer.toString(McpService.DEFAULT_PORT));
		UI.gridData(portText, true, false);
		button = UI.button(comp, tk, "");
		Controls.onSelect(button, _ -> {
			if (service == null) {
				onStart();
			} else {
				onStop();
			}
		});

		// URL
		urlText = UI.labeledText(comp, tk, M.URL, SWT.READ_ONLY);
		UI.filler(comp, tk);

		// options
		UI.filler(comp, tk);
		readOnlyCheck = UI.checkbox(comp, tk, "Read-only");
		Controls.onSelect(readOnlyCheck, _ -> updateState());
		UI.filler(comp, tk);
		if (FeatureFlag.WIDGETS.isEnabled()) {
			createWidgetCombo(comp, tk);
		}

		// status
		statusLabel = UI.label(body, tk, "", SWT.WRAP);
		UI.gridData(statusLabel, true, false).widthHint = 500;

		// tool calls; the table fills the remaining space of the dialog and
		// scrolls itself, instead of growing the form
		UI.label(body, tk, M.ToolCalls);
		callTable = new CallTable(body);

		// show the state of an already running server
		service = McpService.current().orElse(null);
		if (service != null) {
			portText.setText(Integer.toString(service.port()));
			callTable.show(service.history());
		}
		updateState();
	}

	private void createWidgetCombo(Composite comp, FormToolkit tk) {
		widgetCombo = UI.labeledCombo(comp, tk, "Widget");
		UI.filler(comp, tk);
		UI.filler(comp, tk);
		var info = UI.label(comp, tk, "Widgets have full access to the "
				+ "database: code that the agent writes into a widget can read and "
				+ "change data. Thus, widgets cannot be selected in read-only mode.",
				SWT.WRAP);
		UI.gridData(info, true, false).widthHint = 400;
		UI.filler(comp, tk);
	}

	private void onStart() {
		int port;
		try {
			port = Integer.parseInt(portText.getText().strip());
		} catch (NumberFormatException e) {
			MsgBox.error(M.FailedToStartMcpServer,
					"Invalid port: " + portText.getText());
			return;
		}
		var db = Database.get();
		if (db == null) {
			MsgBox.error(M.NoDatabaseOpened, M.NeedOpenDatabase);
			return;
		}
		var sync = new AppDataSync(display);
		boolean readOnly = readOnlyCheck.getSelection();

		// a new widget is created before the server is started and deleted
		// again when the server cannot be started
		int idx = widgetCombo != null ? widgetCombo.getSelectionIndex() : 0;
		Widget widget = null;
		if (idx == 1) {
			var created = Widgets.create("New widget");
			if (created.isError()) {
				MsgBox.error("Failed to create widget", created.error());
				return;
			}
			widget = created.value();
		} else if (idx > 1) {
			widget = widgets.get(idx - 2);
		}

		var selected = widget;
		var res = App.exec(M.StartServerDots,
				() -> McpService.of(db)
						.withPort(port)
						.withSync(sync)
						.withReadOnly(readOnly)
						.withWidget(selected)
						.start());
		if (res == null || res.isError()) {
			if (idx == 1) {
				Widgets.delete(selected.id());
			}
			// a null value means that the error was already reported
			if (res != null) {
				MsgBox.error(M.FailedToStartMcpServer, res.error());
			}
			return;
		}
		service = res.value();
		callTable.show(service.history());
		updateState();
	}

	private void onStop() {
		try {
			App.exec(M.StopServerDots, McpService::stopCurrent);
		} catch (Exception e) {
			MsgBox.error(M.FailedToStopMcpServer, e);
		}
		service = null;
		updateState();
	}

	private void updateState() {
		boolean running = service != null;
		portText.setEnabled(!running);
		if (running) {
			readOnlyCheck.setSelection(service.isReadOnly());
		}
		readOnlyCheck.setEnabled(!running);
		updateWidgetCombo();
		button.setImage(running
				? PlatformUI.getWorkbench()
				.getSharedImages()
				.getImage(ISharedImages.IMG_ELCL_STOP)
				: Icon.RUN.get());
		statusLabel.setText(running ? M.StopMcpInfo : M.StartMcpInfo);
		urlText.setText(running ? service.url() : "");
		statusLabel.getParent().layout(true, true);
	}

	/// Shows the widget of a running server, or the widgets that can be
	/// selected otherwise; no widget can be selected in read-only mode.
	private void updateWidgetCombo() {
		if (widgetCombo == null)
			return;
		if (service != null) {
			var name = service.widgetId()
					.map(id -> Widgets.get(id).map(Widget::name).orElse(id))
					.orElse("(none)");
			widgets = List.of();
			widgetCombo.setItems(name);
			widgetCombo.select(0);
			widgetCombo.setEnabled(false);
			return;
		}
		boolean readOnly = readOnlyCheck.getSelection();
		int idx = readOnly ? 0 : Math.max(0, widgetCombo.getSelectionIndex());
		widgets = Widgets.all();
		var items = new String[widgets.size() + 2];
		items[0] = "(none)";
		items[1] = "New widget";
		for (int i = 0; i < widgets.size(); i++) {
			items[i + 2] = widgets.get(i).name();
		}
		widgetCombo.setItems(items);
		widgetCombo.select(Math.min(idx, items.length - 1));
		widgetCombo.setEnabled(!readOnly);
	}

	@Override
	protected void createButtonsForButtonBar(Composite parent) {
		var btn = createButton(parent, IDialogConstants.CLOSE_ID,
				IDialogConstants.CLOSE_LABEL, false);
		Controls.onSelect(btn, _ -> this.close());
	}
}
