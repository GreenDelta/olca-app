package org.openlca.app.editors.sd.editor.graph.edit;

import org.eclipse.gef.commands.Command;
import org.openlca.app.editors.sd.editor.graph.model.SdGraph;
import org.openlca.app.editors.sd.editor.graph.model.VarNode;
import org.openlca.sd.util.BindingRemoval;

public class VarDeleteCmd extends Command {

	private final SdGraph graph;
	private final VarNode node;
	private BindingRemoval bindings;

	public VarDeleteCmd(SdGraph graph, VarNode node) {
		this.graph = graph;
		this.node = node;
		setLabel("Delete variable");
	}

	@Override
	public boolean canExecute() {
		return graph != null	&& node != null;
	}

	@Override
	public void execute() {
		bindings = BindingRemoval.run(graph.model(), node.variable().name());
		graph.remove(node);
	}

	@Override
	public void undo() {
		if (bindings != null) {
			bindings.undo();
		}
		graph.add(node);
	}
}
