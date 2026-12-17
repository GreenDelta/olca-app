package org.openlca.app.editors.sd.editor.graph.actions.vardialog;

import org.eclipse.draw2d.geometry.Rectangle;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.forms.FormDialog;
import org.eclipse.ui.forms.IManagedForm;
import org.openlca.app.M;
import org.openlca.app.editors.sd.editor.graph.SdGraphEditor;
import org.openlca.app.editors.sd.editor.graph.edit.VarAddCmd;
import org.openlca.app.editors.sd.editor.graph.edit.VarUpdateCmd;
import org.openlca.app.editors.sd.editor.graph.model.VarNode;
import org.openlca.app.util.Controls;
import org.openlca.app.util.MsgBox;
import org.openlca.app.util.Question;
import org.openlca.app.util.UI;
import org.openlca.commons.Strings;
import org.openlca.sd.model.Auxil;
import org.openlca.sd.model.Id;
import org.openlca.sd.model.Rate;
import org.openlca.sd.model.Stock;
import org.openlca.sd.model.Var;
import org.openlca.sd.model.cells.Cell;
import org.openlca.sd.model.cells.NonNegativeCell;

public class VarEditDialog extends FormDialog {

	private final SdGraphEditor editor;
	private final Var variable;
	private final Var origin;
	private final Rectangle bounds;

	private Text nameText;
	private Text unitText;
	private Button nonNegativeCheck;
	private PanelStack panels;
	private boolean dirty;

	public static void edit(SdGraphEditor editor, Var origin) {
		if (editor == null || origin == null) return;
		new VarEditDialog(editor, origin).open();
	}

	public static void create(
		SdGraphEditor editor, Var variable, Point location
	) {
		var p = location != null ? location : new Point(250, 250);
		create(editor, variable, new Rectangle(p.x - 50, p.y - 25, 80, 50));
	}

	/// Opens the dialog for a new variable, which can be already filled with
	/// data. It is added to the model with the given bounds when the dialog is
	/// confirmed.
	public static void create(
		SdGraphEditor editor, Var variable, Rectangle bounds
	) {
		if (editor == null || variable == null || bounds == null) return;
		new VarEditDialog(editor, variable, bounds).open();
	}

	// Creates the dialog for an existing variable
	private VarEditDialog(SdGraphEditor editor, Var origin) {
		super(UI.shell());
		this.editor = editor;
		this.variable = origin.freshCopy();
		this.origin = origin;
		this.bounds = null;
	}

	// Creates the dialog for a new variable.
	private VarEditDialog(
		SdGraphEditor editor, Var variable, Rectangle bounds
	) {
		super(UI.shell());
		this.editor = editor;
		this.variable = variable;
		this.origin = null;
		this.bounds = bounds;
		this.dirty = true; // because it is a new var
	}

	@Override
	protected void configureShell(Shell newShell) {
		super.configureShell(newShell);
		var title = switch (variable) {
			case Stock _ -> "Stock";
			case Rate _ -> "Flow";
			case Auxil _ -> "Auxiliary";
		};
		newShell.setText(title);
	}

	@Override
	protected Point getInitialSize() {
		return new Point(600, 625);
	}

	@Override
	protected void createFormContent(IManagedForm mForm) {
		var tk = mForm.getToolkit();
		var body = UI.dialogBody(mForm.getForm(), tk);

		var comp = UI.composite(body, tk);
		UI.gridLayout(comp, 2);
		UI.gridData(comp, true, true);

		// note that we register the change listeners only after the
		// widgets are populated with the initial values, so that setting
		// those values does not mark the dialog as dirty.

		nameText = UI.labeledText(comp, tk, M.Name);
		if (variable.name() != null) {
			nameText.setText(variable.name().label());
		}
		nameText.addModifyListener(_ -> setDirty());

		unitText = UI.labeledText(comp, tk, M.Unit);
		Controls.set(unitText, variable.unit());
		unitText.addModifyListener(_ -> setDirty());

		nonNegativeCheck = UI.labeledCheckbox(comp, tk, "Non-negative");
		nonNegativeCheck.setSelection(
			variable.def() instanceof NonNegativeCell);
		Controls.onSelect(nonNegativeCheck, _ -> setDirty());

		if (variable instanceof Stock stock) {
			new StockFlowPanel(editor.graph().model(), stock)
				.render(comp, tk, this::setDirty);
		}

		var context = new EditContext(editor.graph().model(), variable);
		panels = new PanelStack(comp, tk, context);
		panels.setInput(unwrap(variable.def()));
		panels.onChange(this::setDirty);
		mForm.getForm().reflow(true);
	}

	@Override
	protected void createButtonsForButtonBar(Composite parent) {
		createButton(parent, OK, M.OK, true).setEnabled(false);
		createButton(parent, CANCEL, M.Cancel, false);
		checkOk();
	}

	private void setDirty() {
		dirty = true;
		checkOk();
	}

	private void checkOk() {
		var btn = getButton(OK);
		if (btn == null || nameText == null || panels == null) {
			return;
		}
		boolean valid = panels.isValid()
			&& Strings.isNotBlank(nameText.getText());
		btn.setEnabled(dirty && valid);
	}

	@Override
	protected void okPressed() {

		var name = Id.of(nameText.getText());
		if (isDuplicateName(name)) return;

		if (origin != null && !name.equals(origin.name())) {
			var b = Question.ask(
				"Rename variable?",
				"Renaming the variable will also update mathematical expressions " +
					"where it is used. Do you want to rename it?");
			if (!b) return;
		}

		var cell = nonNegativeCheck.getSelection()
			? new NonNegativeCell(panels.getCell())
			: panels.getCell();
		variable.setName(name);
		variable.setUnit(unitText.getText());
		variable.setDef(cell);

		if (origin == null) {
			var node = new VarNode(variable, editor.graph().model());
			node.moveTo(bounds);
			var cmd = new VarAddCmd(editor.graph(), node);
			editor.exec(cmd);
		} else {
			var cmd = new VarUpdateCmd(editor.graph(), origin.name(), variable);
			editor.exec(cmd);
		}
		super.okPressed();
	}

	/// Removes the non-negative wrapper from the given cell. In this dialog, that
	/// property is only controlled by the check-box: the panels work on the plain
	/// cell, which is wrapped again, if required, when the dialog is confirmed.
	private static Cell unwrap(Cell cell) {
		return cell instanceof NonNegativeCell(Cell inner)
			? unwrap(inner)
			: cell;
	}

	private boolean isDuplicateName(Id name) {
		if (origin != null && name.equals(origin.name())) {
			return false;
		}
		var n = editor.graph().getNode(name);
		if (n != null) {
			MsgBox.error(name.label() + " - already defined",
				"A variable with this name is already defined in this model");
			return true;
		}
		return false;
	}
}
