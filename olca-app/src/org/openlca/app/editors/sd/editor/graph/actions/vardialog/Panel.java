package org.openlca.app.editors.sd.editor.graph.actions.vardialog;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.ui.forms.widgets.FormToolkit;
import org.openlca.app.util.UI;
import org.openlca.sd.model.LookupFunc;
import org.openlca.sd.model.Tensor;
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
	private final FormToolkit tk;
	private final EditContext context;
	private Runnable onChange;

	Panel(Composite parent, FormToolkit tk, EditContext context) {
		this.tk = tk;
		this.context = context;
		composite = UI.composite(parent, tk);
		UI.gridLayout(composite, 1, 5, 0);
		UI.gridData(composite, true, true);
	}

	/// Creates the text field for the equation of this panel. With
	/// `SWT.DEFAULT` as height, it fills the available space.
	final StyledText createEquationText(int height) {
		var text = new StyledText(composite, SWT.BORDER | SWT.MULTI | SWT.WRAP);
		tk.adapt(text);
		var gd = UI.gridData(text, true, height == SWT.DEFAULT);
		gd.heightHint = height;
		// avoid horizontal growing
		// https://bugs.eclipse.org/bugs/show_bug.cgi?id=215997
		gd.widthHint = 1;

		EquationStyler.on(text, context.model());
		EquationProposals.on(text, context);
		text.addModifyListener(_ -> fireChanged());
		return text;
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
