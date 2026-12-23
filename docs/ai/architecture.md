# Architecture

Paths `…/X.java` are relative to `src/main/java/com/powsybl/powsybldesktop/`.

## Style

Not a textbook MVC/MVVM. The actual structure is:

- **One shared observable model** (`MainModel` + sub-models) holding JavaFX properties and observable lists.
- **FXML views with controllers** that read/mutate PowSyBl domain objects (`Network`, `Load`, ...) directly and
  react to model changes through property/list listeners.
- **Browser-like windows and tabs**: each tab has a history of routes, which drives the page it shows (see
  [windows.md](windows.md)).
- **No service layer, no DI framework.** Controllers call PowSyBl APIs themselves (off the FX thread when slow, see
  [threading.md](threading.md)). Logic worth testing without a stage is factored into plain classes outside `ui`
  (e.g. `SubstationDiagramRenderer`, `NetworkEdits` and the `network/edit` builders, `ContingencyListsIO`,
  `LoadFlowRun`, `LoadFlowConvergence`, `NetworkViolations`, `ApplicationParametersJson`, `MapNetworkData`).

## Package map

Code using JavaFX UI (`javafx.scene`, `stage`, `fxml`, `web`, ControlsFX, Ikonli) lives under `ui`, in packages named
after the features, with its FXML and scripts in the mirrored resource directory; the rest lives in feature-named
packages and is tested with plain JUnit. Outside `ui`, `javafx.beans`/`collections` (observable models) and
`javafx.concurrent`/`animation` (`AbstractNetworkTask`, `NetworkStudy`'s services, `LogsModel`'s flush timer) are
used, so tests of `core` start the toolkit with `Platform.startup`.

| Package | Responsibility |
|---|---|
| root (`…/`) | The shell: `Launcher`, `MainApplication`, `SplashScreen`, `Browser`, `BrowserWindow`, `BrowserTab`, `WindowToolBarController`, `Pages` (see [windows.md](windows.md)), `Computations` (the toolbar's Run actions), `NetworkJobs` (violations and search indexes, kept up to date in the background) |
| `core` | The shared state: `MainModel`, `NetworkStudy`, `RecentStudies`, `AbstractNetworkTask`, `CoalescedNetworkComputation` (a view's computation requested on every edit, see [threading.md](threading.md#canonical-patterns)), `NetworkStructureChange`, `NetworkChanges` (the funnel of every creation and removal, see [editing.md](editing.md#structural-edits)) |
| `navigation` | `Page`, `Route`, `NavigationHistory` (one per tab) |
| `network` | `NetworkIO` (import/export formats, format detection of a file, import and export with their reports), `NetworkAndReport`, `NetworkMerges` (what `Network.merge` would refuse, checked beforehand), `NetworkTieLines`, `ElementCandidate` (an element to pick, with its kind), `VoltageRegulations` (IIDM voltage regulation helpers), `VariantMultiThreadAccess` (variant switch around Open Load Flow's multi-threaded analyses), sample networks (`MapTestNetworkFactory`) |
| `network/edit` | Changing the network structure: `NetworkEdits` (applying modifications, ids proposed), what each creation builds from its values (`Containers`, `Injections`, `Branches`, `Topologies`, `LineModifications`, `NetworkObjects`, each with spec records; `Connection` for where a feeder is connected), `Removals` (what a removal takes along, and the removal itself), `PositionEdits`, `FeederOrders`, `Kinds` |
| `search` | `NetworkSearch` (kinds, container resolution), `NetworkSearchIndex` (Lucene) |
| `diagram` | `BaseVoltages` (base voltage ranges and colors as single line diagrams use them, for whatever colors equipment outside diagrams), `SubstationDiagramRenderer`, `NetworkAreaDiagramRenderer` |
| `map` | `MapNetworkData` snapshot, `MapTileRenderer` |
| `contingency` | `ContingencyListsIO` (JSON I/O), `ContingencyNames`, `ContingencyListKind`, `ContingencyElements` (element candidates and creation, validity, the ids an analysis runs), the editor's row models |
| `limitscaling` | Limit scalings: `LimitScalings` (limits computer for violation detection, JSON I/O, content comparison), `OlfLimitScalingSupport` (what Open Load Flow's security analysis does with a scaling), `AffectedLimits` (the editor's preview), `CriterionKind`, `LimitScalingTexts` |
| `loadflow`, `security`, `sensitivity` | The runs (`LoadFlowRun`, `SecurityAnalysisRun`, `SensitivityAnalysisRun`: report, cancellation, OpenLoadFlow's variant switch, parameter copy, pre-contingency monitor), result/report records, `LoadFlowConvergence`; sensitivity factor matrices, their JSON, Open Load Flow's support of them and the elements it accepts (`SensitivityElements`), result rows, type names |
| `rao` | OpenRAO remedial action optimization: `RaoRun` (search tree RAO, directly or through FastRAO; on copies of the network and the CRAC, pre-run checks, parameter copy), `RaoParametersSupport` (the RAO parameters' extensions, optional sections, JSON), `RaoResultRows` (the results view's rows), `CracIO` (CRAC import in every format, JSON), `CracImportParameters` (a format's per-file import values), `CracCreationParametersSupport` (the CRAC Creation tab's tables), `CracGenerator` and `CracGeneratorSettings` (CRAC generation from the network), `TableRows` (text cells parsing), `CracElements` (elements missing from the network), `CracEdits`, `CnecEdits`, `NetworkActionEdits`, `RangeActionEdits`, `UsageRuleEdits` and `UsageLimitEdits` (CRAC edits within OpenRAO's API), `RaoResultAndReport`, `RaoFailedException` |
| `violations` | `NetworkViolations` (flow and voltage limit violations of the network's state), `FlowViolation`, `VoltageViolation` (also built from a security analysis' violations), `Loading`, `VoltageRange`, `ViolationTexts` (how violations read in the views) |
| `parameters` | `ParametersModel`, `ApplicationParameters` record, `GuiParameters` (with the map's `Basemap`, ...), `DesktopSldParameters`/`DesktopNadParameters` (PowSyBl's diagram parameters plus desktop-only fields), `ApplicationParametersJson`, `ParametersConfigFile` |
| `notification` | `Notification` record, `NotificationAction`, `NotificationStatus`, `NotificationsModel` |
| `logs` | `LogsModel` (Logback appender → observable list) |
| `study` | Study files: `Study` (capture from / restore to `MainModel`), `StudyArchive` (`.psbx` zip write/read), see [domain-and-persistence.md](domain-and-persistence.md#studies) |
| `memory` | `MaxHeapConfig` (the launcher `.cfg`'s `-Xmx` line) |
| `reports` | `PowsyblDesktopReportResourceBundle` registering `reports(_fr).properties` |
| `utils` | `Messages`, `Labels`, `ListenerManager`, `LanguagePreferences`, `Futures` (waiting on a PowSyBl future so that interruption cancels it), `UserGuide` (where the built user's guide is) |
| `ui` | `AbstractDisposableController`, `DisposableController` |
| `ui/window` | A view's tab: `SceneModel`, `SceneView`, `Navigator`, links (`Links`, `WebClicks`, `DragGesture`), `InnerTabs`, dialogs (`TabDialog`, `DialogLayer`); see [windows.md](windows.md) |
| `ui/controls` | Reusable controls and helpers: `CopyButtons`, `FullRowMenuItems` (menu entries with a label as content, e.g. to drag, clickable on their whole row), `DateTimePicker`, `SearchableCheckComboBox`, `TableAutoFitLimiter` (the skin of every table: auto-fit row scan capped, first fit of a column at most 30 % of the window's width, titles never truncated when first laid out, refit on demand, a column filling the width left), `ColumnTitles` (titles on two lines: the security analysis results'), `FormGrid` (two-column label/field form grid, compact fields), `RowsTableEditor` (a list, map or nested structure as editable text rows), `TreeItems`, `FileChooserPreferences`, `CountryGroup` and `VoltageIntervalGroup` (equipment criterion pickers of the contingency and limit scaling editors, rows of a `FormGrid`) |
| `ui/form` | Editing building blocks shared by tables, detail views, creation dialogs and the contingency editor: `TableColumnSupport` (cell factories), `CellFields` (in-cell editors), `DetailForm` + `DetailPart` + `DetailTables` + `DetailSections` (form grids and their common sections), `CreationForm`, `TerminalPickerDialog`, `ElementPickerDialog` (picks among `network/ElementCandidate`s, loaded off the FX thread, filtered by text and kind: the sensitivity factors editor, the CRAC view, explicit contingency lists), `RemovalDialog` |
| `ui/network` | `NetworksController` (load/import/export/merge/detach networks), `SubstationsController` (tree + SLD/NAD tabs + embedded tables), `ContainerDiagram` (a container's SLD/NAD, its rendering and JS callbacks), `DropImportDialog` |
| `ui/network/tables` | One controller per equipment table and their bases (`AbstractEquipmentTableController`, `AbstractBusesController`, `AbstractNetworkObjectTableController`), `EmbeddableEquipmentTable`, `ViolationColumns` (columns of the Violations and Security Analysis Results views), `FlowViolationsController`, `SensitivityAnalysisResultsController`, `RaoResultsController`, `ColumnVisibilityToolbarController`, `TableEditActions` (a table's context menu: details, creations, removal), edit dialogs (`GeographicalTagsDialog`, ...) |
| `ui/network/detail` | Equipment detail views, one `AbstractEquipmentDetailController` subclass per equipment type, opened by `EquipmentDetails.open`, and their reusable parts: `EquipmentSymbol`, `ReactiveLimitsPane` + `CapabilityChart`, `TapChangerPane`, `ExtensionsPane` + `ExtensionEditors`, `KeyValueTablePane` (properties, aliases), `CoordinatesPane`, `HvdcDetails` |
| `ui/network/edit` | Creation dialogs (`CreateDialog` + `ui/form/CreationForm`, `ConnectionSection`, `VoltageLevelChoice`) per family (`ContainerCreations`, `InjectionCreations`, `BranchCreations`, `NetworkObjectEdits`, `TopologyEdits`, `LineEdits`), and the menus offering them everywhere (`EditMenus`) |
| `ui/network/limits` | `OperationalLimitsPane`: an equipment's operational limits groups, read-only with violations highlighted (`FlowViolationsController`) or editable (detail views) |
| `ui/network/search` | `SearchBoxController` (reusable search box) |
| `ui/diagram` | `DiagramPaneController`: reusable WebView viewport (zoom, fit, PNG/SVG export); `MapBaseVoltages` (per base voltage filter checkboxes, in the map and the GUI parameters) |
| `ui/map` | Map view: `MapController`, `map.js` + Leaflet |
| `ui/contingency` | Contingency lists editor (`ContingenciesController` and its inline forms) |
| `ui/limitscaling` | Limit scalings editor (`LimitScalingsController`, `LimitScalingFormController`) |
| `ui/sensitivity` | Sensitivity factors editor (`SensitivityFactorsController`: matrices and variable sets with their forms) |
| `ui/rao` | CRAC view (`CracController`: instants, contingencies, CNECs, remedial actions, details, import report; new CRAC, import, generation, export, removal, edits), `InstantForm`, `ContingencyForm`, `FlowCnecForm`, `NetworkActionForm` and `RangeActionForm` (editable details, `FormFields` their shared field helpers, `UsageRulesPane` the remedial actions' usage rules), `UsageRuleDialog`, `NewCracDialog`, `NewInstantDialog`, `AddFlowCnecsDialog` and `CracImportDialog` (a CRAC format's import parameters) |
| `ui/parameters` | Parameters view and its tabs (`AbstractDiagramParametersController`, also the base of the GUI, sensitivity analysis, RAO, CRAC Creation and CRAC Generator tabs; `ParameterFormBuilder` for importer/exporter parameters) |
| `ui/notification` | Overlay popup and history panel (`NotificationOverlay`, `NotificationView`, `NotificationsController`) |
| `ui/report` | Report viewer (`ReportsController`, `ReportNodeViewController`, `ReportNodeTreeCell`) |
| `ui/logs`, `ui/memory`, `ui/about` | Logs, memory and About pages |
| `ui/theme` | `AppTheme`: the AtlantaFX themes of the Theme menu, applied as the user agent stylesheet and persisted with the Java Preferences API |
| `ui/study` | ☰ > Save Study / Load Study / Recent Studies: `StudyCommands`, `SaveStudyDialog` |

`src/main/java-templates/…/util/PowsyblDesktopVersion.java` is filled in at build time by the
`templating-maven-plugin` (declared in `pom.xml`, configured by `powsybl-parent`).

## Enforced layering

`src/test/java/com/powsybl/powsybldesktop/ArchitectureTest.java` (ArchUnit) checks, by package only, that each layer
uses only the layers below it (from top to bottom):

| Layer | Packages |
|---|---|
| Shell | the root package: `Launcher`, `MainApplication`, `SplashScreen`, `Browser`... |
| UI | `ui..` |
| State | `core`, `navigation`, `logs`, `study` |
| Domain | `network..` (`network.edit` included), `search`, `diagram`, `map`, `contingency`, `limitscaling`, `loadflow`, `security`, `sensitivity`, `rao`, `violations`, `memory`, `parameters`, `notification` |
| Base | `utils`, `util`, `reports` |

Every class must be in a layer: a new top-level package fails the test until it is added to one. The test also checks
that:
- nothing outside the shell and `ui` uses JavaFX UI (`javafx.scene`, `javafx.stage`, `javafx.fxml`, ControlsFX,
  Ikonli);
- no packages depend on each other in a cycle;
- only the shell and `SceneModel` use a `NavigationHistory` directly;
- only the shell creates a `Stage`, and nothing uses JavaFX's `Dialog` (see [windows.md](windows.md#dialogs)).

The layering, JavaFX and cycle rules cover test classes too, so a test lives in the package of what it tests:
test helpers needing JavaFX go under `ui` (`ui/testutil`), and a test exercising a view of an upper package (e.g. a
network view in a browser window) goes in that package, not the lower one. The last three rules cover
production code only.

Every rule is strict: fix the dependency, never weaken a rule or exempt a class to make a change pass. Views never
reference `MainApplication`: resources are loaded relative to the class next to them (or by absolute path for the
root's `styles.css` and logo), and the window title is `MainModel.APP_TITLE`.

## Entry point and lifecycle

- `…/Launcher.java` → `Application.launch(MainApplication.class)` (separate launcher class so the jar runs on the
  classpath without JavaFX modules).
- `…/MainApplication.java#start`: applies the persisted language, creates the single `MainModel`, restores the
  parameters config file, shows `SplashScreen`, then starts the `Browser` on the primary stage.
- `…/Browser.java` owns the windows and tabs, `…/Pages.java` the view of each page: see [windows.md](windows.md).
- `…/WindowToolBarController.java` is each window's toolbar and its ☰ menu, shown left of the tabs; its **Run** actions are in `…/Computations.java`,
  saving and loading studies in `ui/study/StudyCommands`.
- In that toolbar, a button with an arrow opens a menu and one without opens a page: no split button, no button whose
  icon or target changes. It is a `ui/controls/CollapsingToolBar`: when narrow, its groups lose their texts in turn
  rather than overflowing. A new button there needs an icon, and its place in `setCollapsibleGroups`.
- A language change reloads every window and tab, with the same `MainModel`
  (see [windows.md](windows.md#language-reload)).

## Shared state: `MainModel`, `NetworkStudy`, `SceneModel`

`…/core/MainModel.java` holds: loaded root networks (`getNetworks()`), an `updateProperty()` timestamp fired after any network mutation (`setUpdate()` /
`setUpdate(VoltageLevel)`), `markBusy(network)` (returns an idempotent release action), reports, the `Routes`, and the sub-models
`ParametersModel`, `NotificationsModel`, `LogsModel`, `RecentStudies`.

`…/core/NetworkStudy.java` holds everything per loaded root network: LF/SA/sensitivity/RAO results, cached limit violations,
contingency lists and limit scalings and their enabled flags, sensitivity factor matrices and variable sets, the CRAC, running computation and index-build services, search indexes, Map views,
busy count. `MainModel.getStudy(n)` resolves a subnetwork to its root and throws if the network is not loaded. Studies
are created by `addNetwork`/`detachSubnetworks` and disposed (services cancelled, indexes closed) by `removeNetwork`.

`…/ui/window/SceneModel.java` is what a view controller receives (`SceneView.setSceneModel`): the shared `MainModel`
plus what is its tab's own: the network shown (`networkProperty()`, may be a subnetwork) with its busy and search index
states, the history and navigation entry points (`open`, `navigate`, `record`, `selectRow`), the dialogs, and the
diagram zoom, fit and depth.

Rules:
- New per-network state goes in `NetworkStudy`, not in a `Map<Network, ...>` elsewhere.
- New state depending on the tab showing a view goes in `SceneModel`.
- After mutating a network value from the UI, call `mainModel.setUpdate()` (or `setUpdate(voltageLevel)` when the
  change is confined to one voltage level, which lets the search index refresh only that level's buses); table and
  detail view editors already do (see [editing.md](editing.md#editing-cells)). Views refresh from `updateProperty()`.
- Collections exposed to views are unmodifiable views cached in a field (see the comment in
  `navigation/NavigationHistory.java` on why a fresh unmodifiable wrapper per call can silently stop forwarding).

## Navigation

- Views never load other views. They open a route: `sceneModel.open(sceneModel.routes().object(...), target)`, the target
  being given by the link clicked (see [windows.md](windows.md#links)).
- `NavigationHistory.navigate` drops a route equal to the current one. Navigating sets `currentRouteProperty()` to `null`
  before the new route, so that firing an equal one again is still seen: listeners must ignore `null`.
  `MainModel.setStructureChange` does the same.
- `BrowserTab` follows its history: it keeps the view when it can show the new route, else loads the one registered in
  `Pages`, then has it show the route.

**Adding a page**: add a `Page` constant with its name in routes; register its view in `Pages` (`registerTable` for an
equipment table, `registerView` for a view without state of its own, `register` otherwise); if it needs more than a
network and an object, add a builder and a reader to `Routes`, and its title to `Routes.describe`; add its toolbar entry
in `WindowToolBarController`/`window-toolbar.fxml` as a link; add the label keys in both bundles. `PagesTest` loads every
page without network.

## Controller lifecycle

- Swappable controllers extend `…/ui/AbstractDisposableController.java` (implements `DisposableController`) and
  get a `ListenerManager`. Register model listeners with `listenerManager.listen(observable, listener)` so that
  `dispose()` detaches them when its tab shows another page or closes. Override
  `dispose()` to also stop services, dispose included sub-controllers (e.g. `searchBox().dispose()`), and call
  `super.dispose()`.
- Model injection is a setter called right after FXML load:
  - `setSceneModel(SceneModel)` for views implementing `SceneView` (tables, substations, map, contingencies,
    reports, ...);
  - `setMainModel(MainModel)` for `NotificationsController` (`NotificationOverlay` takes its owner window and dismiss
    callback through its constructor);
  - `setModels(LogsModel, ParametersModel)` for `LogsViewController`.
- `@FXML private void initialize()` configures controls that don't need the model; work depending on the model
  happens in the model setter.
- `ListenerManager` cannot detach a single listener. Listeners on an object that changes with the tab's network
  (e.g. its `NetworkStudy`) go through a child manager (`listenerManager.child()`), disposed on each change and by the
  parent on `dispose()`, as in `ui/rao/CracController.java`; `listenInvalidations` takes an `InvalidationListener`.
  Listening through the main manager instead leaks one listener per network visited, acceptable only when a stale
  callback is a no-op, as in `ui/contingency/ContingenciesController.java` (whose refresh always reads the current
  network's lists).

## Notifications

User-facing outcome of any background or failing operation is a `notification/Notification.java` record in
`mainModel.getNotificationsModel()`:

- Start: `Notification.createRunning("key", service::cancel)` → `add`.
- End: `replace(running, Notification.createSuccess|createPartialSuccess|createError(running.startTimestamp(), "key",
  actions...))`, or `createCancelled(running.startTimestamp(), "key")` (no actions).
- Immediate errors: `add(Notification.createError(Instant.now(), "key"))`.
- Messages are bundle keys resolved at render time; `{0}` is the elapsed time, extra args via `withMessageArgs`.
- Actions (`NotificationAction("key", event -> ...)`) typically navigate to `LOGS` (on failure) or to a report/results
  view.

Canonical example: `Computations.runLoadFlow` and `NetworksController.runImport`.

Exceptions nothing handles are reported by `…/core/UnexpectedErrors.java` (logged with their stack trace and notified
as `main.unexpectedError` with a "View logs" action; the same error repeated back to back is notified once):

- `UnexpectedErrors.install` (in `Browser`, the shell owning navigation, which the "View logs"
  action needs) sets the JVM's default uncaught exception handler, which JavaFX calls for exceptions escaping FX event
  handlers, and which other threads reach too. It still passes exceptions on to the handler it replaced: TestFX's in
  UI tests, failing them as before. Don't catch exceptions just to swallow them: a PowSyBl call throwing in a menu
  action or a cell commit shows up this way. `report` and `guard` hand theirs to that same handler.
- Methods called from a WebView's script (`sld.js`, `nad.js`, `map.js`) wrap their body in `UnexpectedErrors.guard`
  (all but `MapController.requestTile`, which only hands the work to the tile pool):
  WebKit turns their exceptions into script errors the handler never sees (and `window.onerror` only gets
  "Script error."). The value-returning overload takes the fallback returned when the body throws.
- Background `Service`s without a dedicated failure notification (diagram rendering, map data, violations, the search
  box query) call `UnexpectedErrors.report` in `setOnFailed`; so does a map tile thread, an executor keeping a task's
  exception in a `Future` nobody reads.

## Reports and logs

- PowSyBl `ReportNode`s are created by the toolkit-free runs (`LoadFlowRun`, `SecurityAnalysisRun`,
  `SensitivityAnalysisRun`, `NetworkIO`) with
  `ReportNode.newRootReportNode().withAllResourceBundlesFromClasspath().withMessageTemplate("desktop.xxx").withTimestamp()`,
  templates defined in `reports.properties` and `reports_fr.properties` (registered by
  `reports/PowsyblDesktopReportResourceBundle.java` via `@AutoService`). Controllers pass completed reports to
  `mainModel.addReport(...)`; `ReportsController` shows them.
- The `reports` bundle is separate from the UI `i18n/messages` bundle; do not merge them. Report keys are global
  across all PowSyBl report bundles on the classpath, hence one prefix per library, as PowSyBl does (`core.*`,
  `olf.*`): ours is `desktop.<camelCaseName>`.
- Logging uses SLF4J (`LoggerFactory.getLogger(X.class)`), backed by Logback (`src/main/resources/logback.xml`).
  `LogsModel` captures root-logger events as `LogEntry` snapshots (sequence number, timestamp, level, formatted
  message, followed by the stack trace as text when logged with an exception — never the event itself, whose
  arguments/throwable would retain e.g. closed networks) in a concurrent queue, flushed once per second by a `Timeline` into the
  observable list (capped at 20,000) shown by the Logs view.
