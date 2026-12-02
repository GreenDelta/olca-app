# openLCA IPC API (JSON-RPC)

A widget gets its data from the openLCA IPC server that serves the widget. A
method is called with a JSON-RPC 2.0 request via `POST /` (same origin, no
CORS issues):

```js
async function rpc(method, params) {
  const response = await fetch("/", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params }),
  });
  const json = await response.json();
  if (json.error) throw new Error(json.error.message);
  return json.result;
}
```

Use the tool `call_ipc` to test a method and to see the exact structure of
its result before you write code for it.

## Data

All data use the openLCA JSON-LD schema (https://greendelta.github.io/olca-schema).
Data sets of the types `Project`, `ImpactMethod`, `ImpactCategory`,
`ProductSystem`, `Process`, `Flow`, `FlowProperty`, `UnitGroup`, `Actor`,
`Source`, `Category`, `Location`, `Parameter`, `Currency`, `DQSystem`, `Result`,
`Epd`, `SocialIndicator` are referenced by a descriptor (`Ref`):
`{"@type": "Process", "@id": "...", "name": "...", "category": "a/b", ...}`.

| Method | Parameters | Result |
|---|---|---|
| `data/get/descriptors` | `{"@type"}` | `Ref[]` of all data sets of the type |
| `data/get/descriptor` | `{"@type", "@id"}` | `Ref` |
| `data/get` | `{"@type", "@id"}` or `{"@type", "name"}` | the full data set |
| `data/get/all` | `{"@type"}` | all full data sets of the type; avoid for large types like `Flow` or `Process` |
| `data/get/parameters` | `{"@type", "@id"}` | the parameters of a process, impact category, or product system |
| `data/get/usage` | `{"@type", "@id"}` | `Ref[]` of the data sets that use the given data set |
| `data/get/providers` | optional `{"@type": "Flow", "@id"}` | `TechFlow[]`: provider-flow pairs |

## Calculations

A calculation is scheduled and returns a result state immediately. Poll the
state until `isReady` is `true` (or `error` is set); then get the results. The
`@id` of the state is the ID of the result. Dispose a result when it is not
needed anymore. Results that were not accessed for 30 minutes are disposed
automatically, and all results are disposed when the server is stopped.

| Method | Parameters | Result |
|---|---|---|
| `result/calculate` | a `CalculationSetup` (see below) | `ResultState` |
| `result/state` | `{"@id"}` | `ResultState`: `{"@id", isReady, isScheduled, error}` |
| `result/dispose` | `{"@id"}` | |

`CalculationSetup`:

```json
{
  "target": {"@type": "ProductSystem", "@id": "..."},
  "impactMethod": {"@id": "..."},
  "nwSet": {"@id": "..."},
  "amount": 1.0,
  "withCosts": false,
  "withRegionalization": false,
  "allocation": "USE_DEFAULT_ALLOCATION",
  "parameters": [{"name": "p1", "value": 42, "context": {"@type": "Process", "@id": "..."}}]
}
```

Only `target` is required. The target can also be a `Process`. Without an
impact method, there are no impact results.

## Results

All result methods take the result ID as `"@id"`; some take a result element
as additional parameter:

- `techFlow`: `{"provider": {"@id"}, "flow": {"@id"}}`
- `enviFlow`: `{"flow": {"@id"}, "location": {"@id"}}` (location only in
  regionalized results)
- `impactCategory`: `{"@id"}`

Result types: `ImpactValue {impactCategory: Ref, amount}`, `EnviFlowValue
{enviFlow: {flow: Ref, location: Ref, isInput}, amount}`, `TechFlowValue
{techFlow: {provider: Ref, flow: Ref}, amount}`, `UpstreamNode {techFlow,
result, directContribution, requiredAmount}`, `GroupValue {group, amount}`.

| Method | Parameters | Result |
|---|---|---|
| `result/tech-flows` | | `TechFlow[]`: the processes of the system |
| `result/envi-flows` | | `EnviFlow[]`: the inventory flows |
| `result/impact-categories` | | `Ref[]` |
| `result/demand` | | `TechFlowValue`: the reference flow and amount |
| `result/total-impacts` | | `ImpactValue[]`: the LCIA result |
| `result/total-impacts/normalized` | | `ImpactValue[]`, if `nwSet` was set |
| `result/total-impacts/weighted` | | `ImpactValue[]`, if `nwSet` was set |
| `result/total-flows` | | `EnviFlowValue[]`: the inventory result |
| `result/total-costs` | | `CostValue`, if `withCosts` was set |
| `result/impact-contributions-of` | `impactCategory` | `TechFlowValue[]`: direct contributions of the processes |
| `result/flow-contributions-of` | `enviFlow` | `TechFlowValue[]` |
| `result/direct-impacts-of` | `techFlow` | `ImpactValue[]`: direct impacts of a process |
| `result/total-impacts-of` | `techFlow` | `ImpactValue[]`: impacts of a process including its upstream |
| `result/upstream-impacts-of` | `impactCategory`, `path` | `UpstreamNode[]` |
| `result/upstream-interventions-of` | `enviFlow`, `path` | `UpstreamNode[]` |
| `result/grouped-impact-results-of` | `impactCategory` | `GroupValue[]`: results of analysis groups |
| `result/sankey` | `{"@id", "config": {"impactCategory", "maxNodes", "minShare"}}` | a Sankey graph |

The `path` of upstream trees is a string of tech-flows from the root to the
parent node, each encoded as `<provider-id>::<flow-id>` and separated by `/`;
an empty string returns the root node.
