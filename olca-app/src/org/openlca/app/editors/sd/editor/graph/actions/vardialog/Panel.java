package org.openlca.app.editors.sd.editor.graph.actions.vardialog;

import org.eclipse.swt.widgets.Composite;
import org.openlca.sd.model.LookupFunc;
import org.openlca.sd.model.Tensor;
import org.openlca.sd.model.cells.BoolCell;
import org.openlca.sd.model.cells.Cell;
import org.openlca.sd.model.cells.EmptyCell;
import org.openlca.sd.model.cells.EqnCell;
import org.openlca.sd.model.cells.LookupCell;
import org.openlca.sd.model.cells.LookupEqnCell;
import org.openlca.sd.model.cells.NonNegativeCell;
import org.openlca.sd.model.cells.NumCell;
import org.openlca.sd.model.cells.TensorCell;
import org.openlca.sd.model.cells.TensorEqnCell;


sealed abstract class Panel permits EquationPanel, LookupPanel, TensorPanel {

	private final Composite composite;
	private Runnable onChange;

	Panel(Composite composite) {
		this.composite = composite;
	}

	final Composite composite() {
		return composite;
	}

	void onChange(Runnable onChange) {
		this.onChange = onChange;
	}

	void fireChanged() {
		if (onChange != null) {
			onChange.run();
		}
	}

	abstract boolean isValid();

	/// Sets the cell that should be edited in this panel. This is never a
	/// `NonNegativeCell`; the `VarEditDialog` handles that property and unwraps
	/// such cells before. Elements of a tensor can be non-negative cells though.
	abstract void setInput(Cell cell);

	/// Returns the edited cell. Panels should not wrap it into a
	/// `NonNegativeCell`, this is done in the `VarEditDialog` when required.
	abstract Cell getCell();

	String eqnOf(Cell cell) {
		return switch (cell) {
			case BoolCell(boolean b) -> Boolean.toString(b);
			case EmptyCell ignore -> "";
			case EqnCell(String eqn) -> eqn != null ? eqn : "";
			case LookupCell ignore -> "";
			case LookupEqnCell(String eqn, LookupFunc ignore) -> eqn != null ? eqn : "";
			case NonNegativeCell(Cell value) -> eqnOf(value);
			case NumCell(double num) -> Double.toString(num);
			case TensorCell ignore -> "";
			case TensorEqnCell(Cell eqn, Tensor ignore) -> eqnOf(eqn);
			case null -> "";
		};
	}
}
