package org.openlca.app.editors.sd.editor.graph.actions;

import java.util.ArrayList;

import org.eclipse.draw2d.geometry.Rectangle;
import org.eclipse.gef.ui.actions.SelectionAction;
import org.openlca.app.editors.sd.editor.graph.SdGraphEditor;
import org.openlca.app.editors.sd.editor.graph.actions.vardialog.VarEditDialog;
import org.openlca.app.editors.sd.editor.graph.edit.VarPart;
import org.openlca.app.editors.sd.editor.graph.model.SdGraph;
import org.openlca.app.editors.sd.editor.graph.model.VarNode;
import org.openlca.app.rcp.images.Icon;
import org.openlca.sd.model.Id;
import org.openlca.sd.model.Stock;
import org.openlca.sd.model.Var;

/// Opens the edit dialog with a copy of the selected variable. The copy is only
/// added to the model when the dialog is confirmed. Also, a variable can be
/// first copied and then pasted multiple times.
public class VarDuplicateAction extends SelectionAction {

	public static final String ID = "VAR-DUPLICATE-ACTION";
	private static final int OFFSET = 30;

	private final SdGraphEditor editor;
	private VarNode selected;
	private VarNode copied;

	public VarDuplicateAction(SdGraphEditor editor) {
		super(editor);
		this.editor = editor;
		setId(ID);
		setText("Duplicate");
		setImageDescriptor(Icon.COPY.descriptor());
	}

	@Override
	protected boolean calculateEnabled() {
		var selection = getSelectedEditParts();
		selected = selection != null
			&& selection.size() == 1
			&& selection.getFirst() instanceof VarPart part
			? part.getModel()
			: null;
		return selected != null;
	}

	@Override
	public void run() {
		duplicate(selected);
	}

	/// Remembers the selected variable for pasting it later.
	public void copy() {
		if (selected != null) {
			copied = selected;
		}
	}

	public void paste() {
		duplicate(copied);
	}

	private void duplicate(VarNode node) {
		if (node == null || node.variable() == null)
			return;
		var graph = editor.graph();
		VarEditDialog.create(
			editor, copyOf(node.variable(), graph), boundsOf(node, graph));
	}

	/// The flows of a stock are not copied. Otherwise, the same flow would go into
	/// (or out of) two stocks and its amount would be counted twice.
	static Var copyOf(Var origin, SdGraph graph) {
		var copy = origin.freshCopy();
		copy.setName(nameOf(origin.name(), graph));
		if (copy instanceof Stock stock) {
			stock.setInFlows(new ArrayList<>());
			stock.setOutFlows(new ArrayList<>());
		}
		return copy;
	}

	private static Id nameOf(Id origin, SdGraph graph) {
		var base = origin.label().replaceFirst(" copy( \\d+)?$", "") + " copy";
		var name = Id.of(base);
		for (int i = 2; graph.getNode(name) != null; i++) {
			name = Id.of(base + " " + i);
		}
		return name;
	}

	/// Places the copy next to the original node but not exactly on top of
	/// another node, e.g. when there are multiple copies of the same variable.
	static Rectangle boundsOf(VarNode origin, SdGraph graph) {
		var bounds = new Rectangle(origin.bounds());
		do {
			bounds.translate(OFFSET, OFFSET);
		} while (graph.children()
			.stream()
			.anyMatch(n -> n.bounds().getLocation().equals(bounds.getLocation())));
		return bounds;
	}
}
