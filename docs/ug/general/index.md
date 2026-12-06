# General usage

This section describes the application's window, menus and toolbar, and how to arrange views in several windows. The
views themselves are described in [Views and associated tasks](../views/index.md).

## The main window

The main window has, from top to bottom:

- the **menu bar**;
- the **main toolbar**, giving access to every view and computation;
- the **current view**, which fills the rest of the window. Most views have their own toolbar at their top.

![The main window](../_generated/images/quickstart-network-loaded.png)

Only one view at a time is shown in the main window. Choosing another view in the toolbar replaces it; to see several
views side by side, open them in [separate windows](#separate-windows-and-tabs).

## Menu bar

| Menu         | Items                                                                                              |
|--------------|----------------------------------------------------------------------------------------------------|
| **File**     | **Load Study…** and **Save Study…** load and save a [study](#studies), **Recent Studies** loads one of the last ten saved or loaded. **Exit** closes the application, with all its windows. With networks loaded, it first asks for confirmation, as their unsaved changes are lost; closing the main window does the same. Turn this off with **Confirm before exiting** in the parameters' **User Interface** tab. |
| **Language** | **English** or **Français**. See [Language](#language).                                            |
| **Theme**    | The look of the application, light or dark. See [Theme](#theme).                                  |
| **Windows**  | One submenu per separate window. See [Separate windows and tabs](#separate-windows-and-tabs).     |
| **Help**     | **User's Guide (PDF)** and **User's Guide (HTML)** open this guide with the system's PDF viewer or web browser, **Memory** opens the memory window, **About** shows links to PowSyBl, the versions of the PowSyBl modules, of Java, of the JVM and of the OS, and the third-party licenses. |

## Main toolbar

![The main toolbar](../_generated/images/general-main-toolbar.png)

From left to right:

| Button                                                       | Action                                                                                                         |
|--------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------|
| Back and forward arrows                                      | Go back to the previous view, or forward again. See [Navigation history](#navigation-history).                 |
| **Networks**                                                 | Open the [Networks](../views/network/networks.md) view.                                                                |
| **Substations**                                              | Open the [Substations](../views/diagrams/substations.md) view.                                                          |
| **Map**                                                      | Open the [Map](../views/diagrams/map.md).                                                                               |
| **Inputs**                                                   | Open the analysis inputs: [Contingencies](../views/inputs/contingencies.md), [Limit Scalings](../views/inputs/limit_scalings.md) or [Sensitivity Factors](../views/inputs/sensitivity_factors.md) or [CRAC](../views/inputs/crac.md). The button opens the last one used, shown by its icon and tooltip; its small arrow lists all four. |
| **Run**                                                      | Run a **Load Flow**, a **Security Analysis**, a **Sensitivity Analysis** or a **Remedial Action Optimization** on the selected network. |
| **Results**                                                  | Open the [Load Flow Results](../views/results/loadflow_results.md), [Load Flow Violations](../views/results/violations.md), [Security Analysis Results](../views/results/security_analysis_results.md), [Sensitivity Analysis Results](../views/results/sensitivity_analysis_results.md), or [Remedial Action Optimization Results](../views/results/rao_results.md). |
| **Tables**                                                   | Open an [equipment table](../views/equipment/tables/index.md).                                                 |
| **Parameters**                                               | Open the [Parameters](../views/parameters/index.md) view; its small arrow opens it at a given tab.             |
| **Diagnostics**                                              | Open the [Reports](../views/diagnostics/reports.md) or the [Logs](../views/diagnostics/logs.md). Like **Inputs**, the button opens the last one used, the Reports at first; its small arrow lists both. |
| Speech bubble, at the right end                              | Show or hide the [notifications panel](#notifications).                                                        |

The views showing network content all show the network selected in the [Networks](../views/network/networks.md) view.

## Navigation history

Every view change is recorded, like in a web browser: opening a view from the toolbar, clicking an equipment link in a
table, selecting a voltage level in the substations tree... The back and forward arrows of the main toolbar move
through this history, restoring the view and its selection. The history keeps the last 30 steps. Steps referring to
something that no longer exists (a closed network, a removed equipment) are dropped.

## Separate windows and tabs

Any view can also be opened in a separate window, to keep it visible while working in the main window, for instance a
single-line diagram next to a table, or on a second screen.

### Opening a view in a separate window

- In the toolbar of a view, click the **Open in new window** button (the square with an arrow, at the right end):
  the view opens in a new window. The small arrow next to it offers **New window** or the existing windows, to open
  the view as a new tab of one of them instead.
- The **Map**, **Inputs**, **Parameters** and **Diagnostics** buttons of the main toolbar can also be dragged: release
  the mouse over a separate window to add the view to it as a tab, anywhere else to open it in a new window at that
  place. **Inputs** and **Diagnostics** open the last view used. The entries of their menus can be dragged the same
  way, as can the entries of the **Parameters** button's menu, opening the Parameters view at that tab.
- Some views open in a separate window by themselves: the equipment detail views, and the diagrams opened from the
  map, open as a tab of the most recently created window.

A view can be open only once: opening it again brings its window to the front and selects its tab.

A new window opens centered over the window it is opened from, on the same screen.

![A separate window with two equipment detail tabs](../_generated/images/general-separate-window.png)

### Windows

Separate windows are named "Window 1", "Window 2"... To rename one, double-click its name, left of its tabs, or use
**Windows** > *window name* > **Rename…** in the main window. The **Windows** menu also brings any window, or any of
its tabs, to the front.

Separate windows are independent of the main window: they don't stay in front of it, and the main window can be
brought in front of them. Closing the main window closes all of them, and closes the application.

### Tabs

Each separate window holds one or more views as tabs:

- drag a tab to reorder it, or to move it to another window's tabs;
- drop a tab outside of any window to give it a window of its own;
- close a tab with its close button. A window closes with its last tab.

A separate window has no menu, toolbar nor history of its own. Navigating from it, e.g. clicking an equipment link in
a table, opens the target in the main window and brings the main window to the front. The exception is a single-line
diagram: following a line to the voltage level at its other end stays in the same tab.

### Separate windows and networks

A separate window showing network content keeps showing the network that was selected when it was opened. Selecting
another network in the [Networks](../views/network/networks.md) view closes these tabs, after asking for confirmation. The map
is the exception: it always follows the selected network.

## Notifications

Every operation that takes time or may fail reports its outcome in a notification: imports, load flows, security
analyses, exports... A notification pops up at the bottom right of the main window, with:

- a colored status: running, succeeded, partially succeeded, failed or cancelled;
- the elapsed time of the operation;
- links to follow up, such as **View results** and **View report**, or the logs when something failed;
- while the operation runs, a **Cancel** button.

Any other error, raised for instance by PowSyBl while editing the network or clicking in a diagram, shows as a failed
**Unexpected error** notification giving the error, with a **View logs** link to its details.

The popup hides by itself a few seconds after the operation ends. The speech bubble button at the right end of the main
toolbar opens the notifications panel, which keeps all of them; **Clear all** empties it.

![The notifications panel](../_generated/images/general-notifications.png)

## Studies

A study saves the application's work in a single `.psbx` file, to resume it later or hand it to someone else:
**File** > **Save Study…** writes it, **File** > **Load Study…** reads it back.

Saving first asks what the study holds, in two groups of check boxes, each with **All** and **None** buttons:

- **Data**: **Parameters**, **Contingencies** (the contingency lists, with whether each one is enabled), **Limit
  Scalings** (in order, with whether each one is enabled), **Sensitivity Factors** (the factor matrices and variable
  sets), **CRAC** (with its import report), **Load Flow Results**, **Security Analysis Results** (with the limit scalings
  the analysis was run with), **Sensitivity Analysis Results** (with the factor matrices the analysis was run with),
  **Remedial Action Optimization Results** (with the CRAC the optimization was run with), **Reports** and **Logs**;
- **Networks**: the loaded networks to save, each with its subnetworks. A network is saved with its current values,
  including the ones a load flow computed.

Loading a study replaces the loaded networks by the study's. With networks loaded, it first asks for confirmation, and
offers **Save Study First…** to keep them in a study before. The parameters, reports and logs are replaced by the
study's when it holds them, and kept otherwise. The network selected when the study was saved is selected again.
Limit violations and the search index are computed again once the networks are loaded.
A remedial action optimization result stays outdated when it was (computed with another CRAC), or when the study
holds it without its CRAC. A CRAC whose network elements the network no longer has (removed since) can't be read back:
the study is then loaded without it, nor the optimization result computed with it, and the notification points to
the logs, which tell why.

Saving and loading can take a while for large networks: a progress bar shows each step, and the application can't be
used meanwhile. A notification tells the outcome. A network busy with another operation, such as a running load flow,
can't be saved until it is over.

The application remembers the last ten studies saved or loaded, from one start to the next. **File** > **Recent
Studies** lists them, most recent first, to load one without choosing its file; the full path shows when hovering an
entry, and **Clear Recent Studies** empties the list. When no network is loaded, the [networks
view](../views/network/networks.md) lists them as links too. A study whose file no longer exists is removed from the
list when chosen. Loading a recent study asks for confirmation as **Load Study…** does.

## Language

The **Language** menu switches the user interface between English and French. The change applies immediately: loaded
networks, open windows and tabs, history, notifications and reports are kept, only the views are rebuilt. The choice
is remembered for the next start.

## Theme

The **Theme** menu changes the look of the application: **Primer Light** (the default), **Primer Dark**, **Nord
Light**, **Nord Dark**, **Cupertino Light**, **Cupertino Dark** or **Dracula**. The change applies immediately to all
windows, the single-line and network area diagrams included: with a dark theme, they are drawn on a dark background,
their texts in light colors, and the map's offline basemap and buttons. OpenStreetMap tiles keep their own colors,
and exported diagram images keep a white background. The
choice is remembered for the next start.

## Memory

**Help** > **Memory** opens a window showing how much memory the application uses, out of its maximum. In the packaged
application, the maximum can be changed there; it applies at the next start. A larger network needs more memory.
