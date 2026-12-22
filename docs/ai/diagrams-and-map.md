# Diagrams and the map (WebView views)

Paths `…/X.java` are relative to `src/main/java/com/powsybl/powsybldesktop/`; scripts sit in the mirrored resources
package. Both views run JavaScript in a JavaFX `WebView`, whose WebKit renders some things differently from a browser:
when one looks wrong, snapshot it rather than reason from the source (see
[build-and-testing.md](build-and-testing.md#debugging-rendering)).

## JavaScript ↔ Java

- JS → Java callbacks go through `window.controller` (`JSObject.setMember("controller", this)` once the page has
  loaded). Callback methods are public and commented as called from JS (`@SuppressWarnings("unused") // used by JS` in
  `ContainerDiagram`, `// called from map.js` in `MapController`). Keep the scripts and these method names in sync:
  - `ui/network/sld.js` → `…/ui/network/ContainerDiagram.java`: `isClickableEquipment`, `onEquipmentClick`,
    `onEquipmentContextMenu`, `onBackgroundContextMenu`, `onSwitchClick`, `onFeederTopBottomClick`;
  - `ui/network/nad.js` → the same `ContainerDiagram` (area kind, each callback branching on it): `isClickableEquipment`,
    `onEquipmentClick`, `onEquipmentContextMenu`, `onBackgroundContextMenu`;
  - `ui/map/map.js` → `…/ui/map/MapController.java`: `requestTile`, `cancelTile`, `onTileLoad`, `hitTest`,
    `onMapClick`, `onMapContextMenu`, `onViewChanged`, `onPlace`, `onEditChanged`, `onEditContextMenu`, `openLink`.
- Leave the `JSObject` removal warnings as they are: on the classpath, `netscape.javascript.JSObject` resolves to JDK 25's
  `jdk.jsobject` module, deprecated for removal, rather than JavaFX's own copy (`org.openjfx:jdk-jsobject`), which is
  not deprecated and is what runs. Each use carries `@SuppressWarnings("removal")` with a comment saying so; don't
  rewrite the calls or hide the JDK module from `javac` (`--limit-modules`) to get rid of them.
- A callback's exception would only become a script error: callbacks wrap their body in `UnexpectedErrors.guard` (see
  [architecture](architecture.md#notifications)); a new one must too.
- Java → JS is `webEngine.executeScript(...)` calling the scripts' global functions.

## Diagrams (SLD / NAD)

- Diagrams are SVG produced off the FX thread by `SubstationDiagramRenderer` / `NetworkAreaDiagramRenderer` and
  injected by `DiagramPaneController` (zoom, fit, PNG/SVG export) into an HTML shell in a `WebView`.
- The page follows the application's theme (`DiagramPaneController.applyTheme`, on each page load and, through
  `ContainerDiagram`'s listener on `AppTheme.currentProperty`, on each theme change): a `style#appTheme` element in the
  page's head sets its background to the theme's and, in a dark theme, redraws in the theme's text colors what PowSyBl's
  SLD and NAD stylesheets draw in black or other dark colors (labels, switches, quantities, the NAD's text halos),
  voltage level colors kept. Its rules are prefixed with `#svgContainer` to win over the SVG's own `<style>`. A PowSyBl
  upgrade adding dark-colored classes needs them added there. Exports draw the SVG alone, so stay as PowSyBl styles
  them, on white.
- PNG export (copy/save) never snapshots the `WebView`, which would give only the viewport at screen resolution:
  `DiagramPaneController.rasterize` has the page draw the whole SVG on a canvas at 2x its pixel size (longest side
  capped at 8192 px by scaling down, never cropping) and hand back `toDataURL` through a bridge object. It is
  asynchronous, and failures are notified through `UnexpectedErrors`.
- `…/ui/network/ContainerDiagram.java` is a container's diagram, used by the substations view's tabs and by separate
  windows: its `renderService` is a latest-wins `Service` (see [threading.md](threading.md#canonical-patterns)), it
  copies the GUI decimals into each render's parameters copy (see
  [domain-and-persistence.md](domain-and-persistence.md#parameters)), and it answers the SLD's clicks and context
  menus (switch clicks are refused while the network is busy).
- In `sld.js`, `clickAction` is the single answer to what a click on an element does: the click runs it, and the
  pointer cursor shows exactly where it isn't null (feeders, switches, then `ContainerDiagram.isClickableEquipment`
  up the element's ancestors). Busbars, a thin line, get a wider transparent line in their group to catch the
  pointer, and switches, transformers and feeders (small, drawn unfilled or with holes, so that only their strokes are
  hit) a transparent padded rect over their symbol, label excluded, first in their group. These hit areas are added
  by the script's `diagramInjected`, which `ContainerDiagram` calls right after each injection
  (`DiagramPaneController.setOnInjected`), in the same FX thread call: a `MutationObserver` on `svgContainer`, used
  before, sometimes ran after the next script, or never. SVG exports use the rendered string, not the page.
- What clicks open (details, other voltage levels): see [editing.md](editing.md#equipment-detail-views).
- The network area diagram's metadata maps SVG ids to equipment: `NetworkAreaDiagramRenderer.DiagramRender.equipmentIds`
  flattens it into one map, a voltage level for its circle, buses and label (a bus's own equipment id is a bus view
  bus, a boundary node's its boundary line), a branch or injection for its drawing and its values (arrows and labels
  are drawn in a separate `nad-edge-infos` group, so their ids are mapped explicitly). `nad.js` walks up from the
  right-clicked element to the first id `ContainerDiagram` resolves; a label is HTML in a `foreignObject` carrying the
  label's id. Edges get a wider transparent copy of each `nad-edge-path` to catch the pointer, like busbars in
  `sld.js` (in its `diagramInjected`), and the unfilled winding and injection circles `pointer-events: visible` so
  that their inside is hit. Centering on a voltage level navigates the main window (recording the current area diagram first, so Back
  returns to it) or, in a separate window, retargets that diagram, as following a feeder does in the SLD.
- NAD clicks (`ContainerDiagram.areaClickAction`, also deciding the pointer cursor like `sld.js`'s `clickAction`): a
  voltage level other than the shown one centers on it; a branch drawn as a half line (`DiagramRender.hiddenEndIds`,
  from the edge metadata's invisible side) centers on the voltage level beyond the depth it leads to, which wins over
  its details; other equipment with a detail view opens it.
- Whenever the NAD's container changes (clicks, menus, navigation, Back), the next render keeps the previous diagram's
  voltage levels and labels in place (`FixedLayoutFactory` around the force layout, positions keyed by equipment id,
  those not drawn any more ignored) when `GuiParameters.isNadKeepPositionsWhenCentering` (default on: an application
  behavior, not a PowSyBl NAD parameter, so it lives with the GUI parameters, under `gui.networkAreaDiagram`); any other
  re-render (depth, parameters, network update) lays it out afresh, so pins don't accumulate. The geographical layout
  ignores pins. That render then calls `nad.js`'s `animateCenter`: a ring travels from the previous center's voltage
  level (if drawn, else none) to the new one's, scrolling the page along (a no-op when fitted), then outlines the new
  center (each voltage level of a substation) for `HIGHLIGHT_MS`, fading like the SLD's highlight. The rings are HTML
  divs in `svgContainer`, in page coordinates, so the next injected diagram removes them.
- `ContainerDiagram.highlight(container, equipment)` outlines equipment in green for 4 s, fading out over the last
  one: right away if that container's diagram is shown and rendered, else at its next render (any render drops a
  pending highlight). Used for the substations view's search matches, and when following a feeder to its other end's
  voltage level (click or **Go to**, main or separate window), where the same equipment's feeder is outlined so the
  user sees where they come from. Nodes are found in the `GraphMetadata`, then `sld.js`'s `highlightNodes` outlines
  them by SVG id. Ids drawn differently from the equipment: a converter station's node has its HVDC line's equipment
  id (matched by `getUnescapedId`, only set for those), a paired boundary line is drawn as its tie line, a bus view bus
  as its busbar sections (node breaker) or configured buses (bus breaker). The outline is a rect appended to a
  feeder's `sld-extern-cell` (whole column down to the busbars) when it's the cell's only feeder, else to the node
  itself; it doesn't survive a re-render.

## Map view

- The map does not draw the network in JavaScript: tiles are rendered in Java (`MapTileRenderer`) on a thread pool
  from an immutable `MapNetworkData` snapshot (built off the FX thread by `MapController.networkDataService`); Leaflet
  only displays tiles. Results come back with `Platform.runLater`. The loading pane only shows when a snapshot
  rebuild takes over 300 ms (`loadingPaneDelay`), so quick refreshes don't flash it.
- Hover and clicks are hit-tested in Java (`MapNetworkData.hitTest`): a few pixels of tolerance around substation
  markers and line strokes, substations winning over lines.
- The map shows the selected network's root network with all its subnetworks, in any window (see
  [windows.md](windows.md#network-binding)).
- Limit violations are warning bubbles drawn in the same tiles, on top, from `MapNetworkData.violationMarkers`, built
  with the snapshot from the study's cached `NetworkViolations` (base case) and its last `SecurityAnalysisResult`
  (post-contingency, converted like the Security Analysis Results view does, skipping failed states; see
  [domain-and-persistence.md](domain-and-persistence.md)): flow ones on their line, tie line or unpaired boundary
  line, transformer ones on the transformer's substation, voltage ones on their voltage level's substation; equipment
  not drawn gets none. Each marked violation has a `MapViolationLayer` (base case or contingency, flows or voltages),
  shown or not from its own checkbox, a GUI parameter like the hidden base voltages. A bubble is red when some of its
  shown violations are base case ones, orange when all follow contingencies. It hits as what it marks, before anything
  else; the hover tooltip lists the shown violations, base case first then at most 10 contingency ones (most severe
  first, flows before voltages), formatted by `MapController` when hovered (current decimals), and set as text by
  `map.js`, never HTML.
- Flows ("Show flows", a GUI parameter, on by default) are drawn in the same tiles, so they cost nothing per frame at
  any network size (moving arrows were considered and dropped: animating tiles means re-encoding them every frame).
  `MapNetworkData` holds per drawn line its base case overload and the chevrons at its first and last points (signed:
  along or against the points), computed per end from that end's P (entering the line: pointing away from the end)
  and that side's loading from the cached `NetworkViolations` (`getLoading(id, side)`: the worst violated limit, else
  the most loaded of current, active and apparent power limits, never recomputed): 1 to 4 chevrons, one per started
  25 %, capped at 4 (overloaded lines included), a single one without limits, none where P is 0 or unknown (no load
  flow). `LinePosition` doesn't guarantee its
  order: which route end is side 1 is found from both substations' positions (only the substation end's for a route
  ending at a boundary point, whose chevrons follow `Boundary.getP()` and the substation side's loading), never assumed: a substation without position, both at the
  same position, or route ends as near one substation as the other leaves the line without chevrons. `MapTileRenderer` draws overloaded lines' red highlights
  below all lines, then the lines, then the chevrons near each end of lines long enough on screen for both ends' four.
  Chevrons have a fixed pixel size up to zoom 10, then grow by 1.25 per level (at most 2.5 times, `chevronSize`), so they
  don't look lost along long lines when zoomed far in; their offset from the line end grows with them.
  Overloaded lines are hit as wide as highlighted.

### Leaflet in a WebView

Leaflet's files are unpacked from the `org.webjars:leaflet` dependency (scope `provided`, `leaflet.version`) at build
time - not checked in: the `unpack-leaflet` execution of `maven-dependency-plugin` (`generate-resources`) extracts
`leaflet.js`/`leaflet.css` into `target/classes/…/ui/map/`, where `MapController` reads them as classpath resources.
- Its `<includes>` and `<outputDirectory>` must stay on a single line with no surrounding whitespace: an indented value
  silently matches nothing, the unpack "succeeds" with zero files. `MapControllerEmptyStateTest` asserts both
  resources resolve, so a broken unpack fails at one obvious test rather than as NPEs in every map test (below).
- An IDE building on its own (IntelliJ) never runs that execution: after it rebuilds its output, map tests fail with
  an NPE in `MapController.readResource`. `mvn generate-resources` alone doesn't recover, since the plugin's marker in
  `target/dependency-maven-plugin-markers` says "already unpacked": delete that folder (or `mvn clean`) first.

The WebView mis-renders parts of Leaflet; each workaround below is commented where it is and load-bearing. A map
rendered torn, duplicated or misplaced is a compositing or container size problem, not wrong coordinates (IIDM's
substation/line position extensions are WGS84 latitude/longitude degrees and are read correctly).
- **`L.Browser.any3d = false`** (top of `map.js`): WebKit mis-composites the `translate3d`-positioned panes and tiles
  Leaflet uses by default, drawn as disjoint blocks at stale offsets; Leaflet reads the flag at every positioning
  call, falling back to `left/top`. Consequences handled in `map.js`: `FractionalZoomMap._limitZoom` restores
  fractional zoom (Leaflet otherwise rounds to whole levels with `any3d` off), and `_setZoomTransform` scales other
  levels' tiles with a 2D transform.
- **Leaflet's animations off** (`zoomAnimation`, `fadeAnimation`, `markerZoomAnimation`, `animate: false`): the
  WebView doesn't reliably finish CSS transitions, and an interrupted one leaves stale frames. Smooth zooming is
  driven frame by frame instead (`animateZoom`, `setZoomAround(..., {animate: false})`), as is the search highlight's
  pulse; Leaflet's own wheel, double-click and zoom buttons handling is replaced. `keepTilesOnViewReset` (both tile
  layers) keeps the previous level's tiles until replaced (each non-animated zoom resets the view, which blanked the
  map); the network layer prunes them `PRUNE_DELAY_MS` after all their replacements loaded
  (`NetworkTileLayer._pruneTiles`), the OSM layer with Leaflet's default pruning.
- **`mix-blend-mode: normal` on tiles** (a `<style>` after `leaflet.css`, in `MapController`'s HTML shell): Leaflet
  1.9's `plus-lighter` makes WebKit put every tile in its own transparency layer, and Prism's hardware pipeline runs
  out of offscreen textures (`IllegalArgumentException: Texture must be non-null` on every repaint). Only reproduces on
  the hardware pipeline, not under the tests' `prism.order=sw`.
- **`invalidateSize()` on WebView width/height changes** (`MapController`): Leaflet caches the container size at
  init, while the view still has its FXML placeholder size. Until the user pans or zooms, the restored or fitted view
  is applied again on each resize (a small network fitted to the early size zoomed in far too much).
- **Empty network tiles hidden** (`onTileRendered` in `map.js`): a tile with nothing to draw is an `img` without
  `src`, which WebKit outlines with a gray frame, a grid of tile-sized boxes over empty areas (stark on the dark
  offline sea).
- **No Leaflet vector layers**: its SVG and canvas renderers are moved by `translate3d` while zooming. Search markers
  are DOM markers; the position edit overlay is a canvas laid over the map container, redrawn on every move.

### Position edits

Position edits (`SubstationPosition`, `LinePosition`, both immutable) go through `network/edit/PositionEdits`, run
by `NetworkChanges.apply`: moving a substation moves the route ends at its old position, and a tie line's route is
its two boundary lines'. A voltage level may have no substation: reach a position through
`PositionEdits.substationCoordinate(VoltageLevel)`, never `getSubstation().get()`. While the network is busy, the
map's context-menu edits are disabled; placing a substation by click, "straight routes" and applying an ongoing move or
route edit are refused by `NetworkChanges.apply`.

### Basemap

- The offline basemap, `map/countries.geojson`, is Natural Earth 1:50m admin-0 countries — public domain, no
  attribution required (https://www.naturalearthdata.com/about/terms-of-use/). Every feature's only property is
  `{"country": <ISO 3166 alpha-2>}`, a powsybl `Country` constant, except its 3 territories without code, whose
  properties are empty (`{}`, no key): any other code, an empty one included, fails loading.
- It follows the application theme: `MapTileRenderer.CountryColors` (`LIGHT`/`DARK`, the land and borders, chosen by
  `MapController.requestTile` from `AppTheme`) and map.js' `SEA_COLOR`/`DARK_SEA_COLOR`. `MapController.applyTheme`, on
  page load and on each theme change (`AppTheme.currentProperty`), calls map.js' `setTheme(dark, css)`: a `style#appTheme`
  element styling Leaflet's controls (zoom, fit to network, attribution) and the tooltips in the theme's colors, and,
  when darkness changes, the sea color and a network redraw. OpenStreetMap tiles stay as served (no dark variant).
- `MapTileRenderer.countryAt` reads the country of a place from that basemap, whichever basemap is shown; "New
  substation here" proposes it, falling back to the network's only country (at sea, or in a territory without code).
- To regenerate it: take `geojson/ne_50m_admin_0_countries.geojson` of https://github.com/nvkelso/natural-earth-vector
  (5.2.0-pre), keep the features in order, round every coordinate to 2 decimals (about 1 km) and drop consecutive
  duplicate points, reduce the properties to `{"country": ISO_A2_EH}` (dropped, leaving `{}`, for its 3 `-99` territories:
  Somaliland, N. Cyprus, Siachen Glacier), and write compact JSON.
