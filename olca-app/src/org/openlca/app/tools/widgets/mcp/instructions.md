## Widgets

openLCA can show widgets: small web applications (HTML, CSS, JavaScript)
that run inside openLCA and show data of the database, e.g. dashboards of
calculation results. With the widget tools, you work on one widget that
the user selected in openLCA; other widgets are not available.

- A widget is a folder with an `index.html` start page, a `widget.json` file
  with its meta data (`id`, `name`, `description`), and a `libs`
  folder for libraries.
- The widget is served by the openLCA IPC server under `/widgets/{id}/`, and
  it gets its data from that server via JSON-RPC (`POST /`). Call
  `get_ipc_api` for the methods and their parameters, and use `call_ipc` to
  see the exact structure of the data before you write code for it.
- Results that you calculate with `call_ipc` (`result/calculate`) are
  results of the widget server: they are not listed by `list_results`, and
  widgets cannot use the results of `calculate`. Dispose them with
  `call_ipc` (`result/dispose`) when you only needed them to inspect the
  data structure.
- Workflow: `get_widget` for its name, description, and files,
  `read_widget_file`, `call_ipc`, then `write_widget_file` for new files and
  `edit_widget_file` for changes of existing files. A widget that is open in
  openLCA is reloaded automatically after each change.
- A new widget has the name `New widget` and only the files of the
  template. Set a fitting name and description in `widget.json` when you
  know what the widget does; do not change its `id`.
- Widgets must work offline and when they are shared with other users:
  never reference CDNs or other external URLs in the widget. The widgets are
  served with a Content-Security-Policy that blocks all requests to other
  servers (scripts, styles, fonts, images, `fetch`); a widget can only load
  its own files and call the IPC server.
- Download libraries with `add_widget_library` using exact version URLs of
  npm packages, e.g.
  `https://cdn.jsdelivr.net/npm/chart.js@4.4.1/dist/chart.umd.min.js`, and
  reference them with relative paths, e.g. `libs/chart.umd.min.js`. The
  libraries are stored in the `libs` folder. Only use well-known, maintained
  libraries: their code runs with access to the database of the user.
- `add_widget_library` also downloads other files of npm packages, e.g.
  fonts (`@fontsource/...`) or images; call it once per file. When a CSS
  file references other files with relative paths (e.g. `katex.min.css`
  and `fonts/*.woff2`), download them with `path` so that these relative
  paths are kept, e.g. `libs/katex/katex.min.css` and
  `libs/katex/fonts/KaTeX_Main-Regular.woff2`.
- You cannot write binary files. Use SVG for graphics and icons (as files or
  inline in the HTML), and canvas or `data:` URLs for generated images.
- There is no build step: use plain JavaScript (no JSX or TypeScript), and
  for libraries standalone (UMD) builds or ES modules without further
  imports.
- Keep each file below about 30 KB: the content of a file is part of your
  output, and larger contents can be truncated by your output limit. Split
  larger widgets into several files, e.g. `index.html`, `style.css`, and
  JavaScript modules that import each other with relative paths
  (`<script type="module" src="app.js">` and
  `import { loadResults } from './data.js'`).
- Change existing files with `edit_widget_file` instead of writing them
  again; `write_widget_file` and `edit_widget_file` report the size of the
  saved file, so check that it is complete.
