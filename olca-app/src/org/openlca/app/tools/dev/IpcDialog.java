package org.openlca.app.tools.dev;

import java.util.function.Consumer;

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
import org.openlca.ipc.RpcCallEvent;
import org.openlca.ipc.Server;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class IpcDialog extends FormDialog {

	private final Logger log = LoggerFactory.getLogger(getClass());

	private Text portText;
	private Button button;
	private Label statusLabel;
	private Button grpcCheck;
	private Button browserCheck;
	private Button networkCheck;
	private CallTable callTable;

	private final Consumer<RpcCallEvent> callListener = this::onCall;
	private Server server;
	private org.openlca.proto.io.server.Server grpcServer;

	public static int show() {
		if (Database.get() == null) {
			MsgBox.error(M.NoDatabaseOpened, M.NeedOpenDatabase);
			return Window.CANCEL;
		}
		return new IpcDialog().open();
	}

	public IpcDialog() {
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
		var body = UI.dialogBody(mForm.getForm(), mForm.getToolkit());

		// port text
		var comp = UI.composite(body, tk);
		UI.gridData(comp, true, false);
		UI.gridLayout(comp, 3);
		portText = UI.labeledText(comp, tk, M.Port);
		portText.setText("8080");
		UI.gridData(portText, true, false);

		// start-stop button
		button = UI.button(comp, tk, "");
		button.setImage(Icon.RUN.get());
		Controls.onSelect(button, _ -> {
			if (server == null && grpcServer == null) {
				onStart();
			} else {
				onStop();
			}
		});
		UI.filler(comp, tk);
		grpcCheck = UI.button(comp, tk, M.StartAsGrpcServiceExperimental,
				SWT.CHECK);
		UI.filler(comp, tk);

		// access options of the IPC server
		UI.filler(comp, tk);
		browserCheck = UI.checkbox(comp, tk, "Allow browser access");
		UI.filler(comp, tk);
		UI.filler(comp, tk);
		networkCheck = UI.checkbox(comp, tk, "Share in network");
		UI.filler(comp, tk);
		Controls.onSelect(grpcCheck, _ -> setOptionsEnabled(true));

		// status text
		statusLabel = UI.label(body, tk, M.StartIPCInfo, SWT.WRAP);
		UI.gridData(statusLabel, true, false).widthHint = 500;

		// the IPC calls; not available for gRPC
		UI.label(body, tk, "Calls");
		callTable = new CallTable(body);
	}

	private void onStart() {
		try {
			int port = Integer.parseInt(portText.getText());
			var builder = ServerConfig.defaultOf(Database.get())
					.withDataDir(Workspace.dataDir())
					.withPort(port)
					.withBrowserAccess(browserCheck.getSelection());
			if (!networkCheck.getSelection()) {
				builder.withHost("127.0.0.1");
			}
			Libraries.readersForCalculation().ifPresent(builder::withLibraries);
			var config = builder.get();
			if (grpcCheck.getSelection()) {
				grpcServer = new org.openlca.proto.io.server.Server(config);
				new Thread(() -> grpcServer.start()).start();
			} else {
				var sync = new AppDataSync(getShell().getDisplay());
				var ipc = new Server(config).withDefaultHandlers(sync);
				var res = App.exec(M.StartServerDots, ipc::start);
				if (res == null || res.isError()) {
					// a `null` result was already reported by App.exec
					if (res != null) {
						MsgBox.error(M.FailedToStartIpcServer, res.error());
					}
					ipc.stop(); // also disposes the configuration
					return;
				}
				server = ipc;
				callTable.clear();
				ipc.dispatcher().addListener(callListener);
			}
			log.info("Started IPC server @{}", port);
			portText.setEnabled(false);
			var image = PlatformUI.getWorkbench()
					.getSharedImages()
					.getImage(ISharedImages.IMG_ELCL_STOP);
			button.setImage(image);
			grpcCheck.setEnabled(false);
			setOptionsEnabled(false);
			statusLabel.setText(M.StopIPCInfo);
			statusLabel.getParent().requestLayout();
		} catch (Exception e) {
			MsgBox.error(M.FailedToStartIpcServer, e);
		}
	}

	/// Enables or disables the access options of the IPC server. They are
	/// disabled while a server is running, and they are not used for gRPC.
	private void setOptionsEnabled(boolean enabled) {
		boolean ipc = enabled && !grpcCheck.getSelection();
		browserCheck.setEnabled(ipc);
		networkCheck.setEnabled(ipc);
	}

	/// Called from the server threads; the table updates itself in the UI
	/// thread.
	private void onCall(RpcCallEvent call) {
		callTable.add(call.time(), call.method(), call.isError(), call.millis());
	}

	private void onStop() {
		try {
			App.exec(
					M.StopServerDots,
					() -> {
						if (server != null) {
							server.stop();
						}
						if (grpcServer != null) {
							grpcServer.stop();
						}
						server = null;
						grpcServer = null;
					},
					() -> {
						log.info("Stopped IPC server");
						portText.setEnabled(true);
						button.setImage(Icon.RUN.get());
						grpcCheck.setEnabled(true);
						setOptionsEnabled(true);
						statusLabel.setText(M.StartIPCInfo);
						statusLabel.getParent().requestLayout();
					});
		} catch (Exception e) {
			MsgBox.error(M.FailedToStopIpcServer, e);
		}
	}

	@Override
	public boolean close() {
		try {
			if (server != null) {
				server.stop();
			}
			if (grpcServer != null) {
				grpcServer.stop();
			}
			log.info("stopped the IPC server");
		} catch (Exception e) {
			log.error("Failed to stop IPC server", e);
		}

		return super.close();
	}

	@Override
	protected void createButtonsForButtonBar(Composite parent) {
		var btn = createButton(parent, IDialogConstants.CLOSE_ID,
				IDialogConstants.CLOSE_LABEL, false);
		Controls.onSelect(btn, _ -> this.close());
	}

}
