# Windows, tabs and links

Paths `…/X.java` are relative to `src/main/java/com/powsybl/powsybldesktop/`.

The application works as a web browser: windows, all alike, hold tabs; a tab shows a page and has its own history and
network; whatever leads to a page is a link. There are no exceptions: a view never opens a window, a popup or another
view by itself, it only gives the address of a page to `SceneModel`.

| Class | Role |
|---|---|
| `…/Browser.java` | The windows and what involves several: opening a page in a tab or window, moving tabs, reopening a closed one, exiting |
| `…/BrowserWindow.java` | A window: tab strip, toolbar, the selected tab's page, shortcuts, notification popups |
| `…/BrowserTab.java` | A tab: its `SceneModel` and the view of the page its history is at |
| `…/Pages.java` | Which FXML view shows each `Page`, and how it shows a `Route`: the only place knowing every view |
| `…/navigation/Page.java`, `Route.java` | The pages, and the address of what a tab shows |
| `…/core/Routes.java` | Builds the routes and resolves them back |
| `…/ui/window/SceneModel.java` | What a view sees of its tab |
| `…/ui/window/Links.java`, `WebClicks.java` | Links in controls, and in web views (diagrams, map) |
| `…/ui/window/TabDialog.java`, `DialogLayer.java` | Dialogs, shown in their tab |

## Routes

- A `Route` is like a URL: `/network/<key>/page/<object id>?param=value`. It holds ids only, never network objects, so a
  history keeps no removed object alive.
- Views never write or parse one: they use `sceneModel.routes()` (`page`, `table`, `container`, `object`, ...).
- The key identifies a loaded root network, as two may have the same id. It survives renaming.

## Links

- A click opens in the current tab, a Ctrl or middle click in a background tab, a Shift click in a new window. The
  right-click menu offers the last two; dragging the link opens it where dropped: a window, for a new tab, or outside.
- `Links.create` makes a hyperlink, `Links.install` turns any node into a link, `Links.menuItem` a menu entry. All give
  an `OpenTarget`, to pass to `sceneModel.open(route, target)`; from a table row, `openFromRow` first records the row,
  for Back to return to it.
- In a web view, the page tells what was clicked and `WebClicks.target()` where to open it. What is drawn there can't be
  dragged (dragging pans), and a middle button that dragged isn't a click.
- `sceneModel.navigate(route)` is for what isn't a link, e.g. the page shown after an operation.

## History

- Opening a page, a container or an inner tab adds an entry; selecting a table row (`selectRow`) only updates the current
  one. `record` adds an entry without navigating, for what the view already shows.
- `InnerTabs` does it for the first `TabPane` of any page, except the substations and networks pages, which handle
  theirs.
- Sorting and scrolling are not part of the route: Back doesn't restore them.
- Each history holds the last 30 entries. What a structural edit or closing a network removes is forgotten in every tab
  (`SceneModel.forgetDeadRoutes`, `Routes.surviving`), and in the closed tabs when reopened; a tab left with nothing
  shows Networks. A renamed object's entries follow it (`Routes.renamed`).

## Tabs and networks

- Each tab shows its own network (`SceneModel.networkProperty()`), chosen in the toolbar or by the page opened. Views read
  it there: there is no application-wide selected network. The toolbar's **Run** entries act on the selected tab's.
- Titles come from `Routes`: `title` for a tab (the object, then the page), `historyLabel` for the history menu, which adds
  the selected row or the contingency, `describe` for the tooltip, in full. Long names are cut in their middle
  (`Labels.elideMiddle`). The network is left to the toolbar, unless the window's tabs show several
  (`BrowserWindow.updateTitles`), or the history entry has another one.
- A new tab copies the network and diagram settings of the one it is opened from. A tab without network takes the first
  one loaded.
- A tab loads its view when first selected, and keeps it while in the background: its memory is only freed when closed, or
  when what it shows is removed. It then shows its history's current route, up to date with what was renamed or removed.
- Moving a tab to another window keeps its view and history. The same page may be open several times.
- The last tab closed closes its window; the last window exits, after confirmation.

## Windows

- `Browser` alone creates a `Stage` (with `SplashScreen`; `ArchitectureTest` checks it).
- The tabs are in the title bar (`StageStyle.EXTENDED` and `HeaderBar`) where the platform supports it, else at the top
  of the window. The window is moved from beside them: the strip is marked draggable, and its padding always leaves room.
  Its system buttons take the color scheme of `AppTheme`, not the system's. The headless test platform has no such title
  bar: check it by hand, on Windows and Linux, with the system in light and dark mode.
- Never raise a window from a focus listener: it steals the activation from the clicked window.

## Dialogs

Forms, pickers, confirmations and errors are `TabDialog`s: shown over the page of their tab, they block this tab only.
What only informs (violations, disconnected elements, a report, About...) is a page, not a dialog. File choosers are the
system's.

- Nothing waits for a dialog: pass what to do with its result to `onResult`, called unless the user cancels.
- `TabDialog.confirm`, `question` and `error` cover the simple ones.
- Navigating, reloading or closing the tab dismisses its dialogs, and so does closing its network.
- The other tabs stay usable: once answered, what the dialog is about may have changed. One leading to a network edit
  binds its button to `SceneModel.networkBusyProperty()` or goes through `NetworkChanges`; the CRAC page dismisses its
  dialogs when the CRAC is replaced.
- Saving or loading a study is the exception: every window ignores clicks and keys meanwhile, and none closes
  (`MainModel.studyInProgressProperty`), or the study written, or what was done meanwhile, would be lost.
- What a background job tells is a notification, not a dialog: its tab may be closed.
- To refuse the answer, consume the button's `ACTION` event in a filter: the dialog stays open.
- `ArchitectureTest` forbids JavaFX's `Dialog` and `Alert`, which open windows.
- A test shows them by putting a `DialogLayer` in its scene (see `TabDialogTest`).

## Language reload

`Browser.setLanguage` reloads every window and tab: texts are resolved when a view is loaded. Tabs stay where they are,
with their history, losing only their views' own state.
