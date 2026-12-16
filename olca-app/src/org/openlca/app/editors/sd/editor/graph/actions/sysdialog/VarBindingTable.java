package org.openlca.app.editors.sd.editor.graph.actions.sysdialog;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.eclipse.jface.viewers.BaseLabelProvider;
import org.eclipse.jface.viewers.ITableColorProvider;
import org.eclipse.jface.viewers.ITableLabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.ui.forms.widgets.FormToolkit;
import org.openlca.app.M;
import org.openlca.app.rcp.images.Icon;
import org.openlca.app.util.Actions;
import org.openlca.app.util.Colors;
import org.openlca.app.util.UI;
import org.openlca.app.viewers.Viewers;
import org.openlca.app.viewers.tables.Tables;
import org.openlca.sd.model.VarBinding;

/// A section with a table for editing a list of parameter bindings. The given
/// list is directly modified.
public class VarBindingTable {

	private final List<VarBinding> bindings;
	private final Supplier<Optional<VarBinding>> creator;
	private Runnable onChange;
	private Predicate<VarBinding> activeCheck;
	private TableViewer table;

	/// Creates a table for the given bindings. The creator is called when the
	/// user wants to add a new binding.
	public VarBindingTable(
		List<VarBinding> bindings, Supplier<Optional<VarBinding>> creator
	) {
		this.bindings = bindings;
		this.creator = creator;
	}

	public VarBindingTable onChange(Runnable fn) {
		this.onChange = fn;
		return this;
	}

	/// Bindings that do not match the given check are displayed as inactive,
	/// because their impact category is not part of the LCIA method.
	public VarBindingTable withActiveCheck(Predicate<VarBinding> check) {
		this.activeCheck = check;
		return this;
	}

	public VarBindingTable render(Composite body, FormToolkit tk) {
		var section = UI.section(body, tk, "Parameter bindings");
		UI.gridData(section, true, true);
		var comp = UI.sectionClient(section, tk, 1);

		table = Tables.createViewer(
			comp, "Model variable", M.Parameter, M.Context);
		Tables.bindColumnWidths2(table, 0.35, 0.3, 0.35);
		var gd = UI.gridData(table.getTable(), true, true);
		gd.heightHint = 100;
		gd.widthHint = 1;
		table.setLabelProvider(new BindingLabel());
		table.setInput(bindings);

		var onAdd = Actions.create(
			"Add parameter binding", Icon.ADD.descriptor(), this::add);
		var onDel = Actions.create(
			"Remove parameter binding", Icon.DELETE.descriptor(), this::delete);
		Actions.bind(table, onAdd, onDel);
		Actions.bind(section, onAdd, onDel);
		return this;
	}

	public void refresh() {
		if (table != null && !table.getTable().isDisposed()) {
			table.setInput(bindings);
		}
	}

	private void add() {
		creator.get().ifPresent(binding -> {
			bindings.add(binding);
			fireChanged();
		});
	}

	private void delete() {
		List<VarBinding> selected = Viewers.getAllSelected(table);
		if (selected.isEmpty())
			return;
		bindings.removeAll(selected);
		fireChanged();
	}

	private void fireChanged() {
		refresh();
		if (onChange != null) {
			onChange.run();
		}
	}

	private boolean isActive(VarBinding binding) {
		return activeCheck == null || activeCheck.test(binding);
	}

	private class BindingLabel extends BaseLabelProvider
		implements ITableLabelProvider, ITableColorProvider {

		@Override
		public String getColumnText(Object obj, int col) {
			if (!(obj instanceof VarBinding vb))
				return "";
			return switch (col) {
				case 0 -> vb.varId() != null ? vb.varId().label() : "";
				case 1 -> vb.parameter() != null ? vb.parameter() : "";
				case 2 -> contextOf(vb);
				default -> "";
			};
		}

		private String contextOf(VarBinding vb) {
			if (vb.context() == null)
				return M.GlobalParameter;
			var name = vb.context().name() != null
				? vb.context().name()
				: "?";
			return isActive(vb)
				? name
				: name + " (not in the selected LCIA method)";
		}

		@Override
		public Image getColumnImage(Object obj, int col) {
			return col < 2 ? Icon.FORMULA.get() : null;
		}

		@Override
		public Color getForeground(Object obj, int col) {
			return obj instanceof VarBinding vb && !isActive(vb)
				? Colors.gray()
				: null;
		}

		@Override
		public Color getBackground(Object obj, int col) {
			return null;
		}
	}
}
