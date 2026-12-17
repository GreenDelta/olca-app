package org.openlca.app.editors.sd.editor.graph;

import org.eclipse.gef.KeyHandler;
import org.eclipse.gef.KeyStroke;
import org.eclipse.gef.ui.actions.ActionRegistry;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.KeyEvent;
import org.eclipse.ui.actions.ActionFactory;
import org.openlca.app.editors.sd.editor.graph.actions.VarDuplicateAction;

/// Handles the key events of the model graph. It is only called when the graph
/// has the focus.
class GraphKeyHandler extends KeyHandler {

	private final ActionRegistry actions;

	GraphKeyHandler(ActionRegistry actions) {
		this.actions = actions;
		put(KeyStroke.getPressed(SWT.DEL, 127, 0),
			actions.getAction(ActionFactory.DELETE.getId()));
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.stateMask == SWT.MOD1
			&& actions.getAction(VarDuplicateAction.ID)
			instanceof VarDuplicateAction action) {
			if (e.keyCode == 'c') {
				action.copy();
				return true;
			}
			if (e.keyCode == 'v') {
				action.paste();
				return true;
			}
		}
		return super.keyPressed(e);
	}
}
