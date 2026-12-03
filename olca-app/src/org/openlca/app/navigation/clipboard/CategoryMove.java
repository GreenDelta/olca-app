package org.openlca.app.navigation.clipboard;

import org.openlca.core.database.CategoryDao;
import org.openlca.core.database.IDatabase;
import org.openlca.core.database.NativeSql;
import org.openlca.core.model.Category;

/// Moves a category, with its sub-categories and models, into another category
/// or to the root level.
///
/// The category objects of the navigation elements could be (JPA) detached and
/// may be outdated. They must not be merged into the database (e.g. child
/// categories are mapped with orphan removal, merging an outdated parent
/// deletes all child categories that were added in the meantime, e.g. a newly
/// created category, and the models in these categories are then linked to
/// categories that do not exist anymore). Thus, only the IDs of the given
/// objects are used and the move is done on the current state of the database.
class CategoryMove {

	private final IDatabase db;
	private final CategoryDao dao;

	private CategoryMove(IDatabase db) {
		this.db = db;
		this.dao = new CategoryDao(db);
	}

	/// Moves the given category into the given parent; when the parent is
	/// `null`, the category is moved to the root level. Nothing is done when
	/// the category or the parent does not exist, when they have different
	/// model types, or when the parent is the category itself or one of its
	/// descendants.
	static void run(IDatabase db, Category category, Category newParent) {
		if (db == null || category == null)
			return;
		new CategoryMove(db).doIt(category, newParent);
	}

	private void doIt(Category category, Category newParent) {
		var moved = dao.getForId(category.id);
		if (moved == null)
			return;
		var target = newParent != null
				? dao.getForId(newParent.id)
				: null;

		// check if the new parent is valid; same type and no cycle
		if (newParent != null) {
			if (target == null || target.modelType != moved.modelType)
				return;

			// prevent that a category is moved into its own sub-tree;
			// that would create a cycle
			for (var p = target; p != null; p = p.category) {
				if (p.id == moved.id)
					return;
			}
		}

		// do nothing when the old parent is the new parent
		long oldParentId = moved.category != null
			? moved.category.id
			: 0;
		long newParentId = target != null
			? target.id
			: 0;
		if (oldParentId == newParentId)
			return;

		// set the parent link directly in the database, without merging
		// any parent objects
		var parentRef = target != null
			? Long.toString(newParentId)
			: "NULL";
		var sql = "UPDATE tbl_categories SET f_category = "
			+ parentRef + " WHERE id = " + moved.id;
		NativeSql.on(db).runUpdate(sql);
		var cache = db.getEntityFactory().getCache();
		if (cache != null) {
			cache.evict(Category.class);
		}

		// update the reference IDs of the moved tree, which depend on the category
		// paths, with a freshly loaded category that is in sync with the database
		moved = dao.getForId(moved.id);
		if (moved != null) {
			dao.update(moved);
		}
	}
}
