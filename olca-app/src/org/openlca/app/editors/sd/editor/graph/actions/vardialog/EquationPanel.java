package org.openlca.app.editors.sd.editor.graph.actions.vardialog;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.ui.forms.widgets.FormToolkit;
import org.openlca.commons.Strings;
import org.openlca.sd.model.cells.Cell;

final class EquationPanel extends Panel {

	private final StyledText text;

	EquationPanel(Composite parent, FormToolkit tk, EditContext context) {
		super(parent, tk, context);
		text = createEquationText(SWT.DEFAULT);
	}

	@Override
	public boolean isValid() {
		return text != null && Strings.isNotBlank(text.getText());
	}

	@Override
	public void setInput(Cell cell) {
		text.setText(eqnOf(cell));
	}

	@Override
	public Cell getCell() {
		return Cell.of(text.getText());
	}
}
