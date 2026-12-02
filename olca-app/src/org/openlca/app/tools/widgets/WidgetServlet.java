package org.openlca.app.tools.widgets;

import java.io.IOException;
import java.nio.file.Files;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/// Serves the files of the widgets under `/widgets/{id}/{path}`. A request
/// without a file path returns the `index.html` file of the widget.
///
/// The files are served with a Content-Security-Policy that blocks all
/// requests to other servers: a widget can only load its own files and call
/// the server from which it is served. This makes sure that widgets work
/// offline and that they cannot send data of the database to other servers.
/// A widget cannot weaken this policy; a policy in a `<meta>` tag can only
/// add further restrictions.
class WidgetServlet extends HttpServlet {

	private static final String CSP = String.join("; ",
		"default-src 'self'",
		"script-src 'self' 'unsafe-inline' 'unsafe-eval'",
		"style-src 'self' 'unsafe-inline'",
		"img-src 'self' data: blob:",
		"font-src 'self' data:",
		"connect-src 'self'",
		"object-src 'none'",
		"base-uri 'self'");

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
		// with `nosniff`, the browser only executes scripts with a script type
		var type = name.endsWith(".js") || name.endsWith(".mjs")
			|| name.endsWith(".cjs")
			? "text/javascript"
			: getServletContext().getMimeType(name);
		resp.setContentType(type != null ? type : "application/octet-stream");
		if (type != null && (type.startsWith("text/") || type.contains("json"))) {
			resp.setCharacterEncoding("utf-8");
		}
		// the files can change at any time while an agent works on the widget
		resp.setHeader("Cache-Control", "no-store");
		resp.setHeader("Content-Security-Policy", CSP);
		resp.setHeader("X-Content-Type-Options", "nosniff");
		Files.copy(file.value(), resp.getOutputStream());
	}
}
