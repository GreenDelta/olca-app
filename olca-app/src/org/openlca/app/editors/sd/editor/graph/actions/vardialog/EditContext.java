package org.openlca.app.editors.sd.editor.graph.actions.vardialog;

import java.util.Objects;

import org.openlca.sd.model.SdModel;
import org.openlca.sd.model.Stock;
import org.openlca.sd.model.Var;

/// Describes what is edited in the dialog: a variable of a model. Note that the
/// variable is a copy when an existing variable is edited.
record EditContext(SdModel model, Var variable) {

	EditContext {
		Objects.requireNonNull(model);
		Objects.requireNonNull(variable);
	}

	boolean isStock() {
		return variable instanceof Stock;
	}
}
