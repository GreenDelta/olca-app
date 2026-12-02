## Widgets

openLCA can show widgets: small web applications (HTML, CSS, JavaScript)
that run inside openLCA and show data of the database, e.g. dashboards of
calculation results. You build and change widgets with the widget tools.

- A widget is a folder with an `index.html` start page, a `widget.json` file
  with its meta data (`id`, `name`, `description`, `libraries`), and a `libs`
  folder for libraries.
- The widget is served by the openLCA IPC server under `/widgets/{id}/`, and
  it gets its data from that server via JSON-RPC (`POST /`). Call
  `get_ipc_api` for the methods and their parameters, and use `call_ipc` to
  see the exact structure of the data before you write code for it.
- Workflow: `list_widgets` (the widgets that are open in openLCA are marked
  with `openInOpenLCA: true`; work on these unless the user says otherwise),
  `read_widget_file`, `call_ipc`, `write_widget_file`. A widget that is open
  in openLCA is reloaded automatically after each change.
- Widgets must work offline and when they are shared with other users:
  never reference CDNs or other external URLs in the widget. Download
  libraries with `add_widget_library` using exact version URLs, e.g.
  `https://cdn.jsdelivr.net/npm/chart.js@4.4.1/dist/chart.umd.min.js`, and
  reference them with relative paths, e.g. `libs/chart.umd.min.js`.
- There is no build step: use standalone (UMD) builds or ES modules without
  further imports, and plain JavaScript (no JSX or TypeScript).
- Keep the code readable and split larger widgets into several files, e.g.
  `index.html`, `app.js`, `style.css`.
