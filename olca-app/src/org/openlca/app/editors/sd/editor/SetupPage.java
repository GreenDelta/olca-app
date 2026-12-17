package org.openlca.app.editors.sd.editor;

import java.util.HashSet;
import java.util.Set;

import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.jface.operation.IRunnableWithProgress;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.ui.forms.IManagedForm;
import org.eclipse.ui.forms.editor.FormPage;
import org.eclipse.ui.forms.widgets.FormToolkit;
import org.openlca.app.App;
import org.openlca.app.M;
import org.openlca.app.db.Database;
import org.openlca.app.db.Libraries;
import org.openlca.app.editors.sd.editor.graph.actions.sysdialog.VarBindingDialog;
import org.openlca.app.editors.sd.editor.graph.actions.sysdialog.VarBindingTable;
import org.openlca.app.editors.sd.results.SdResultEditor;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.util.Controls;
import org.openlca.app.util.ErrorReporter;
import org.openlca.app.util.MsgBox;
import org.openlca.app.util.UI;
import org.openlca.app.viewers.combo.ImpactMethodViewer;
import org.openlca.commons.Strings;
import org.openlca.core.database.IDatabase;
import org.openlca.core.database.ImpactMethodDao;
import org.openlca.core.math.SystemCalculator;
import org.openlca.core.model.descriptors.ImpactMethodDescriptor;
import org.openlca.sd.interop.CoupledSimulator;
import org.openlca.sd.interop.Progress;
import org.openlca.sd.model.EntityRef;
import org.openlca.sd.model.SdModel;
import org.openlca.sd.model.SimSpecs;
import org.openlca.sd.model.VarBinding;

class SetupPage extends FormPage {

	private final SdModelEditor editor;
	private final SdModel model;
	private final IDatabase db;
	private final Set<String> impactIds = new HashSet<>();
	private VarBindingTable bindingTable;

	SetupPage(SdModelEditor editor) {
		super(editor, "SdSetupPage", M.CalculationSetup);
		this.editor = editor;
		this.model = editor.model();
		this.db = editor.db();
	}

	@Override
	protected void createFormContent(IManagedForm mForm) {
		var form = UI.header(mForm, "System dynamics model: " + model.name());
		var tk = mForm.getToolkit();
		var body = UI.body(form, tk);
		infoSection(body, tk);
		bindingTable = new VarBindingTable(
			model.lca().paramBindings(), () -> VarBindingDialog.create(model))
			.withActiveCheck(this::isActive)
			.onChange(editor::setDirty)
			.render(body, tk);
	}

	@Override
	public void setActive(boolean active) {
		super.setActive(active);
		// variables could have been renamed or deleted in the model graph
		if (active && bindingTable != null) {
			bindingTable.refresh();
		}
	}

	private boolean isActive(VarBinding binding) {
		return binding.context() == null
			|| impactIds.contains(binding.context().refId());
	}

	private void updateImpactIds(ImpactMethodDescriptor method) {
		impactIds.clear();
		if (method == null)
			return;
		new ImpactMethodDao(db)
			.getCategoryDescriptors(method.id)
			.forEach(d -> impactIds.add(d.refId));
	}

	private void infoSection(Composite body, FormToolkit tk) {
		var comp = UI.formSection(body, tk, M.GeneralInformation);
		UI.gridLayout(comp, 3);

		var nameText = UI.labeledText(comp, tk, M.Name);
		Controls.set(nameText, model.name());
		UI.filler(comp, tk);
		nameText.addModifyListener(_ -> {
			var name = nameText.getText().strip();
			if (!name.isEmpty()) {
				model.setName(name);
				editor.setDirty();
			}
		});

		var specs = specs();
		var unit = Strings.isNotBlank(specs.unit())
			? specs.unit()
			: "";

		var startText = UI.labeledText(comp, tk, "Start time");
		startText.setText(Double.toString(specs.start()));
		UI.label(comp, tk, unit);
		startText.addModifyListener(_ -> {
			try {
				specs().setStart(Double.parseDouble(startText.getText()));
				editor.setDirty();
			} catch (Exception ignored) {
			}
		});

		var endText = UI.labeledText(comp, tk, "Stop time");
		endText.setText(Double.toString(specs.end()));
		UI.label(comp, tk, unit);
		endText.addModifyListener(_ -> {
			try {
				specs().setEnd(Double.parseDouble(endText.getText()));
				editor.setDirty();
			} catch (Exception ignored) {
			}
		});

		var dtText = UI.labeledText(comp, tk, "Δt");
		dtText.setText(Double.toString(specs.dt()));
		UI.label(comp, tk, unit);
		dtText.addModifyListener(_ -> {
			try {
				specs().setDt(Double.parseDouble(dtText.getText()));
				editor.setDirty();
			} catch (Exception ignored) {
			}
		});

		var unitText = UI.labeledText(comp, tk, "Time unit");
		unitText.setText(unit);
		UI.filler(comp, tk);
		unitText.addModifyListener(_ -> {
			specs().setUnit(unitText.getText().strip());
			editor.setDirty();
		});

		createMethodCombo(comp, tk);
		UI.filler(comp, tk);

		UI.filler(comp, tk);
		var regioCheck = UI.checkbox(comp, tk, M.RegionalizedCalculation);
		regioCheck.setSelection(model.lca().withRegionalization());
		Controls.onSelect(regioCheck, _ -> {
			model.lca().withRegionalization(regioCheck.getSelection());
			editor.setDirty();
		});
		UI.filler(comp, tk);

		UI.filler(comp, tk);
		var costCheck = UI.checkbox(comp, tk, M.IncludeCostCalculation);
		costCheck.setSelection(model.lca().withCosts());
		Controls.onSelect(costCheck, _ -> {
			model.lca().withCosts(costCheck.getSelection());
			editor.setDirty();
		});
		UI.filler(comp, tk);

		UI.filler(comp, tk);
		var btn = UI.button(comp, tk, "Run simulation");
		btn.setImage(Icon.RUN.get());
		Controls.onSelect(btn, _ -> runSimulation());
	}

	private SimSpecs specs() {
		var specs = model.simSpecs();
		if (specs == null) {
			specs = new SimSpecs();
			model.setSimSpecs(specs);
		}
		return specs;
	}

	private void createMethodCombo(Composite comp, FormToolkit tk) {
		UI.label(comp, tk, M.ImpactAssessmentMethod);
		var combo = new ImpactMethodViewer(comp);
		combo.setNullText(M.NoneHyphen);
		combo.setNullable(true);
		var methods = new ImpactMethodDao(db)
			.getDescriptors()
			.stream()
			.sorted((m1, m2) -> Strings.compareIgnoreCase(m1.name, m2.name))
			.toList();
		combo.setInput(methods);
		var methodRef = model.lca().impactMethod();
		if (methodRef == null) {
			combo.selectFirst();
		} else {
			methods.stream()
				.filter(m -> methodRef.refId().equals(m.refId))
				.findFirst()
				.ifPresent(method -> {
					combo.select(method);
					updateImpactIds(method);
				});
		}
		combo.addSelectionChangedListener(d -> {
			if (d == null) {
				model.lca().impactMethod(null);
			} else {
				model.lca().impactMethod(EntityRef.of(d));
			}
			updateImpactIds(d);
			if (bindingTable != null) {
				bindingTable.refresh();
			}
			editor.setDirty();
		});
	}

	private void runSimulation() {
		var calculator = new SystemCalculator(Database.get())
			.withSolver(App.getSolver());
		Libraries.readersForCalculation()
			.ifPresent(calculator::withLibraries);

		var simRes = CoupledSimulator.of(
			model, db, calculator);
		if (simRes.isError()) {
			MsgBox.error("Failed to create simulator", simRes.error());
			return;
		}
		var sim = simRes.value();

		try {

			int totalWork = model.simSpecs() != null
				? model.simSpecs().iterationCount()
				: IProgressMonitor.UNKNOWN;

			IRunnableWithProgress runner = monitor -> {
				monitor.beginTask("Running simulation", totalWork);

				sim.run(new Progress() {
					@Override
					public void tick() {
						monitor.worked(1);
					}

					@Override
					public boolean isCanceled() {
						return monitor.isCanceled();
					}
				});
				monitor.done();

				App.execInUI("Open simulation result", () -> {
					var res = sim.getResult();
					if (res.isError()) {
						MsgBox.error("Simulation failed", res.error());
					} else {
						SdResultEditor.open(model.name(), res.value());
					}
				});
			};

			App.exec(runner, true);

		} catch (Exception e) {
			ErrorReporter.on("Failed to run simulation", e);
		}
	}
}
