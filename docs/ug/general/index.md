# General usage

This section describes the application's windows, tabs, toolbar and menu. The views themselves are described in
[Views and associated tasks](../views/index.md).

## Windows and tabs

PowSyBl Desktop works like a web browser: a window holds tabs, and each tab shows one view, with its own history and its
own network. A window has, from top to bottom:

- the **☰** button, opening the [menu](#menu), and its **tabs**;
- the **main toolbar**, giving access to every view and computation, for the tab shown;
- the **view** of that tab. Most views have their own toolbar at their top.

![A window with several tabs](../_generated/images/general-tabs.png)

### Opening a view

Everything that leads to a view is a link: the toolbar's entries, the names in tables, the **Details** buttons, the
elements of the diagrams and of the map...

| To open it in | Do this |
|---------------|---------|
| The current tab | Click |
| A new tab, in the background | Ctrl+click, middle click, or right-click > **Open in new tab** |
| A new window | Shift+click, or right-click > **Open in new window** |
| A chosen place | Drag the link: over a window for a new tab of it, outside any window for a new window |

What is drawn in the diagrams and the map can't be dragged: dragging moves the drawing. The same view can be open in
several tabs.

### Working with tabs

- Click **+** to open a new tab, on the [Networks](../views/network/networks.md) view.
- Drag a tab to reorder it, to move it to another window, or outside any window to give it its own.
- A tab's title gives the equipment shown, if any, then the view. Long names are shortened: hover over the tab for the
  full title, with the network.
- Close a tab with its close button or a middle click. A window closes with its last tab. Closing the last window exits
  the application, after a confirmation if networks are loaded.

| Shortcut                     | Action                         |
|------------------------------|--------------------------------|
| Ctrl+T                       | New tab                        |
| Ctrl+W                       | Close the tab                  |
| Ctrl+Shift+T                 | Reopen the last closed tab     |
| Ctrl+Tab, Ctrl+Shift+Tab     | Next, previous tab             |
| Alt+Left, Alt+Right          | Back, forward                  |

On macOS, the Command key replaces Ctrl, except to switch tabs with the Tab key. In a text field,
Option+Left and Option+Right move by word instead of going back or forward.

### Networks and tabs

Each tab shows one network, given in the toolbar, where another can be chosen: the *selected network* in this guide. Two
tabs can so show two networks side by side: the tabs' titles then give their network too. The **Run** button acts on the network of the tab shown.

A new tab starts with the network of the tab it was opened from. When a network is closed, the tabs showing it go back to
another view of their history, or to the **Networks** view.

### Forms and confirmations

Forms, choices of elements and confirmations open in their tab, over its view. They block this tab only: other tabs can
be used meanwhile, for instance to look up a value. Enter confirms, Escape cancels.

## Main toolbar

![The main toolbar](../_generated/images/general-main-toolbar.png)

From left to right:

| Button                                                       | Action                                                                                                         |
|--------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------|
| Back and forward arrows                                      | Go back to the previous view, or forward again. See [Navigation history](#navigation-history).                 |
| Network list                                                 | Choose the network this tab shows. See [Networks and tabs](#networks-and-tabs).                                |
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

## Menu

The **☰** button, left of the tabs, opens the application's menu:

| Entry        | What it does                                                                                              |
|--------------|----------------------------------------------------------------------------------------------------|
| **Load Study…**, **Save Study…** | Load and save a [study](#studies). |
| **Recent Studies** | Loads one of the last ten studies saved or loaded. |
| **Language** | **English** or **Français**. See [Language](#language).                                            |
| **Theme**    | The look of the application, light or dark. See [Theme](#theme).                                  |
| **Help**     | **User's Guide (PDF)** and **User's Guide (HTML)** open this guide with the system's PDF viewer or web browser, **Memory** shows the [memory used](#memory), **About** shows links to PowSyBl, the versions of the PowSyBl modules, of Java, of the JVM and of the OS, and the third-party licenses. |
| **Exit** | Closes the application, with all its windows. With networks loaded, it first asks for confirmation, as their unsaved changes are lost. Turn this off with **Confirm before exiting** in the parameters' **User Interface** tab. |

## Navigation history

Each tab records what it shows, like in a web browser: a view opened, a voltage level selected in the substations tree, a
tab selected inside a view... The back and forward arrows of the main toolbar move through this history, restoring the
view, its inner tab and the row selected in its table, but not how the table was sorted or scrolled. Selecting a row is
not a step of its own. Right-click an arrow to list the steps and go straight to one. The history keeps the last 30 steps. Steps referring to something that no longer exists (a closed
network, a removed equipment) are dropped.

## Notifications

Every operation that takes time or may fail reports its outcome in a notification: imports, load flows, security
analyses, exports... A notification pops up at the bottom right of the window in use, with:

- a colored status: running, succeeded, partially succeeded, failed or cancelled;
- the elapsed time of the operation;
- links to follow up, such as **View results** and **View report**, or the logs when something failed;
- while the operation runs, a **Cancel** button.

Any other error, raised for instance by PowSyBl while editing the network or clicking in a diagram, shows as a failed
**Unexpected error** notification giving the error, with a **View logs** link to its details.

The popup hides by itself a few seconds after the operation ends. The speech bubble button of the main
toolbar opens the notifications panel, which keeps all of them; **Clear all** empties it.

![The notifications panel](../_generated/images/general-notifications.png)

## Studies

A study saves the application's work in a single `.psbx` file, to resume it later or hand it to someone else:
**☰** > **Save Study…** writes it, **☰** > **Load Study…** reads it back.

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

Saving and loading can take a while for large networks: a progress bar shows each step, and the
application can't be used nor closed meanwhile. A notification tells the outcome. A network busy with another operation, such as a running load flow,
can't be saved until it is over.

The application remembers the last ten studies saved or loaded, from one start to the next. **☰** > **Recent Studies** lists them, most recent first, to load one without choosing its file; the full path shows when hovering an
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

**☰** > **Help** > **Memory** shows how much memory the application uses, out of its maximum. In the packaged
application, the maximum can be changed there; it applies at the next start. A larger network needs more memory.
