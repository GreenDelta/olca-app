package org.openlca.app.tools.widgets;

import java.io.IOException;
import java.nio.file.Files;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/// Serves the files of the widgets under `/widgets/{id}/{path}`. A request
/// without a file path returns the `index.html` file of the widget.
class WidgetServlet extends HttpServlet {

	@Override
	protected void doGet(HttpServletRequest req, HttpServletResponse resp)
		throws IOException {

		// the path info is the part after `/widgets`, e.g. `/{id}/index.html`
		var info = req.getPathInfo();
		if (info == null || info.length() < 2) {
			resp.sendError(404);
			return;
		}
		var parts = info.substring(1).split("/", 2);

		// `/widgets/{id}` => `/widgets/{id}/`, so that relative links work
		if (parts.length == 1) {
			resp.sendRedirect(req.getRequestURI() + "/");
			return;
		}

		var path = parts[1].isEmpty() ? "index.html" : parts[1];
		var file = Widgets.fileOf(parts[0], path);
		if (file.isError() || !Files.isRegularFile(file.value())) {
			resp.sendError(404);
			return;
		}

		var name = file.value().getFileName().toString();
		var type = name.endsWith(".js") || name.endsWith(".mjs")
			? "text/javascript"
			: getServletContext().getMimeType(name);
		resp.setContentType(type != null ? type : "application/octet-stream");
		if (type != null && (type.startsWith("text/") || type.contains("json"))) {
			resp.setCharacterEncoding("utf-8");
		}
		// the files can change at any time while an agent works on the widget
		resp.setHeader("Cache-Control", "no-store");
		Files.copy(file.value(), resp.getOutputStream());
	}
}
