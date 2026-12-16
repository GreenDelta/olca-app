package org.openlca.app.editors.sd.editor.graph.actions.sysdialog;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.BaseLabelProvider;
import org.eclipse.jface.viewers.ITableLabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.forms.FormDialog;
import org.eclipse.ui.forms.IManagedForm;
import org.eclipse.ui.forms.widgets.FormToolkit;
import org.openlca.app.M;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.util.ErrorReporter;
import org.openlca.app.util.UI;
import org.openlca.app.viewers.Viewers;
import org.openlca.commons.Strings;
import org.openlca.sd.model.Id;
import org.openlca.sd.model.SdModel;
import org.openlca.sd.model.SystemBinding;
import org.openlca.sd.model.VarBinding;

public class VarBindingDialog extends FormDialog {

	private Id selectedVarId;
	private BindableParam selectedParam;
	private VarBinding result;

	private final SdModel model;
	private final List<BindableParam> params;

	private TableViewer paramsTable;

	/// Creates a binding of a parameter for a single product system.
	public static Optional<VarBinding> create(
		SdModel model, SystemBinding binding
	) {
		return open(model, binding.varBindings(), () -> BindableParam.of(binding));
	}

	/// Creates a binding of a parameter for all product systems of the model.
	public static Optional<VarBinding> create(SdModel model) {
		return open(
			model, model.lca().paramBindings(), () -> BindableParam.of(model));
	}

	private static Optional<VarBinding> open(
		SdModel model,
		List<VarBinding> existing,
		Supplier<List<BindableParam>> params
	) {
		try {
			var free = params.get()
				.stream()
				.filter(p -> !p.isBoundIn(existing))
				.toList();
			var dialog = new VarBindingDialog(model, free);
			return dialog.open() == OK
				? Optional.ofNullable(dialog.result)
				: Optional.empty();
		} catch (Exception e) {
			ErrorReporter.on("Failed to create binding dialog", e);
			return Optional.empty();
		}
	}

	private VarBindingDialog(SdModel model, List<BindableParam> params) {
		super(UI.shell());
		this.model = model;
		this.params = params;
	}

	@Override
	protected void configureShell(Shell newShell) {
		super.configureShell(newShell);
		newShell.setText("Variable binding");
	}

	@Override
	protected Point getInitialSize() {
		return new Point(800, 600);
	}

	@Override
	protected void createFormContent(IManagedForm mForm) {
		var tk = mForm.getToolkit();
		var body = UI.dialogBody(mForm.getForm(), tk);
		UI.gridLayout(body, 2, 10, 0);
		createVarsSection(body, tk);
		createParamsSection(body, tk);
		checkOk();
	}

	private void createVarsSection(Composite body, FormToolkit tk) {
		var comp = tk.createComposite(body);
		UI.gridData(comp, true, true);
		UI.gridLayout(comp, 1);
		UI.label(comp, tk, "Model variable");
		var panel = new VarPanel(model, comp, tk);
		panel.onSelect(id -> {
			selectedVarId = id;
			checkOk();
		});
	}

	private void createParamsSection(Composite body, FormToolkit tk) {
		var comp = tk.createComposite(body);
		UI.gridData(comp, true, true);
		UI.gridLayout(comp, 1);

		UI.label(comp, tk, M.Parameter);

		var paramsFilter = UI.searchText(comp, tk);
		UI.gridData(paramsFilter, true, false);
		paramsFilter.setMessage("Search");
		paramsFilter.addModifyListener(
			e -> filterParameters(paramsFilter.getText()));

		paramsTable = new TableViewer(
			comp, SWT.BORDER | SWT.SINGLE | SWT.FULL_SELECTION);
		var gd = UI.gridData(paramsTable.getControl(), true, true);
		gd.heightHint = 1;
		gd.widthHint = 1;
		paramsTable.setContentProvider(ArrayContentProvider.getInstance());
		paramsTable.setLabelProvider(new ParamLabel());
		paramsTable.setInput(params);

		paramsTable.addSelectionChangedListener(e -> {
			var selected = Viewers.getFirstSelected(paramsTable);
			if (selected instanceof BindableParam param) {
				selectedParam = param;
				checkOk();
			}
		});
	}

	private void filterParameters(String text) {
		if (Strings.isBlank(text)) {
			paramsTable.setInput(params);
			return;
		}
		var f = text.strip().toLowerCase();
		Predicate<BindableParam> matcher = p ->
			p.name().toLowerCase().contains(f);

		// remove the selection if it does not match the filter
		if (selectedParam != null && !matcher.test(selectedParam)) {
			selectedParam = null;
			checkOk();
		}

		var filtered = params.stream()
			.filter(matcher)
			.toList();
		paramsTable.setInput(filtered);
	}

	private void checkOk() {
		var ok = selectedVarId != null && selectedParam != null;
		var btn = getButton(IDialogConstants.OK_ID);
		if (btn != null) {
			btn.setEnabled(ok);
		}
	}

	@Override
	protected void okPressed() {
		if (selectedVarId == null || selectedParam == null)
			return;
		result = selectedParam.bind(selectedVarId);
		super.okPressed();
	}

	private static class ParamLabel extends BaseLabelProvider
		implements ITableLabelProvider {

		@Override
		public Image getColumnImage(Object obj, int col) {
			return Icon.FORMULA.get();
		}

		@Override
		public String getColumnText(Object obj, int col) {
			return obj instanceof BindableParam p
				? p.name() + " (" + p.contextName() + ")"
				: "";
		}
	}
}
