# Trade endpoint adapter API

`ITradeEndpoint` is the remote-facing contract used by the existing station shipment pipeline. Native `ITradeCapable` buildings remain
MineColonies buildings and extend this contract; adapters do not implement `IBuilding` or `IColony`.

## Existing remote assumptions

The pipeline previously resolved `StationData` spatially to an `ITradeCapable`, read its colony dimension and building/route positions,
read and wrote route results, inspected its import module, required an assigned citizen, counted and removed Trade Coins from combined
building/worker inventory, inserted delivered cargo, invoked shipment callbacks, and marked state dirty. Arrival credited the sending
station's existing inventory/economy, while `ExportData` and the station export module owned transit progress and persistence.

The endpoint API replaces only those remote operations with identity/coordinates, open state, import validation,
idempotent payment reservation/commit/release, idempotent shipment acceptance, delivery notification, and dirty notification. It does
not expose native building modules.

## Identity and lifecycle

Every endpoint is uniquely identified by its vanilla `GlobalPos`: its dimension and block position. Endpoint movement is not supported;
an endpoint at a new position is a different endpoint and must be registered separately. Persisted `StationData` records store an
explicit `NATIVE_COLONY` or `REGISTERED` kind so an unloaded endpoint can be resolved through the correct system without overloading a
colony ID.

Register the live adapter with `TradeEndpointRegistry.register` when its owning server block entity loads, and unregister the same
instance before it unloads. Both calls must occur on the server thread. Registration never loads a chunk or owns durable adapter data.
Registration returns a `TradeEndpointRegistrationResult`. A repeated call by the owning instance returns `ALREADY_REGISTERED`; a
different registered owner at the position returns `REGISTERED_ENDPOINT_CONFLICT`; and a native trade building at the position returns
`NATIVE_ENDPOINT_CONFLICT`. A missing registration resolves to `null`; an in-transit export remains persisted and retries after
the same identity registers again. Registrations are cleared on server shutdown.

Registration also makes the loaded endpoint visible to same-dimension native Trade Stations. Each station persists the endpoint as a
known destination when it first discovers it, so the endpoint remains visible through later temporary unloads and `unregister` calls.
Route discovery remains disabled until a player enables the endpoint on that station's connections screen. The station then evaluates
the endpoint through the normal `TradeRouteConnection` search, so one endpoint may attach to multiple stations.
When the block is permanently removed, call `TradeEndpointRegistry.withdraw` instead. Withdrawal cancels safe in-flight transactions
and removes every attachment; it returns `false` while cargo has been accepted but settlement is incomplete, and the block removal must
be deferred until a later retry succeeds.

Cancelling an export while its endpoint is offline hides the export immediately and retains a persisted cancellation tombstone until
the endpoint resolves and releases its payment reservation. This applies to native and adapter reservations; active adapter shipments
that have not been cancelled remain suspended until their endpoint registers again.

Each recurring dispatch has a persisted transaction UUID. Adapter transaction records must make reserve, commit, release, shipment
acceptance, and delivery notification safe to repeat across restarts. Prices are whole Trade Coin units; currency conversion belongs to
the adapter.

Native stations provide the same idempotency through a persisted transaction ledger. Completed and released native tombstones are kept
for seven colony days and capped at 512 terminal records; active reservations are never removed by the cap.

## Route integration and limitations

Adapters supply a mode-neutral physical route anchor through `getRouteStartPosition()`. The native station owns route discovery and
its `RouteConnectionResult` cache; successful discovery produces a canonical `TradeRoute`. Same-dimension adapter routes use the
normal multimodal search and may contain rail, tagged road, and eligible charted-water segments, including dock and interchange
handoffs. Rail and road discovery use the shared bounded, route-scoped chunk-loading policy.

The first API version supports same-dimension physical routes for adapters, including AIR routes. An AIR connection uses a
colony-owned Mooring Bay near the native station and a registered, sky-open Mooring Bay reachable from the adapter route anchor.
Directional Route Surveys installed at the departure Bay authorize each direction independently, so bidirectional trade requires a
survey in each Bay. Only the native sponsoring colony needs 3 if by Air research. The native-side Bay funds one-way native exports and
the outbound-plus-return gas cost for external-source purchases. Adapters do not expose native dimensional-linkage modules.

## Minimal implementation outline

An adapter exposes a stable `GlobalPos` from `getTradeEndpointIdentity()` and a physical route anchor from
`getRouteStartPosition()`. It stores its offers, reservations, accepted
transaction IDs, and settlement state in its own durable block-entity data. Its `acceptShipment` inserts cargo only when the UUID is new; `reservePayment`
debits or escrows backing currency only when the UUID is new; `commitPayment` finalizes that escrow; and `releasePayment` refunds it.
Adapters do not implement or duplicate the native route cache.

The owning block entity should follow this lifecycle:

```java
public void onLoad()
{
    TradeEndpointRegistrationResult result = TradeEndpointRegistry.register(adapter);
    if (result != TradeEndpointRegistrationResult.REGISTERED
        && result != TradeEndpointRegistrationResult.ALREADY_REGISTERED)
    {
        // Report the position conflict and keep the adapter inactive.
    }
}

public void setRemoved()
{
    TradeEndpointRegistry.unregister(adapter); // Temporary unload only.
}

public boolean tryPermanentRemoval()
{
    return TradeEndpointRegistry.withdraw(adapter); // Retry when false.
}
```

The adapter must durably store a record keyed by each transaction UUID. `reservePayment` creates or returns a `RESERVED` record,
`acceptShipment` inserts cargo only while changing its persisted `cargoAccepted` flag from false to true, `commitPayment` changes the
matching reservation to `COMMITTED`, and `releasePayment` changes only a `RESERVED` record to `RELEASED` while refunding once. A
released or committed UUID must never be reused; Trade Post supplies a new UUID for a later recurring dispatch.

The shared native paths are station discovery/storage, offer matching, MineColonies export requests, stationmaster dispatch, route
search and validation, `ExportData` transit/visualization/persistence, destination acceptance, native seller credit/accounting, and
restart recovery.

## Import offers and client display

Adapters publish immutable `TradeEndpointImportOffer` snapshots from `ITradeEndpoint.getImportOffers()`. An offer ID remains stable
while the logical demand exists; its revision changes whenever price, quantity, or other material terms change. Prices are total whole
Trade Coin amounts for the batch and quantities must be positive. The endpoint must return fresh values or an immutable snapshot and
must never expose mutable endpoint-owned `ItemStorage` or `ItemStack` state. `acceptsImport` remains the authoritative validation just
before dispatch, so removing an offer prevents a new shipment without invalidating cargo that was already accepted.

The server includes adapter offer snapshots and `getTradeEndpointDisplayName()` results in the owning native station's normal building
view synchronization. The client combines those snapshots with native import-module views and creates the same `ExportData` through
the existing export message. It never accesses the live registry. This adds endpoint-name and offer fields to `StationView`'s network
payload and therefore requires matching updated server and client versions. `StationData` now writes an explicit endpoint kind; native
records from older worlds that omit it are read as `NATIVE_COLONY`.

Call `markTradesDirty()` when an offer is created, its price or quantity changes, it closes, or shipment reservation, acceptance, or
settlement changes its availability. The default adapter implementation refreshes only attached native stations and marks their normal
building/module views dirty. It does not scan colonies each tick or recreate configured `ExportData`.

## Connection policy and notifications

`mayConnect(StationData)` receives the prospective native Trade Station identity before a newly discovered adapter attachment is
persisted. An adapter can implement a one-station policy by accepting its first station, accepting repeat checks for that same identity,
and rejecting different identities. Trade Post does not impose a connection-count limit.

`onConnectionUpdated(StationData, TradeEndpointConnectionState)` runs on the server thread and reports connected, disconnected,
invalidated, and explicitly/permanently removed attachments. Callbacks may repeat and implementations must be idempotent. Temporary
`unregister` is an unload signal and deliberately creates no permanent-disconnection callback. Explicit unlink and successful permanent
`withdraw` report `REMOVED`, allowing an adapter to clear its selected station and admit another one.

The native sending station is the sole authoritative owner of route-cache data. `ITradeEndpoint` exposes no route-cache methods;
`RouteConnectionResult` and `TradeRoute` are internal results consumed by the native station and shipment pipeline.

## Optional on-demand activation

Register a `TradeEndpointWakeProvider` through `TradeEndpointWakeProviders.register` during mod initialization with the same
endpoint type used in the durable descriptor. Both callbacks run on the server thread and can service an unloaded endpoint.
`mayWake` must be a cheap, side-effect-free eligibility check. Trade Post rechecks it on a click from a player with the same
permissions as an export action. `requestWake` receives the authenticated player, can apply additional policy,
and must return a `TradeEndpointWakeResult`. `REQUESTED` confirms acceptance only. Readiness is still reported
through endpoint availability.

The provider owns the bounded activation duration, shared tickets, cooldown, readiness, and cleanup. Repeated clicks must
reuse a pending or active lease without extending it. Scheduled and requested activation can share the same tickets.
Keep `isOpenForTrade` false until the registered endpoint can service trades. Call
`TradeEndpointRegistry.markWakeStateDirty(identity)` when readiness or eligibility changes, including while unloaded.

Trade Post preserves outbound orders while an endpoint sleeps. The stationmaster can request their goods before it reopens
and prioritizes ready shipments once it opens. The normal route, payment, and settlement checks still apply.

## External source offers

An endpoint may also act as a seller by publishing immutable `TradeEndpointExportOffer` snapshots. `availableItems` is the total
available item count. Trade Post chooses a purchase batch of `min(item maximum stack size, availableItems)` and matches that exact
batch, item components, and total whole-Trade-Coin price against a native station's existing configured imports. Matching runs at most
once per offer and native station per colony day. No additional import configuration screen is used.

Offer enumeration is advisory. `reserveExportCargo` authoritatively binds the transaction UUID to the offer UUID, revision, exact
cargo, and exact price. The endpoint must distinguish an identical retry from UUID reuse with different terms, stale revisions,
unavailable stock, and temporary unavailability. A successful reservation removes that quantity from published availability.
`commitExportCargo` irreversibly transfers the reserved cargo into Trade Post's persisted shipment escrow; `releaseExportCargo`
restores only uncommitted cargo; and `settleExportPayment` idempotently credits the adapter economy after native Trade Coin payment is
committed. All operations and tombstones are adapter-owned durable state.

The destination native station persists and animates the inbound shipment using the normal route lifecycle in the reverse direction.
`ExportData.reverse` remains reserved for unpaid outpost returns; external purchases use the explicit
`EXTERNAL_SOURCE_PURCHASE` shipment kind. If destination inventory is full, native `insertOrDropByQuantity` behavior intentionally
drops overflow cargo into the world. Cargo insertion remains idempotent through the native transaction ledger.

Adapters normally only publish offers and let Trade Post match them automatically. `TradeEndpointShipments.submitExternalSourceShipment`
is the supported server-thread submission entry point for an explicit retry or future player-selected flow. It verifies registry
ownership, attachment authorization, destination import terms, endpoint availability, and transaction UUID compatibility before it
persists the shipment. It does not require a route to be usable immediately; the normal route state machine may wait for recovery.

Temporary endpoint unload suspends reservation, dispatch, arrival, or seller notification. Permanent withdrawal cancels reservations
that have not committed cargo. Withdrawal is refused after cargo commits until native delivery, payment commit, and seller settlement
are all acknowledged, preventing irreversible cargo or payment from being abandoned.
