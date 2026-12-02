package org.openlca.app.tools.widgets;

import java.util.ArrayList;
import java.util.List;

/// The meta data of a widget, stored in the file `widget.json` in the folder
/// of the widget (see [Widgets]).
///
/// @param id          the ID of the widget, a UUID, which is also the name of
///                    the widget folder
/// @param name        the name of the widget
/// @param description an optional description
/// @param libraries   the libraries that were added to the widget
public record Widget(
	String id, String name, String description, List<Library> libraries) {

	public Widget {
		libraries = libraries != null ? List.copyOf(libraries) : List.of();
	}

	/// A JavaScript or CSS library that was downloaded into the widget folder.
	///
	/// @param path   the path of the library in the widget folder
	/// @param url    the URL from which the library was downloaded
	/// @param sha256 the SHA-256 hash of the downloaded file
	public record Library(String path, String url, String sha256) {
	}

	/// Returns a copy of this widget with the given library; a library with
	/// the same path is replaced.
	public Widget withLibrary(Library lib) {
		var libs = new ArrayList<Library>();
		for (var other : libraries) {
			if (!other.path().equals(lib.path())) {
				libs.add(other);
			}
		}
		libs.add(lib);
		return new Widget(id, name, description, libs);
	}
}
