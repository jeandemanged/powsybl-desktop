# Threading and background work

Paths `…/X.java` are relative to `src/main/java/com/powsybl/powsybldesktop/`.

## Rules

1. **Never run slow PowSyBl work on the JavaFX Application Thread** (network import/export, load flow, security
   and sensitivity analysis, violations computation, diagram rendering, search index build, map snapshot). Use a JavaFX `Service`
   creating a `Task`.
2. **UI and model updates happen on the FX thread** — in `setOnSucceeded` / `setOnFailed` / `setOnCancelled`
   handlers, or via `Platform.runLater` from threads that aren't a `Task` (`MapController`'s tile pool,
   `AbstractNetworkTask`'s release, the security and sensitivity analyses' cancel paths in `MainController.onSecurityAnalysis` and
   `onSensitivityAnalysis`).
   `MainModel`, `NetworkStudy` and the sub-models are not thread-safe and are FX-thread only. `Platform.runLater` is
   also used on the FX thread to defer work until after the current event or layout pass.
3. **IIDM is not thread-safe.** Any background job that reads or writes a *loaded* network is an
   `…/core/AbstractNetworkTask.java`. It marks the root network busy from task creation until `compute()` actually
   returns (even after a cancel, since most PowSyBl calls ignore interruption), released in the FX event reporting
   its result (before `setOnSucceeded`/`setOnFailed` handlers), so no edit can slip in between the end of the work and
   the handler storing its result (e.g. a search index missing a rename). It must be created on the FX thread,
   i.e. inside `Service.createTask()`. It also gives its thread the FX thread's working variant when an analysis has
   made variants thread-local (see [domain-and-persistence](domain-and-persistence.md)).
4. **Capture inputs on the FX thread** in `createTask()` (current container, parameter copies) and pass them into the
   task. Parameter objects edited in place by the parameters view must be copied first:
   `LoadFlowParameters.copy()`, `SecurityAnalysisRun.copyParameters(SecurityAnalysisParameters)`,
   `SensitivityAnalysisRun.copyParameters(SensitivityAnalysisParameters, SensitivityAnalysisMode)`,
   `ApplicationParametersJson.copy(...)` for SLD/NAD.
5. Plain `Task`s are only for work not touching a loaded network: network import (`NetworksController.runImport`,
   `runImports`, calling `NetworkIO.importNetwork`), sample networks (`loadSample`) and study loading
   (`StudyCommands`), whose networks aren't loaded yet (no study to mark busy); format detection of dropped files;
   the search box's Lucene query. Saving a study writes several root networks at once, so instead of an
   `AbstractNetworkTask` it marks each of them busy with `markBusy` before starting and releases them in its handlers
   (it can't be cancelled).

## The busy lock

- `MainModel.markBusy(network)` (returning an idempotent release action) / `NetworkStudy.busyProperty()` count running
  jobs per root network; `MainModel.networkBusyProperty()` mirrors the selected network's study.
- While busy, the UI must not edit the network:
  - Tables with editable columns bind `TableView.editable` to `networkBusyProperty().not()`
    (`AbstractEquipmentTableController.setSceneModel`, `AbstractNetworkObjectTableController`, and the tables
    extending `AbstractDisposableController` directly); custom editor cells follow via
    `TableColumnSupport.disableUnlessTableEditable`.
  - Detail views bind every `DetailPart`'s `editableProperty()` (`AbstractEquipmentDetailController`).
  - Structural edits (creations, removals, position edits) are refused by `NetworkChanges.apply` with a
    `main.networkBusy` error notification; the menus offering them (`EditMenus`, `TableEditActions`, the map's) are
    disabled.
  - Starting a load flow, security or sensitivity analysis is refused by `MainController.refuseIfBusy`
    (`main.networkBusy`); saving or loading a study by `StudyCommands.refuseIfBusy`; diagram switch clicks by
    `ContainerDiagram.onSwitchClick`.
  - The networks view disables merge/detach and its network fields (id, name, case date, forecast).
- `EditLockTest` verifies every table view's editors are disabled while busy and enabled after.
- The search box's background query only touches the Lucene index (`NetworkSearchIndex.searchCandidates`, which
  returns objects through the index's own id map); the filtering that reads the network (`Candidates.resolve()`, the
  containers having matching equipment) happens back on the FX thread.

## Canonical patterns

**Computation with notification** — `MainController.onLoadFlow`:

```text
check selection → use root network (never a subnetwork) → refuseIfBusy → copy parameters
Service { createTask() → new AbstractNetworkTask<>(mainModel, network) { compute() { LoadFlowRun.run(...) + violations } } }
add RUNNING notification (cancel = service::cancel)
setOnSucceeded → store result and violations in NetworkStudy, mainModel.setUpdate(), addReport, replace notification
setOnFailed    → LOGGER.error(...), replace with error notification + "view logs" action
setOnCancelled → replace with cancelled notification
study.trackComputation(service) → service.start()
```

Cancellable PowSyBl calls: `LoadFlow.run()`/`SecurityAnalysis.run()`/`SensitivityAnalysis.run()` block on `CompletableFuture.join()`, which
ignores interruption, so the code uses `runAsync(...)` + `Futures.await(future)`, which cancels the future on
`InterruptedException`. Follow the same approach for other `runAsync`-capable PowSyBl APIs. Keep the computation
itself in a toolkit-free class (`LoadFlowRun`, `SecurityAnalysisRun`, `SensitivityAnalysisRun`, `NetworkIO`) tested with plain JUnit; the
controller only wires it to the `Service`, the notifications and the study.

**Latest-wins rendering** — `ContainerDiagram.renderService`: a long-lived `Service` field restarted on each change
(`restart()` drops the previous result); rendering is lazy (only while the diagram is shown).
`MapController.networkDataService` follows the same shape.

**Coalesced computations** — `…/core/CoalescedNetworkComputation.java`: for a view's computation reading the
network, requested again on every edit of what it depends on (`ContingenciesController`'s instantiated contingencies,
the contingency ids `SensitivityFactorsController` and `LimitScalingsController` offer). Not latest-wins: a restarted
`AbstractNetworkTask` keeps the network busy until its work returns, so restarting on every edit (country check boxes
ticked one after the other, on a network where each evaluation takes seconds) would pile them up and keep analyses and
edits refused all along. It never restarts a running computation: the requests made meanwhile are coalesced into one
computation after it (its result dropped), and requests in quick succession wait until they pause (`DELAY`); the first
request for a network computes at once. Tests wait while `isPending()` (`ContingenciesControllerTest.mutate`).

**Large candidate lists** — `…/ui/form/ElementPickerDialog.java`: given a loader (`ElementPickerDialog.fromNetwork`,
an `AbstractNetworkTask` reading the network's candidates), the dialog opens at once, disabled with a "reading"
placeholder; a second, plain `Task` builds its entries (search text lower-cased once per candidate, not on every
search); both are cancelled when the dialog closes. Above `INSTANT_FILTER_MAX` candidates the search applies once the
typing pauses (`PauseTransition`). Every picker of the network's elements uses the loader (CRAC view, sensitivity
factors, explicit contingency lists); the sensitivity variable sets, read from the study, are passed as a list.

**Tracked services**: services that must survive a language reload or be cancelled when a network is removed are
registered on the `NetworkStudy` (`trackComputation`, `trackSearchIndexBuild`), not held only by a controller.
Controller-owned services are cancelled in the controller's `dispose()`.

**Results arriving after removal**: success handlers check the network is still loaded before storing anything
(see `MainController.ensureSearchIndex`, which closes an index whose network was removed meanwhile).

## Testing background code

`core/NetworkTaskTest` (plain JUnit, starts the toolkit with `Platform.startup`) covers the busy semantics of
`AbstractNetworkTask`. UI tests wait for FX events with `WaitForAsyncUtils.waitForFxEvents()` and mutate state inside
`interact(...)`.
