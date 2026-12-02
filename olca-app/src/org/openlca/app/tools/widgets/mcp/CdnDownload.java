package org.openlca.app.tools.widgets.mcp;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;

import org.openlca.commons.Res;

/// Downloads JavaScript and CSS libraries for widgets from CDNs. Only https
/// URLs of npm packages from a few CDNs are allowed. Note that this only
/// ensures where a library comes from, not that it can be trusted.
final class CdnDownload {

	private static final Set<String> HOSTS = Set.of(
		"cdn.jsdelivr.net", "unpkg.com", "cdnjs.cloudflare.com");
	private static final int MAX_SIZE = 20 * 1024 * 1024;

	private CdnDownload() {
	}

	/// Checks if a library can be downloaded from the given URL.
	static Res<URI> check(String url) {
		URI uri;
		try {
			uri = URI.create(url);
		} catch (IllegalArgumentException e) {
			return Res.error("invalid URL: " + e.getMessage());
		}
		if (!"https".equals(uri.getScheme()) || !HOSTS.contains(uri.getHost()))
			return Res.error("only https URLs from these hosts are allowed: "
				+ String.join(", ", HOSTS));
		// jsDelivr also serves the files of any GitHub repository
		if (uri.getHost().equals("cdn.jsdelivr.net")
			&& !uri.getPath().startsWith("/npm/"))
			return Res.error("only npm packages are allowed from jsDelivr, e.g. "
				+ "https://cdn.jsdelivr.net/npm/<package>@<version>/<file>");
		return Res.ok(uri);
	}

	/// Returns the default path of a library in the widget folder:
	/// `libs/<file name of the URL>`, or `null` if the URL has no file name.
	static String defaultPathOf(URI uri) {
		var path = uri.getPath();
		var name = path.substring(path.lastIndexOf('/') + 1);
		return name.contains(".") ? "libs/" + name : null;
	}

	/// Downloads the library from the given URL. Redirects are not followed,
	/// so that we only download from the allowed hosts; a redirect typically
	/// means that the URL has no exact version. The timeout covers the
	/// connection and the response headers.
	static Res<byte[]> get(URI uri) {
		var request = HttpRequest.newBuilder(uri)
			.timeout(Duration.ofSeconds(60))
			.GET()
			.build();
		try (var http = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.build()) {
			var resp = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
			try (var body = resp.body()) {
				if (resp.statusCode() != 200)
					return Res.error(statusErrorOf(resp));
				// we read at most one byte more than allowed
				var data = body.readNBytes(MAX_SIZE + 1);
				return data.length > MAX_SIZE
					? Res.error("the library is larger than 20 MB")
					: Res.ok(data);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return Res.error("the download was interrupted");
		} catch (Exception e) {
			return Res.error("download failed: " + e.getMessage());
		}
	}

	private static String statusErrorOf(HttpResponse<?> resp) {
		var message = "download failed with HTTP status " + resp.statusCode();
		var location = resp.headers().firstValue("location").orElse(null);
		return location != null
			? message + "; redirected to " + location
				+ ", use a URL with an exact version"
			: message;
	}

	/// Returns the SHA-256 hash of the given data as hex string.
	static String sha256(byte[] data) {
		try {
			var digest = MessageDigest.getInstance("SHA-256").digest(data);
			return HexFormat.of().formatHex(digest);
		} catch (Exception e) {
			throw new IllegalStateException("SHA-256 is not available", e);
		}
	}
}
