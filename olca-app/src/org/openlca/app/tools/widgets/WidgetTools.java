package org.openlca.app.tools.widgets;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.function.Function;

import org.openlca.commons.Strings;
import org.openlca.ipc.RpcRequest;
import org.openlca.mcp.McpExtension;
import org.openlca.mcp.McpRegistry;
import org.openlca.mcp.tools.McpTool;
import org.openlca.mcp.tools.ToolArgs;
import org.openlca.mcp.tools.ToolCall;
import org.openlca.mcp.tools.ToolResults;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

/// The MCP tools for building widgets. They are only registered when the MCP
/// server runs together with a [WidgetServer].
///
/// The tools do not change the database, so they are also available when the
/// server runs in read-only mode. This is also true for `call_ipc`, as the IPC
/// server then rejects the methods that would change data.
class WidgetTools implements McpExtension {

	/// Libraries can only be downloaded from these hosts.
	private static final Set<String> CDN_HOSTS = Set.of(
		"cdn.jsdelivr.net", "unpkg.com", "cdnjs.cloudflare.com");
	private static final int MAX_LIBRARY_SIZE = 20 * 1024 * 1024;
	private static final int MAX_TEXT_SIZE = 200 * 1024;

	private final WidgetServer server;
	private final Gson gson = new Gson();

	WidgetTools(WidgetServer server) {
		this.server = server;
	}

	@Override
	public void contribute(McpRegistry reg) {
		reg.instructions(resource("instructions.md"));

		reg.toolWithoutDataChanges(tool("list_widgets", this::listWidgets), """
			{
			  "name": "list_widgets",
			  "description": "Lists the widgets with their files and URLs.",
			  "inputSchema": {"type": "object"},
			  "annotations": {"readOnlyHint": true}
			}""");

		reg.toolWithoutDataChanges(tool("create_widget", this::createWidget), """
			{
			  "name": "create_widget",
			  "description": "Creates a new widget from a template and opens it in openLCA.",
			  "inputSchema": {
			    "type": "object",
			    "properties": {
			      "name": {"type": "string", "description": "The name of the widget."}
			    },
			    "required": ["name"]
			  }
			}""");

		reg.toolWithoutDataChanges(tool("read_widget_file", this::readFile), """
			{
			  "name": "read_widget_file",
			  "description": "Returns the content of a text file of a widget.",
			  "inputSchema": {
			    "type": "object",
			    "properties": {
			      "widget_id": {"type": "string"},
			      "path": {"type": "string", "description": "The path relative to the widget folder, e.g. index.html"}
			    },
			    "required": ["widget_id", "path"]
			  },
			  "annotations": {"readOnlyHint": true}
			}""");

		reg.toolWithoutDataChanges(tool("write_widget_file", this::writeFile), """
			{
			  "name": "write_widget_file",
			  "description": "Creates or overwrites a text file of a widget, e.g. index.html, app.js, or style.css. The widget is reloaded in openLCA.",
			  "inputSchema": {
			    "type": "object",
			    "properties": {
			      "widget_id": {"type": "string"},
			      "path": {"type": "string", "description": "The path relative to the widget folder, e.g. index.html"},
			      "content": {"type": "string", "description": "The complete content of the file."}
			    },
			    "required": ["widget_id", "path", "content"]
			  }
			}""");

		reg.toolWithoutDataChanges(tool("delete_widget_file", this::deleteFile), """
			{
			  "name": "delete_widget_file",
			  "description": "Deletes a file of a widget.",
			  "inputSchema": {
			    "type": "object",
			    "properties": {
			      "widget_id": {"type": "string"},
			      "path": {"type": "string", "description": "The path relative to the widget folder."}
			    },
			    "required": ["widget_id", "path"]
			  },
			  "annotations": {"destructiveHint": true}
			}""");

		reg.toolWithoutDataChanges(tool("add_widget_library", this::addLibrary), """
			{
			  "name": "add_widget_library",
			  "description": "Downloads a JavaScript or CSS library into the widget folder and registers it in widget.json. Only https URLs with an exact version from cdn.jsdelivr.net, unpkg.com, or cdnjs.cloudflare.com are allowed.",
			  "inputSchema": {
			    "type": "object",
			    "properties": {
			      "widget_id": {"type": "string"},
			      "url": {"type": "string", "description": "The URL of the library file, e.g. https://cdn.jsdelivr.net/npm/chart.js@4.4.1/dist/chart.umd.min.js"},
			      "path": {"type": "string", "description": "Optional target path in the widget folder; default: libs/<file name of the URL>"}
			    },
			    "required": ["widget_id", "url"]
			  },
			  "annotations": {"openWorldHint": true}
			}""");

		reg.toolWithoutDataChanges(tool("get_ipc_api", this::getIpcApi), """
			{
			  "name": "get_ipc_api",
			  "description": "Describes the IPC methods (JSON-RPC) with which a widget gets its data from openLCA.",
			  "inputSchema": {"type": "object"},
			  "annotations": {"readOnlyHint": true}
			}""");

		reg.toolWithoutDataChanges(tool("call_ipc", this::callIpc), """
			{
			  "name": "call_ipc",
			  "description": "Calls an IPC method like a widget would do and returns the result, e.g. to see the structure of the data before writing code for it. Large results are truncated.",
			  "inputSchema": {
			    "type": "object",
			    "properties": {
			      "method": {"type": "string", "description": "The method, e.g. data/get/descriptors"},
			      "params": {"type": "object", "description": "The parameters, e.g. {\\"@type\\": \\"ProductSystem\\"}"}
			    },
			    "required": ["method"]
			  }
			}""");
	}

	private CallToolResult listWidgets(ToolArgs args) {
		var open = WidgetEditor.openWidgetIds();
		var array = new JsonArray();
		for (var widget : Widgets.all()) {
			var obj = new JsonObject();
			obj.addProperty("id", widget.id());
			obj.addProperty("name", widget.name());
			obj.addProperty("description", widget.description());
			obj.addProperty("url", server.urlOf(widget));
			obj.addProperty("openInOpenLCA", open.contains(widget.id()));
			var files = new JsonArray();
			Widgets.filesOf(widget.id()).forEach(files::add);
			obj.add("files", files);
			array.add(obj);
		}
		return ToolResults.json(array);
	}

	private CallToolResult createWidget(ToolArgs args) {
		var name = args.string("name").orElse("New widget");
		var res = Widgets.create(name);
		if (res.isError())
			return ToolResults.error(res.error());
		var widget = res.value();
		WidgetEditor.open(widget, server.urlOf(widget));
		return ToolResults.text("created widget " + widget.id()
			+ " with the files widget.json, index.html, and libs/; URL: "
			+ server.urlOf(widget));
	}

	private CallToolResult readFile(ToolArgs args) {
		var file = Widgets.fileOf(
			args.string("widget_id").orElse(null),
			args.string("path").orElse(null));
		if (file.isError())
			return ToolResults.error(file.error());
		try {
			if (!Files.isRegularFile(file.value()))
				return ToolResults.error("the file does not exist");
			if (Files.size(file.value()) > MAX_TEXT_SIZE)
				return ToolResults.error("the file is too large to be read");
			return ToolResults.text(Files.readString(file.value()));
		} catch (IOException e) {
			return ToolResults.error("failed to read file: " + e.getMessage());
		}
	}

	private CallToolResult writeFile(ToolArgs args) {
		var id = args.string("widget_id").orElse(null);
		var path = args.string("path").orElse(null);
		var file = Widgets.fileOf(id, path);
		if (file.isError())
			return ToolResults.error(file.error());
		// we do not use args.string, as it strips the content
		if (!(args.map().get("content") instanceof String content))
			return ToolResults.error("no content given");

		// an invalid widget.json would break the widget
		if (file.value().getFileName().toString().equals("widget.json")) {
			try {
				var widget = gson.fromJson(content, Widget.class);
				if (widget == null || !id.equals(widget.id()))
					return ToolResults.error("invalid widget.json: the id must be "
						+ "the ID of the widget");
			} catch (Exception e) {
				return ToolResults.error("invalid widget.json: " + e.getMessage());
			}
		}

		try {
			Files.createDirectories(file.value().getParent());
			Files.writeString(file.value(), content);
		} catch (IOException e) {
			return ToolResults.error("failed to write file: " + e.getMessage());
		}
		WidgetEditor.reload(id);
		return ToolResults.text("saved " + path);
	}

	private CallToolResult deleteFile(ToolArgs args) {
		var id = args.string("widget_id").orElse(null);
		var path = args.string("path").orElse(null);
		var file = Widgets.fileOf(id, path);
		if (file.isError())
			return ToolResults.error(file.error());
		var name = file.value().getFileName().toString();
		if (name.equals("widget.json"))
			return ToolResults.error("widget.json cannot be deleted");
		try {
			if (!Files.deleteIfExists(file.value()))
				return ToolResults.error("the file does not exist");
		} catch (IOException e) {
			return ToolResults.error("failed to delete file: " + e.getMessage());
		}
		WidgetEditor.reload(id);
		return ToolResults.text("deleted " + path);
	}

	private CallToolResult addLibrary(ToolArgs args) {
		var id = args.string("widget_id").orElse(null);
		var widget = Widgets.get(id).orElse(null);
		if (widget == null)
			return ToolResults.error("the widget does not exist: " + id);

		URI uri;
		try {
			uri = URI.create(args.string("url").orElse(""));
		} catch (IllegalArgumentException e) {
			return ToolResults.error("invalid URL: " + e.getMessage());
		}
		if (!"https".equals(uri.getScheme()) || !CDN_HOSTS.contains(uri.getHost()))
			return ToolResults.error("only https URLs from these hosts are "
				+ "allowed: " + String.join(", ", CDN_HOSTS));

		// the default path is `libs/<file name>`
		var path = args.string("path").orElse(null);
		if (path == null) {
			var fileName = uri.getPath().substring(uri.getPath().lastIndexOf('/') + 1);
			if (!fileName.contains("."))
				return ToolResults.error("cannot derive a file name from the URL; "
					+ "please provide a path");
			path = "libs/" + fileName;
		}
		var file = Widgets.fileOf(id, path);
		if (file.isError())
			return ToolResults.error(file.error());

		// redirects are not followed, so that we only download from the
		// allowed hosts; a redirect is typically a URL without exact version
		byte[] data;
		try (var http = HttpClient.newHttpClient()) {
			var resp = http.send(HttpRequest.newBuilder(uri).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray());
			if (resp.statusCode() != 200) {
				var location = resp.headers().firstValue("location").orElse(null);
				return ToolResults.error("download failed with HTTP status "
					+ resp.statusCode() + (location != null
					? "; redirected to " + location + ", use a URL with an exact version"
					: ""));
			}
			data = resp.body();
		} catch (Exception e) {
			return ToolResults.error("download failed: " + e.getMessage());
		}
		if (data.length > MAX_LIBRARY_SIZE)
			return ToolResults.error("the library is too large");

		try {
			Files.createDirectories(file.value().getParent());
			Files.write(file.value(), data);
			var hash = HexFormat.of().formatHex(
				MessageDigest.getInstance("SHA-256").digest(data));
			var lib = new Widget.Library(path, uri.toString(), hash);
			var saved = Widgets.save(widget.withLibrary(lib));
			if (saved.isError())
				return ToolResults.error(saved.error());
		} catch (Exception e) {
			return ToolResults.error("failed to save library: " + e.getMessage());
		}
		WidgetEditor.reload(id);
		return ToolResults.text("saved the library as " + path
			+ " (" + data.length + " bytes); reference it with this relative path");
	}

	private CallToolResult getIpcApi(ToolArgs args) {
		var methods = String.join("\n", server.dispatcher().methods().stream()
			.map(m -> "- `" + m + "`")
			.toList());
		return ToolResults.text(resource("ipc-api.md")
			+ "\n\n## Available methods of this server\n\n" + methods);
	}

	private CallToolResult callIpc(ToolArgs args) {
		var method = args.string("method").orElse(null);
		if (Strings.isBlank(method))
			return ToolResults.error("no method given");
		var req = new RpcRequest();
		req.jsonrpc = "2.0";
		req.id = new JsonPrimitive(1);
		req.method = method;
		req.params = args.json("params").orElse(null);

		var resp = server.dispatcher().dispatch(req);
		if (resp.error != null)
			return ToolResults.error(
				"error " + resp.error.code + ": " + resp.error.message);
		var json = gson.toJson(resp.result);
		return json.length() <= MAX_TEXT_SIZE
			? ToolResults.text(json)
			: ToolResults.text(json.substring(0, MAX_TEXT_SIZE)
				+ "\n... (truncated, the result has " + json.length() + " characters)");
	}

	private static McpTool tool(String name, Function<ToolArgs, CallToolResult> fn) {
		return new McpTool() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public CallToolResult call(ToolCall call) {
				return fn.apply(call.args());
			}
		};
	}

	private static String resource(String name) {
		try (InputStream stream = WidgetTools.class.getResourceAsStream(name)) {
			return stream != null
				? new String(stream.readAllBytes(), StandardCharsets.UTF_8)
				: "";
		} catch (IOException e) {
			return "";
		}
	}
}
