package org.openlca.app.tools.widgets;

/// The meta data of a widget, stored in the file `widget.json` in the folder
/// of the widget (see [Widgets]).
///
/// @param id          the ID of the widget, a UUID, which is also the name of
///                    the widget folder
/// @param name        the name of the widget
/// @param description an optional description
public record Widget(String id, String name, String description) {
}
