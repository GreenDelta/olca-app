package org.openlca.app.editors.sd.editor.graph.actions.sysdialog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.openlca.app.M;
import org.openlca.app.db.Database;
import org.openlca.commons.Strings;
import org.openlca.core.database.ImpactMethodDao;
import org.openlca.core.database.NativeSql;
import org.openlca.core.database.ProcessDao;
import org.openlca.core.model.ImpactMethod;
import org.openlca.core.model.ParameterScope;
import org.openlca.core.model.ProductSystem;
import org.openlca.core.model.descriptors.RootDescriptor;
import org.openlca.sd.model.EntityRef;
import org.openlca.sd.model.Id;
import org.openlca.sd.model.SdModel;
import org.openlca.sd.model.SystemBinding;
import org.openlca.sd.model.VarBinding;

/// An input parameter that can be bound to a model variable.
///
/// @param name    the name of the parameter
/// @param context the process or impact category of the parameter, `null` if it
///                is a global parameter
record BindableParam(String name, EntityRef context) {

	/// Returns the global parameters and the parameters of the processes in the
	/// product system of the given binding.
	static List<BindableParam> of(SystemBinding binding) {
		var db = Database.get();
		if (db == null || binding.system() == null)
			return List.of();
		var system = db.get(ProductSystem.class, binding.system().refId());
		return system != null
			? load(ParameterScope.PROCESS,
				new ProcessDao(db).getDescriptors(system.processes))
			: List.of();
	}

	/// Returns the global parameters and the parameters of the impact categories
	/// in the LCIA method of the given model.
	static List<BindableParam> of(SdModel model) {
		var db = Database.get();
		if (db == null)
			return List.of();
		var ref = model.lca().impactMethod();
		var method = ref != null
			? db.getDescriptor(ImpactMethod.class, ref.refId())
			: null;
		return method != null
			? load(ParameterScope.IMPACT,
				new ImpactMethodDao(db).getCategoryDescriptors(method.id))
			: load(ParameterScope.IMPACT, List.of());
	}

	private static List<BindableParam> load(
		ParameterScope scope, Collection<? extends RootDescriptor> contexts
	) {
		Map<Long, EntityRef> refs = new HashMap<>();
		for (var d : contexts) {
			refs.put(d.id, EntityRef.of(d));
		}

		var params = new ArrayList<BindableParam>();
		var sql = "select name, scope, f_owner from tbl_parameters"
			+ " where is_input_param = 1";
		NativeSql.on(Database.get()).query(sql, r -> {
			var name = r.getString(1);
			if (Strings.isBlank(name))
				return true;
			var paramScope = ParameterScope.fromString(r.getString(2));
			if (paramScope == null || paramScope == ParameterScope.GLOBAL) {
				params.add(new BindableParam(name, null));
			} else if (paramScope == scope) {
				var ref = refs.get(r.getLong(3));
				if (ref != null) {
					params.add(new BindableParam(name, ref));
				}
			}
			return true;
		});

		params.sort((a, b) -> {
			int c = Strings.compareIgnoreCase(a.name, b.name);
			return c != 0
				? c
				: Strings.compareIgnoreCase(a.contextName(), b.contextName());
		});
		return params;
	}

	String contextName() {
		return context != null ? context.name() : M.GlobalParameter;
	}

	VarBinding bind(Id variable) {
		return new VarBinding(variable, name, context);
	}

	boolean isBoundIn(List<VarBinding> bindings) {
		for (var b : bindings) {
			if (b.parameter() != null
				&& b.parameter().strip().equalsIgnoreCase(name.strip())
				&& isSameContext(b.context()))
				return true;
		}
		return false;
	}

	private boolean isSameContext(EntityRef other) {
		if (context == null || other == null)
			return context == other;
		return context.type() == other.type()
			&& context.refId().equals(other.refId());
	}
}
