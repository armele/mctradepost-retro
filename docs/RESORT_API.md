# Resort Visitor API

The Resort Visitor API lets another Java mod reserve MineColonies Resort capacity for a physical `LivingEntity` or a logical visitor,
declare exact item demands, and apply a provider-owned benefit when Guest Services completes the vacation.

This document is normative. **Must** and **must not** describe requirements for integrations. Public API Javadocs are authoritative for
individual methods.

## Responsibility boundary

Trade Post owns reservation capacity, visit identity and state, immutable demands and delivered counts, relaxation-spot allocation, Guest
Services item extraction, common vacation income, statistics, advancements, persistence, cancellation, and same-dimension summoning.

The provider owns travel and entity AI, sitting behavior, the fate of supplied items, the visitor-specific satisfaction benefit, and any
mutable provider state. Trade Post never navigates or makes an external visitor sit.

## Minimal integration

Register one provider during mod initialization:

```java
public static final ResourceLocation PROVIDER_ID =
    ResourceLocation.fromNamespaceAndPath("examplemod", "villager");

ResortVisitorRegistry.register(PROVIDER_ID, new ExampleResortProvider());
```

Reserve a visit at a known Resort building:

```java
CompoundTag providerData = new CompoundTag();
providerData.putInt("version", 1);
providerData.putUUID("homeVillage", homeVillageId);

List<ItemStack> demands = List.of(new ItemStack(Items.COOKIE, 3));
ResortReservation request = new ResortReservation(
    PROVIDER_ID,
    villager.getUUID().toString(),
    villager.getDisplayName(),
    providerData,
    demands,
    Optional.of(villager.getUUID()));

ResortReservationResult result = ResortApi.reserve(resort, request);
UUID visitId = result.visitId().orElseThrow();
BlockPos relaxationSpot = ResortApi.acquireRelaxationSpot(resort, visitId)
    .position().orElseThrow();
```

The provider navigates the visitor to `relaxationSpot`, controls its sitting behavior, and calls `ResortApi.checkIn(resort, visitId)`.
Physical check-in succeeds only while the provider resolves the entity in the Resort dimension and it is within four Manhattan blocks of
its assigned relaxation spot. Logical visitors omit the entity UUID and check in without a proximity check; service occurs at the hut.

## Querying and recovering a visit

`ResortApi.getVisit(resort, visitId)` is read-only and returns a `ResortVisitQueryResult` with one of three outcomes:

- `FOUND` includes a defensive `ResortVisitSnapshot` containing the state, assigned relaxation spot, remaining demands, and whether the
  visit is physical.
- `VISIT_NOT_FOUND` means the supplied Resort no longer has an active visit with that ID. Completed and cancelled visits are removed, so
  this result does not distinguish those terminal outcomes.
- `INVALID_RESORT` means the supplied building reference is not a Resort. The provider should rediscover the correct Resort before deciding
  that its visit was lost.

Providers should persist `visitId` and query it after restart. A `RESERVED` physical visit must acquire a spot, navigate, and explicitly
check in again. `CHECKED_IN` and `PENDING` visits remain actively serviceable. `PROVIDER_ERROR` is retained for diagnosis and may be
cancelled explicitly. Do not probe visit state by calling mutating operations such as `checkIn`.

## Provider callbacks

`IResortVisitorProvider` callbacks execute on the server thread.

- `resolveEntity` must return the loaded `LivingEntity` in the supplied `ServerLevel`, or empty when unavailable.
- `onDemandSupplied` receives the actual extracted quantity. Ownership transfers only when the callback returns normally. The provider may
  consume, store, transform, or discard it.
- `onSatisfied` applies the visitor-specific benefit after the final demand and before common Resort rewards.
- `onCancelled` releases provider behavior when an unfinished visit is removed.
- `onCheckInLost` is called once after an actively serviceable physical visit loses its entity or resolves in another dimension. The
  default implementation does nothing, preserving compatibility for existing providers.
- `onSummoned` is called after a physical visitor has been teleported successfully to a safe position near the Resort. The default
  implementation does nothing, preserving compatibility for existing providers.

Callbacks must not retain mutable callback arguments. `onSatisfied` should be idempotent using `visitId`: a crash can occur after an
external side effect but before the Resort save completes.

If `onDemandSupplied` throws, Trade Post returns the item to Guest Services, then Resort inventory, then drops any remainder at the hut.
Delivery progress is not advanced and the visit enters `PROVIDER_ERROR`. If `onSatisfied` throws, common rewards are not granted and the
visit enters `PROVIDER_ERROR`.

## Identity and duplicates

- `providerId` identifies a registered integration.
- `visitorKey` is the provider's stable identity for a visitor.
- `visitId` identifies one vacation and is generated by Trade Post.
- `entityId` identifies an optional physical visitor.

The pair `(providerId, visitorKey)` may have only one active reservation among the colony's Resorts. A second is rejected with
`DUPLICATE_VISITOR`. Logical visitors must still provide a stable visitor key.

## Opaque provider data

`providerData` is an opaque, immutable `CompoundTag` snapshot. Trade Post persists it and supplies defensive copies but never interprets
it. It is appropriate for a provider schema version, external record ID, prior activity, or fixed parameters needed for the final benefit.

It must not contain Resort-owned state such as demands, delivered counts, visit state, assigned relaxation spot, or Resort position.
Mutable state belongs in provider entity data or `SavedData`, normally keyed by `visitId`. Providers should include their own schema version;
Trade Post separately versions its persistence.

## Demands

Demands are immutable after admission. Each `ItemStack` requires an exact item-and-components match and its count is the required quantity.
Guest Services may deliver a partial quantity and calls `onDemandSupplied` with the actual extraction. An empty list is valid and becomes
satisfied when Guest Services processes the checked-in visit.

## Relaxation spots

`acquireRelaxationSpot` reserves a tagged position exclusively and returns the same assignment on repeated calls. `releaseRelaxationSpot`
only frees it; it does not check out or cancel the visitor. A visitor may walk around and later acquire another spot.

The Java API deliberately says “relaxation spot.” “Station” elsewhere normally means a Trade Station. Existing Resort schematics retain
their legacy internal `relaxation_station` tag.

## Unloading, summoning, and logical visitors

When a `CHECKED_IN` or partially served `PENDING` physical visitor cannot be resolved, or resolves in another dimension, it returns to
`RESERVED` and its spot is released before `onCheckInLost` runs. The callback includes `ENTITY_UNAVAILABLE` or `WRONG_DIMENSION` and the
previous spot. Callback failure is logged without cancelling the visit. `SATISFYING` is synchronous and is not interrupted;
`PROVIDER_ERROR` remains unchanged for diagnosis.

After the entity loads again, the provider must acquire a spot, navigate, and explicitly check in. The Resort does not force-load visitor
or Resort chunks. If the Resort itself unloads, its processing pauses; the provider should reconcile with `getVisit` once both sides are
active.

`ResortApi.summon` only supports a physical visitor resolved in the Resort's current dimension. It chooses a safe position near the hut;
cross-dimensional summoning is unsupported. Logical visitors cannot be summoned. After the teleport succeeds, `onSummoned` receives the
visit context. If that callback throws, the failure is logged and the summon still returns `SUCCESS` because the visitor has already moved.

## Completion and cancellation

After `onSatisfied` succeeds, Trade Post increments completed-vacation statistics, triggers the standard advancement, generates configured
income, and removes the visit. Closing, destroying, or leaving a Resort without Guest Services cancels unfinished external visits and calls
`onCancelled`. Accepted items are not refunded because ownership already transferred.

## Integration checklist

- Test physical, logical, and empty-demand visitors.
- Test partial multi-item delivery and duplicate reservations across two Resorts.
- Restart while reserved, checked in, partially delivered, and satisfying.
- Unload and reload a physical visitor.
- Verify `onCheckInLost` fires once, releases the previous spot, and allows explicit recovery.
- Verify `getVisit` distinguishes a missing visit from an invalid Resort reference.
- Throw deliberately from callbacks and verify item recovery.
- Remove the provider mod temporarily and verify its NBT remains safe.
- Close the Resort and verify provider behavior is released.
- Verify same-dimension summon and cross-dimension rejection.
- Verify `onSummoned` fires after a successful teleport and callback failure does not report a failed summon.
- Make `onSatisfied` safe for a repeated visit UUID.
