package org.openlca.app.tools.widgets;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.openlca.commons.Res;
import org.openlca.commons.Strings;
import org.openlca.util.Dirs;

import com.google.gson.Gson;

/// Exports widgets to zip files and imports them from such files. A zip file
/// contains the files of a widget folder, with the `widget.json` file in its
/// root. An import is first read into a [Package], which can be checked and
/// shown to the user before it is imported.
public final class WidgetArchive {

	/// The maximum size of all files of an imported widget.
	private static final long MAX_SIZE = 50L * 1024 * 1024;

	/// The maximum number of files of an imported widget.
	private static final int MAX_FILES = 5_000;

	private WidgetArchive() {
	}

	/// The content of a zip file with a widget.
	///
	/// @param widget the meta data of the widget from its `widget.json` file
	/// @param files  the files of the widget by their relative paths
	public record Package(Widget widget, Map<String, byte[]> files) {

		/// Returns `true` if a widget with the same ID exists in the workspace.
		public boolean exists() {
			return Widgets.get(widget.id()).isPresent();
		}

		/// Checks if the library files are present and unchanged, by comparing
		/// them with the hashes in the `widget.json` file.
		public List<LibraryCheck> checkLibraries() {
			var checks = new ArrayList<LibraryCheck>();
			for (var lib : widget.libraries()) {
				checks.add(new LibraryCheck(lib, stateOf(lib)));
			}
			return checks;
		}

		private LibraryState stateOf(Widget.Library lib) {
			var data = files.get(lib.path());
			if (data == null)
				return LibraryState.MISSING;
			return Widgets.sha256(data).equalsIgnoreCase(lib.sha256())
				? LibraryState.OK
				: LibraryState.MODIFIED;
		}
	}

	public enum LibraryState {
		OK, MODIFIED, MISSING
	}

	public record LibraryCheck(Widget.Library library, LibraryState state) {
	}

	/// Writes the files of the given widget into the given zip file.
	public static Res<Void> export(Widget widget, File zip) {
		var dir = Widgets.dirOf(widget.id()).orElse(null);
		if (dir == null)
			return Res.error("the widget does not exist: " + widget.id());
		try (var out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
			for (var path : Widgets.filesOf(widget.id())) {
				out.putNextEntry(new ZipEntry(path));
				Files.copy(dir.resolve(path), out);
				out.closeEntry();
			}
			return Res.ok();
		} catch (IOException e) {
			return Res.error("failed to export widget to " + zip, e);
		}
	}

	/// Reads a widget from the given zip file. Paths that point outside of the
	/// widget folder are rejected. A widget without a valid ID gets a new ID.
	public static Res<Package> read(File zip) {
		var files = new HashMap<String, byte[]>();
		long size = 0;
		try (var in = new ZipInputStream(Files.newInputStream(zip.toPath()))) {
			ZipEntry entry;
			while ((entry = in.getNextEntry()) != null) {
				if (entry.isDirectory())
					continue;
				var path = pathOf(entry.getName());
				if (path == null)
					return Res.error("invalid path in zip file: " + entry.getName());
				if (files.size() >= MAX_FILES)
					return Res.error("the zip file contains too many files");
				var data = in.readNBytes((int) (MAX_SIZE - size + 1));
				size += data.length;
				if (size > MAX_SIZE)
					return Res.error("the widget is too large, the maximum is "
						+ (MAX_SIZE / 1024 / 1024) + " MB");
				files.put(path, data);
			}
		} catch (Exception e) {
			return Res.error("failed to read zip file " + zip.getName(), e);
		}
		return packageOf(files);
	}

	private static Res<Package> packageOf(Map<String, byte[]> files) {
		var json = files.get("widget.json");
		if (json == null)
			return Res.error("the zip file contains no widget.json file in its "
				+ "root folder");
		Widget widget;
		try {
			widget = new Gson().fromJson(
				new String(json, StandardCharsets.UTF_8), Widget.class);
		} catch (Exception e) {
			return Res.error("invalid widget.json file: " + e.getMessage());
		}
		if (widget == null)
			return Res.error("invalid widget.json file");
		var id = Widgets.isId(widget.id())
			? widget.id()
			: UUID.randomUUID().toString();
		var name = Strings.isBlank(widget.name())
			? "Unnamed widget"
			: widget.name();
		var checked = new Widget(
			id, name, widget.description(), widget.libraries());
		return Res.ok(new Package(checked, files));
	}

	/// Normalizes the path of a zip entry; returns `null` if the path is
	/// absolute or points outside of the widget folder.
	private static String pathOf(String name) {
		var path = name.replace('\\', '/');
		if (path.startsWith("/"))
			return null;
		var parts = new ArrayList<String>();
		for (var part : path.split("/")) {
			if (part.isEmpty() || part.equals("."))
				continue;
			if (part.equals("..") || part.contains(":"))
				return null;
			parts.add(part);
		}
		return parts.isEmpty() ? null : String.join("/", parts);
	}

	/// Imports the widget of the given package. As a copy, the widget gets a
	/// new ID; otherwise, an existing widget with the same ID is replaced.
	/// Note that the editor of a replaced widget should be closed before.
	public static Res<Widget> importOf(Package pack, boolean asCopy) {
		var w = pack.widget();
		var widget = asCopy
			? new Widget(UUID.randomUUID().toString(),
			w.name(), w.description(), w.libraries())
			: w;
		var dir = Widgets.root().toPath().resolve(widget.id());
		try {
			Dirs.delete(dir);
			Files.createDirectories(dir);
			for (var e : pack.files().entrySet()) {
				if (e.getKey().equals("widget.json"))
					continue;
				var file = Widgets.fileOf(widget.id(), e.getKey());
				if (file.isError())
					return file.castError();
				Files.createDirectories(file.value().getParent());
				Files.write(file.value(), e.getValue());
			}
		} catch (Exception e) {
			return Res.error("failed to import widget " + widget.name(), e);
		}
		return Widgets.save(widget).then(() -> Res.ok(widget));
	}
}
