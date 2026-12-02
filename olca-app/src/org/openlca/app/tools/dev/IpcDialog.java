package org.openlca.app.tools.dev;

import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.ISharedImages;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.forms.FormDialog;
import org.eclipse.ui.forms.IManagedForm;
import org.openlca.app.App;
import org.openlca.app.M;
import org.openlca.app.db.AppDataSync;
import org.openlca.app.db.Database;
import org.openlca.app.db.Libraries;
import org.openlca.app.rcp.Workspace;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.tools.CallTable;
import org.openlca.app.util.Controls;
import org.openlca.app.util.MsgBox;
import org.openlca.app.util.UI;
import org.openlca.core.services.ServerConfig;

/// A dialog for starting and stopping the IPC or gRPC server (see
/// [IpcService]). Like the MCP dialog, the server keeps running when the
/// dialog is closed; when the dialog is opened again, it shows the state of
/// the running server.
public class IpcDialog extends FormDialog {

	private static final int DEFAULT_PORT = 8080;

	private Text portText;
	private Button button;
	private Label statusLabel;
	private Button grpcCheck;
	private Button browserCheck;
	private Button networkCheck;
	private CallTable callTable;
	private IpcService service;

	public static int show() {
		if (Database.get() == null) {
			MsgBox.error(M.NoDatabaseOpened, M.NeedOpenDatabase);
			return Window.CANCEL;
		}
		return new IpcDialog().open();
	}

	private IpcDialog() {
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
		newShell.setText(M.StartIPCServer);
	}

	@Override
	protected Point getInitialSize() {
		return new Point(600, 550);
	}

	@Override
	protected void createFormContent(IManagedForm mForm) {
		var tk = mForm.getToolkit();
		var body = UI.dialogBody(mForm.getForm(), tk);

		// port & start/stop button
		var comp = UI.composite(body, tk);
		UI.gridData(comp, true, false);
		UI.gridLayout(comp, 3);
		portText = UI.labeledText(comp, tk, M.Port);
		portText.setText(Integer.toString(DEFAULT_PORT));
		UI.gridData(portText, true, false);
		button = UI.button(comp, tk, "");
		Controls.onSelect(button, _ -> {
			if (service == null) {
				onStart();
			} else {
				onStop();
			}
		});

		// options; the access options are not used for gRPC
		UI.filler(comp, tk);
		grpcCheck = UI.checkbox(comp, tk, M.StartAsGrpcServiceExperimental);
		UI.filler(comp, tk);
		UI.filler(comp, tk);
		browserCheck = UI.checkbox(comp, tk, "Allow browser access");
		UI.filler(comp, tk);
		UI.filler(comp, tk);
		networkCheck = UI.checkbox(comp, tk, "Share in network");
		UI.filler(comp, tk);
		Controls.onSelect(grpcCheck, _ -> updateState());

		// status
		statusLabel = UI.label(body, tk, "", SWT.WRAP);
		UI.gridData(statusLabel, true, false).widthHint = 500;

		// the IPC calls; not available for gRPC
		UI.label(body, tk, "Calls");
		callTable = new CallTable(body);

		// show the state of an already running server
		service = IpcService.current().orElse(null);
		if (service != null) {
			portText.setText(Integer.toString(service.port()));
			callTable.show(service.history());
		}
		updateState();
	}

	private void onStart() {
		int port;
		try {
			port = Integer.parseInt(portText.getText().strip());
		} catch (NumberFormatException e) {
			MsgBox.error(M.FailedToStartIpcServer,
					"Invalid port: " + portText.getText());
			return;
		}
		var db = Database.get();
		if (db == null) {
			MsgBox.error(M.NoDatabaseOpened, M.NeedOpenDatabase);
			return;
		}

		var builder = ServerConfig.defaultOf(db)
				.withDataDir(Workspace.dataDir())
				.withPort(port)
				.withBrowserAccess(browserCheck.getSelection());
		if (!networkCheck.getSelection()) {
			builder.withHost("127.0.0.1");
		}
		Libraries.readersForCalculation().ifPresent(builder::withLibraries);
		var config = builder.get();
		var sync = new AppDataSync(getShell().getDisplay());
		boolean withGrpc = grpcCheck.getSelection();

		var res = App.exec(M.StartServerDots,
				() -> IpcService.start(config, withGrpc, sync));
		if (res == null) // the error was already reported by App.exec
			return;
		if (res.isError()) {
			MsgBox.error(M.FailedToStartIpcServer, res.error());
			return;
		}
		service = res.value();
		callTable.show(service.history());
		updateState();
	}

	private void onStop() {
		try {
			App.exec(M.StopServerDots, IpcService::stopCurrent);
		} catch (Exception e) {
			MsgBox.error(M.FailedToStopIpcServer, e);
		}
		service = null;
		updateState();
	}

	private void updateState() {
		boolean running = service != null;
		if (running) {
			grpcCheck.setSelection(service.isGrpc());
			browserCheck.setSelection(service.allowsBrowserAccess());
			networkCheck.setSelection(service.isSharedInNetwork());
		}
		portText.setEnabled(!running);
		grpcCheck.setEnabled(!running);
		boolean ipcOptions = !running && !grpcCheck.getSelection();
		browserCheck.setEnabled(ipcOptions);
		networkCheck.setEnabled(ipcOptions);
		button.setImage(running
				? PlatformUI.getWorkbench()
				.getSharedImages()
				.getImage(ISharedImages.IMG_ELCL_STOP)
				: Icon.RUN.get());
		statusLabel.setText(running ? M.StopIPCInfo : M.StartIPCInfo);
		statusLabel.getParent().layout(true, true);
	}

	@Override
	protected void createButtonsForButtonBar(Composite parent) {
		var btn = createButton(parent, IDialogConstants.CLOSE_ID,
				IDialogConstants.CLOSE_LABEL, false);
		Controls.onSelect(btn, _ -> this.close());
	}
}
