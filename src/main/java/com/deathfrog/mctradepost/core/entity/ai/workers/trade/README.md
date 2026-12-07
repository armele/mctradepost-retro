# Trade path connection architecture

This package contains the route-discovery layer used to decide whether two trade-capable buildings are connected and to describe how
a shipment travels between them. A route can combine rail, tagged roads, navigable water, modal handoffs, and Overworld/Nether
transfers.

This document is aimed at developers changing pathfinding, adding a transport mode, or diagnosing a station that does not recognize a
route.

## End-to-end flow

The normal station workflow is:

1. A station discovers destination metadata without pathfinding. For another Trade Station, route work proceeds only when that
   dimension-qualified destination is enabled in the local station's connection-attempt set. Same-colony outposts remain automatic.
2. `EntityAIWorkStationMaster.checkConnection()` asks its building for a cached `RouteConnectionResult` for the remote station.
3. If no connected result exists, it calls `TradeRouteConnection.findRoute(...)`. A first search may load terrestrial-route chunks; retries of an
   existing disconnected result use the less invasive search policy selected by the caller.
4. If a connected result is cached, the AI validates its canonical `TradeRoute` instead of running the full searches again.
   Legacy path-only NBT is converted to a rail segment during deserialization and is never exposed in the runtime result model.
   Cached air routes additionally recheck research, ownership, registration, loaded Bay state, sky clearance, and loaded departure
   authorization without loading endpoint chunks.
5. The building stores the result. `BuildingStation` also serializes segmented routes to NBT so connections survive a reload.
6. Shipment dispatch consumes the cached route directly. Air routes receive a strict `AirRouteConnection.canLaunch(...)` check before
   inventory or gas is charged; dispatch does not perform route discovery.
7. When a shipment is visualized, `ExportData` consumes the `TradeRoute`, spawns the vehicle appropriate to each traversable segment,
   performs effects at docks and interchanges, and removes/recreates the vehicle across dimensional transfers.

In abbreviated form:

```text
station AI
   |
   +-- cached route? -- yes --> lightweight validation
   |                            |-- rail position checks
   |                            |-- road/water position checks
   |                            `-- handoff/transfer endpoint checks
   |
   `-- no/invalid ------------> TradeRouteConnection.findRoute
                                  |
                                  +-- same-dimension multimodal search
                                  `-- dimensional-linkage composition
                                                |
                                                v
                                      RouteConnectionResult + TradeRoute
                                                |
                                  cache / NBT / shipment visualization
```

## Core model

### `TradeRoute`

`TradeRoute` is the canonical dimension-aware representation. It is an ordered immutable list of `TradeRoute.Segment` values. Segment
types are:

- `RAIL`, `ROAD`, and `WATER`: positive-distance paths whose distance is `path.size() - 1`.
- `DOCK`: a zero-distance handoff involving water transport.
- `INTERCHANGE`: a zero-distance rail/road handoff.
- `TRANSFER`: a one-step transition between dimensional linkage endpoints.
- `AIR`: a visible airship path near a colony endpoint.
- `AIR_TRANSIT`: an unanimated same-dimension flight whose distance is calculated from its two border endpoints.
- `MOORING`: a zero-distance handoff at a Mooring Bay.

Handoff segments are explicit even though they add no distance. Consumers use them to distinguish a genuine mode transition from two
unrelated adjacent path segments. Transfer segments retain both `DimPos` endpoints because their origin and destination are in
different dimensions.

`TradeRoute.reversed()` reverses segment order and local paths and swaps transfer endpoints for return shipments. `firstPath()` returns
the first non-handoff traversal path for compatibility with code written before segmented routes were introduced.

### `RouteConnectionResult`

`RouteConnectionResult` is the mode-neutral envelope returned throughout the trade system. Important fields are:

- `connected`: whether discovery or the latest validation succeeded.
- `closestPoint`: useful diagnostic state for a failed search.
- `route`: the complete canonical segmented route when connected.
- `lastChecked`: game time of the search or validation.

All consumers use `getRoute()` and `getRouteDistance()`; there is no separate legacy path representation at runtime.

## Same-dimension discovery

`MultimodalRouteConnection.findRoute(...)` builds a small weighted graph and applies Dijkstra's algorithm.

The graph contains the requested start and end plus registered docks and interchanges. Candidate handoff blocks are ordered by their
distance to the nearer endpoint and capped to bound the complete pairwise graph. Registry entries are checked against the live block
state before use, so stale saved-data entries do not become graph nodes.

For each pair of nodes, the edge search behaves as follows:

- Two docks may connect only when `WaterRouteRegistry` contains a player-charted linkage. Discovery consumes its persisted path rather
  than starting a new water search. Maritime Trade research remains required for production use; the `tradepath` debugging command
  deliberately bypasses this research restriction.
- Every node pair is tested for a rail path with `RailPathfinder.findPath(...)`.
- Every node pair is also tested for a tagged-road path with `ModalPathConnection.roadSearch(...)`, which retains the closest reachable
  position and whether the bounded search limit was reached for failure diagnostics.
- If both rail and road connect a pair, speed-adjusted travel cost selects the edge.

After Dijkstra selects the least-distance node sequence, explicit `DOCK` or `INTERCHANGE` segments are inserted at intermediate
handoff nodes. Start and end blocks that are themselves docks or interchanges are classified as such for endpoint resolution, but an
extra handoff segment is only needed between traversable legs.

`BlockTradeDock` supplies separate land and water connection positions. An interchange uses its own position for both rail and road.

## Modal path searches

`RailPathfinder` is the only rail-specific connection component. It explores horizontal neighbors and one-block slopes, accepts an end
position adjacent to the final track, and uses the shared route-scoped chunk-loading context and terrestrial visited-block cap.

`ModalPathConnection` contains the non-rail searches:

- Road search is a bounded breadth-first search over blocks in `ModTags.BLOCKS.TRADE_ROADS_TAG`. It permits one-block elevation
  changes and uses the same caller-controlled, temporary chunk-ticket policy and visited-block cap as rail.
- Water charting is bounded, multi-tick A* over horizontal water positions with empty collision above the water. It is initiated by a
  Navigation Chart rather than route discovery, limits global and per-player concurrency, expands a fixed number of nodes per tick,
  requests at most one chunk at a time, and has hard visited-node and chunk limits.

All reconstructed paths include their requested endpoints. Validation deliberately ignores the first and last path positions because
they may be station, dock, interchange, or other connection blocks rather than the traversable material itself.

## Cross-dimension discovery

`TradeRouteConnection` is the top-level orchestrator. It first attempts a direct same-dimension multimodal route. If that fails, it
collects complete dimensional linkage items installed at the participating stations and tries routes composed from local multimodal
segments and `TRANSFER` segments.

Supported compositions are:

- Overworld to Nether, or Nether to Overworld: local route, one transfer, local route.
- Overworld to Overworld through the Nether: local route, transfer to Nether, Nether route, transfer back, local route.

Only loaded invalid linkage endpoints are rejected. Unloaded endpoints are provisionally accepted, matching cached-route validation's
optimistic policy. A route-search context caches repeated same-dimension segment searches and caps linkage-pair attempts at 64 to keep
the combinatorial search bounded.

When changing linkage selection, preserve the distinction between linkages installed at an endpoint and the combined fallback set.
The endpoint-owned pair is preferred before the broader candidate search.

## Caching and validation

Validation is intentionally cheaper and less disruptive than discovery:

- Rail, road, and water segments check loaded interior path positions and treat unloaded positions optimistically.
- Dock and interchange segments require their corresponding block at the handoff position.
- Transfer endpoints require a valid transport anchor adjacent to an active portal when loaded; unloaded endpoints remain
  provisionally valid.
- A missing dimension invalidates its segment and therefore the route.

This policy avoids loading a route's entire span every time a station worker checks its cache. Consequently, a cached route can remain
provisionally connected until the chunk containing a broken section loads and validation runs again.

Each station keeps one transient round-robin validation queue containing both native destinations and registered external endpoints.
Fresh entries are rotated past so they cannot block a stale entry behind them. Manual refresh removes the cached result and moves that
destination to the front for the next normal validation opportunity; event-driven invalidation does not alter queue order. Repeated
discovery failures use persisted Fibonacci retry multipliers of `1, 1, 2, 3, 5`, capped at five times the configured validation
frequency. A successful discovery or manual refresh resets the failure streak. Queue order itself is rebuilt after reload.

`BuildingStation.writeRoute(...)` and `readRoute(...)` persist the segment type, dimension, path, and transfer endpoint data. If a new
segment type is introduced, update both persistence methods as well as reversal, validation, debug serialization, and shipment
consumption.

## Runtime consumers

`ExportData` turns route distance into visible shipment progress. Traversable segments spawn the matching ghost vehicle; zero-distance
handoff segments trigger transition effects; transfer segments remove the vehicle in one dimension and allow it to reappear for the
next local leg. Return shipments use a reversed route.

Other notable consumers are:

- `BuildingStation` and `BuildingOutpost`, which create and cache station connections.
- `CommandTradePath`, which performs an ad hoc same-dimension multimodal search and displays its result.
- `CommandStationRoutes`, which reports cached segmented station routes.
- `TradePathDebugPacket` and `TradePathDebugOverlay`, which serialize and render route segments for client-side inspection.
- The wishing-well outpost ritual, which still calls the lower-level rail-only connection search directly.

## Registries

`TradeDockRegistry`, `TradeInterchangeRegistry`, and `WaterRouteRegistry` are per-dimension `SavedData` indexes. Their blocks are responsible for adding and
removing immutable positions as block lifecycle events occur. The multimodal search still verifies block states, but accurate removal
keeps candidate selection fast and prevents stale entries from consuming the candidate cap. Water linkages are undirected, retain the
surveyed path across restarts, and are removed only when either endpoint dock is removed.

`MooringBayRegistry` supplies candidates to `AirRouteConnection`. Native endpoints rank and validate at most four colony-owned Bays.
For registered endpoints, discovery follows the source Bays' installed directional Route Surveys and validates the linked destination
Bays without requiring colony ownership. Every selected Bay must have all nine columns of its centered 3x3 area open above it. Local
endpoint-to-Bay legs reuse bounded multimodal discovery, while the long flight never pathfinds through or loads intervening chunks.
Native-to-native routes require research in both distinct colonies; registered endpoints use the native station's colony as sponsor.
A valid air route is preferred over any terrestrial route.

## Performance and chunk-loading rules

Pathfinding executes on the server thread, so every search must remain bounded.

- Rail and road BFS are each limited to 10,000 visited positions. Their edge searches share route-scoped chunk tickets so repeated
  graph and dimensional-link attempts do not reload the same chunks.
- Water charting uses `maximumWaterRouteDistance`, fixed per-tick work, and hard total node/chunk caps; ordinary route discovery never
  launches water A*.
- Dock and interchange candidate lists are capped before graph construction.
- Cross-dimension linkage-pair attempts are capped and local segment results are cached for one top-level search.

Do not casually make all modes load chunks. Rail and road chunk loading is caller-controlled and uses route-scoped tickets.
Navigation Chart jobs request water-route chunks asynchronously and under global limits, while routine linkage
validation never loads chunks.

## Diagnostics

The `trackpath` trace key enables detailed route and rail-search logging. Logs include route IDs, linkage candidates, segment-cache
hits, linkage-pair limits, BFS progress, chunk-load attempts, and elapsed time. Use these identifiers to separate concurrent station
searches.

The `tradepath` command is useful for visualizing a fresh same-dimension route. The station-routes command is better for examining what
a building actually cached, including transfer segments.

## Adding or changing a transport mode

At minimum, review all of the following:

1. Add the segment type and factory/invariants in `TradeRoute`.
2. Implement bounded discovery and cached validation.
3. Add graph nodes or edge rules in `MultimodalRouteConnection`.
4. Define distance, reversal, endpoint, and unloaded-chunk semantics.
5. Update `TradeRouteConnection.validateExistingRoute(...)`.
6. Update `BuildingStation` NBT read/write handling.
7. Update `ExportData` vehicle selection and handoff behavior.
8. Update `TradePathDebugPacket` and `TradePathDebugOverlay`.
9. Add configuration bounds and tracing where searches could become expensive.

Treat `TradeRoute` as the sole source of truth for route geometry.
