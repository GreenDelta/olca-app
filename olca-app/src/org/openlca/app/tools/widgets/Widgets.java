package org.openlca.app.tools.widgets;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.openlca.app.rcp.Workspace;
import org.openlca.commons.Res;
import org.openlca.commons.Strings;
import org.openlca.util.Dirs;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/// The widgets of the workspace. Each widget is stored in its own folder:
///
/// ```
/// <workspace>/widgets/<id>/
///   widget.json   # the meta data, see Widget
///   index.html    # the start page of the widget
///   libs/         # downloaded JavaScript and CSS libraries
/// ```
public final class Widgets {

	private static final Gson gson = new GsonBuilder()
		.setPrettyPrinting()
		.disableHtmlEscaping()
		.create();

	private Widgets() {
	}

	public static File root() {
		return new File(Workspace.root(), "widgets");
	}

	/// Returns the widgets of the workspace, sorted by name.
	public static List<Widget> all() {
		var dirs = root().listFiles(File::isDirectory);
		if (dirs == null)
			return List.of();
		var widgets = new ArrayList<Widget>();
		for (var dir : dirs) {
			get(dir.getName()).ifPresent(widgets::add);
		}
		widgets.sort(Comparator.comparing(w -> w.name().toLowerCase()));
		return widgets;
	}

	public static Optional<Widget> get(String id) {
		var file = fileOf(id, "widget.json");
		if (file.isError() || !Files.isRegularFile(file.value()))
			return Optional.empty();
		try {
			var json = Files.readString(file.value());
			var widget = gson.fromJson(json, Widget.class);
			return widget != null
				? Optional.of(checked(id, widget))
				: Optional.empty();
		} catch (Exception e) {
			LoggerFactory.getLogger(Widgets.class)
				.error("failed to read widget {}", id, e);
			return Optional.empty();
		}
	}

	/// The `widget.json` file could be edited by hand or come from another
	/// workspace; thus, the folder name is always used as ID and a missing
	/// name is replaced.
	private static Widget checked(String id, Widget widget) {
		var name = Strings.isBlank(widget.name())
			? "Unnamed widget"
			: widget.name();
		return id.equals(widget.id()) && name.equals(widget.name())
			? widget
			: new Widget(id, name, widget.description(), widget.libraries());
	}

	/// Creates a new widget with the given name from the widget template.
	public static Res<Widget> create(String name) {
		var widget = new Widget(UUID.randomUUID().toString(),
			Strings.isBlank(name) ? "New widget" : name.strip(), "", null);
		var dir = root().toPath().resolve(widget.id());
		try (var template = template()) {
			Files.createDirectories(dir.resolve("libs"));
			var html = new String(template.readAllBytes(), StandardCharsets.UTF_8)
				.replace("{{name}}", escapeHtml(widget.name()));
			Files.writeString(dir.resolve("index.html"), html);
		} catch (IOException e) {
			return Res.error("failed to create widget folder " + dir, e);
		}
		return save(widget).then(() -> Res.ok(widget));
	}

	/// Writes the meta data of the given widget into its `widget.json` file.
	public static Res<Void> save(Widget widget) {
		var file = fileOf(widget.id(), "widget.json");
		if (file.isError())
			return file.castError();
		try {
			Files.writeString(file.value(), gson.toJson(widget));
			return Res.ok();
		} catch (IOException e) {
			return Res.error("failed to write " + file.value(), e);
		}
	}

	/// Renames the given widget and returns the renamed widget.
	public static Res<Widget> rename(Widget widget, String name) {
		if (Strings.isBlank(name))
			return Res.error("the name of a widget cannot be empty");
		var renamed = new Widget(
			widget.id(), name.strip(), widget.description(), widget.libraries());
		return save(renamed).then(() -> Res.ok(renamed));
	}

	/// Deletes the folder of the widget with the given ID.
	public static Res<Void> delete(String id) {
		var dir = dirOf(id).orElse(null);
		if (dir == null)
			return Res.error("the widget does not exist: " + id);
		try {
			Dirs.delete(dir);
			return Res.ok();
		} catch (Exception e) {
			return Res.error("failed to delete widget " + id, e);
		}
	}

	/// Returns the folder of the widget with the given ID, if it exists.
	public static Optional<Path> dirOf(String id) {
		var json = fileOf(id, "widget.json");
		return json.isError()
			? Optional.empty()
			: Optional.of(json.value().getParent());
	}

	/// Returns the file with the given relative path in the folder of the
	/// widget with the given ID. The file does not need to exist, but the
	/// widget must exist, and the path must point to a location inside the
	/// widget folder. This is the only place where we resolve paths of widget
	/// files, so that a request or an agent cannot access other files.
	public static Res<Path> fileOf(String id, String path) {
		if (!isId(id))
			return Res.error("invalid widget ID: " + id);
		var dir = root().toPath().resolve(id).toAbsolutePath().normalize();
		if (!Files.isDirectory(dir))
			return Res.error("the widget does not exist: " + id);
		if (Strings.isBlank(path))
			return Res.error("no file path given");
		Path file;
		try {
			var relative = path.strip().replaceFirst("^[/\\\\]+", "");
			file = dir.resolve(relative).normalize();
		} catch (InvalidPathException e) {
			// e.g. `a:b` or `x*.js` on Windows
			return Res.error("invalid path: " + path);
		}
		if (!file.startsWith(dir) || file.equals(dir))
			return Res.error("invalid path, it must be relative to the "
				+ "widget folder: " + path);
		return Res.ok(file);
	}

	/// Returns the paths of all files of the given widget, relative to the
	/// widget folder, with `/` as separator.
	public static List<String> filesOf(String id) {
		var dir = dirOf(id).orElse(null);
		if (dir == null)
			return List.of();
		try (var files = Files.walk(dir)) {
			return files
				.filter(Files::isRegularFile)
				.map(file -> dir.relativize(file).toString().replace('\\', '/'))
				.sorted()
				.toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	/// Returns the SHA-256 hash of the given data as hex string, e.g. for
	/// checking the files of libraries.
	public static String sha256(byte[] data) {
		try {
			var digest = MessageDigest.getInstance("SHA-256").digest(data);
			return HexFormat.of().formatHex(digest);
		} catch (Exception e) {
			throw new IllegalStateException("SHA-256 is not available", e);
		}
	}

	static boolean isId(String id) {
		if (Strings.isBlank(id))
			return false;
		try {
			return UUID.fromString(id).toString().equals(id);
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	private static InputStream template() throws IOException {
		var stream = Widgets.class.getResourceAsStream("template.html");
		if (stream == null)
			throw new IOException("widget template not found");
		return stream;
	}

	private static String escapeHtml(String s) {
		return Strings.notNull(s)
			.replace("&", "&amp;")
			.replace("<", "&lt;")
			.replace(">", "&gt;");
	}
}
