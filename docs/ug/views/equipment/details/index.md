# Equipment details

An equipment detail view shows, and lets you edit, every attribute of one equipment as PowSyBl holds it, including
those the [Equipment tables](../tables/index.md) don't show. Detail views open in a separate window, as a tab of the latest
window opened (or of a new window if none is open), from:

- the **Details** button (information icon) next to the name in the equipment tables (all but **Buses** and
  **Voltage Angle Limits**);
- the single line diagram: a click on a feeder that doesn't lead to another voltage level, on a busbar section or on a
  transformer drawn inside the diagram, or **Details** / **HVDC line details** in an equipment's right-click menu (see
  [Substations](../../diagrams/substations.md));
- the network area diagram: a click on a line, a transformer, an HVDC line or an injection, or **Details** in an
  equipment's right-click menu (see
  [Substations](../../diagrams/substations.md));
- the **Details of the substation or voltage level** button of the diagram toolbars;
- the [Map](../../diagrams/map.md): a click on a line, tie line or boundary line;
- a creation dialog, when **Open the details after creation** is checked;
- links inside another detail view (a voltage level's substation, a converter station's HVDC line...).

Opening the details of an equipment already shown brings its tab to the front.

Detail views exist for generators, batteries, loads, shunt and static var compensators, VSC and LCC converter
stations, HVDC lines, lines, tie lines, boundary lines, two- and three-winding transformers, busbar sections,
switches, substations, voltage levels, grounds, areas and overload management systems.

## Content

### Header and symbol

- The title gives the equipment kind and name, for instance **Generator GEN_1**.
- Links to the equipment's substations, each followed by its voltage levels (only the substation for a substation),
  open it in the [Substations](../../diagrams/substations.md) view, on the tab listing this kind of equipment with its row selected;
  for substations, voltage levels, areas and overload management systems, on the single line diagram tab.
- **Remove** removes the equipment, after a confirmation listing what is removed with it.
- For connectable equipment, a symbol drawn as in the single line diagrams, colored by base voltage (grey when
  disconnected). Each end shows its solved P, Q and I, the bus voltage and angle, and a checkbox to connect or
  disconnect it.

### Main tab

- **General**: **Id** and **Name** (each with a copy button), **Fictitious**, **Equivalent** (connectable equipment:
  an equivalent from a network reduction, for instance), **Country** (the countries of the equipment's substations;
  editable further down for a substation) and, in a network with subnetworks, **Subnetwork** (with its countries; one
  per side for a tie line or HVDC line joining two subnetworks).
- Then the sections of the equipment kind, for instance:
  - **Connection**: the node (node/breaker topology) or the bus (bus/breaker topology), and the bus of the bus/branch
    view;
  - **Characteristics**, **Setpoints**, **Active Power**, **Sections**, **Susceptance**, voltage regulation with the
    regulated terminal;
  - a substation's **Country**, **TSO**, **Geographical Tags** and voltage levels; a voltage level's substation,
    topology kind, nominal voltage and voltage limits;
  - links to related equipment: a tie line's **Boundary Line 1** and **Boundary Line 2**, a converter station's
    **Other Converter Station**...
- Generators, batteries and VSC converter stations also show a P/Q capability chart: the reactive limits, the
  **Min P** and **Max P** lines (red), the target operating point (a bubble) and the solved one (a cross, so that both
  show when they overlap). A capability curve and the P lines can be edited on the chart, see
  [Edit on the capability chart](#edit-on-the-capability-chart).

![The details of a generator](../../../_generated/images/details-generator.png)

### Other tabs

Depending on the equipment kind:

- **Reactive Limits** (generators, batteries, VSC converter stations, boundary lines with generation): the **Kind**
  of limits, **Min/max** (**Min Q**, **Max Q**) or **Capability curve** (a table of points P, **Min Q**, **Max Q**).
  A **Capability shape** is shown but can't be edited here.
- **Ratio Tap Changer** and **Phase Tap Changer** (two-winding transformers), **Ratio Tap Changers** and **Phase Tap
  Changers** (three-winding transformers, one per leg): positions, **Regulation** and the table of **Steps**; for a phase
  tap changer, a diagram of the steps' voltage phasors (see
  [two-winding transformers](two_winding_transformer.md#ratio-tap-changer-phase-tap-changer)).
- **Limits** (lines, tie lines, transformers, boundary lines): for each side, the operational limits groups, and in
  each group the current, active power and apparent power limits: permanent limit and temporary limits (**Name**,
  **Value**, **Acceptable Duration**, **Fictitious**), with the side's present value. When enabled
  [limit scalings](../../inputs/limit_scalings.md) scale a selected group's limits in the base case, a read-only **Scaled Value**
  column shows the scaled limits next to the original ones (for a boundary line paired in a tie line: see the tie line
  instead).

  ![The Limits tab of a line](../../../_generated/images/details-line-limits.png)

- **Sections** (shunt compensators): the susceptance and conductance of each section count, with the reactive and
  active power drawn at nominal voltage.
- **Voltage Levels** and **Boundaries** (areas), **Trippings** (overload management systems).
- **Extensions**: one section per IIDM extension of the equipment. Most are editable; the others show their name and
  class with **Not editable here**.
- **Properties and Aliases**: the **Properties** (name and value) and **Aliases** tables.

## Common sections

Several detail views share these sections of the **Main** tab.

### Connection section

The connection of a terminal, under **Connection**, or under each **Side** or **Leg** of a multi-sided equipment:

| Field | Editor | Meaning |
|---|---|---|
| **Voltage Level** | Read-only | The voltage level of the terminal. |
| **Node** | Text field | Node/breaker voltage level: the node of the terminal. Changing it moves the equipment to that node. |
| **Bus (Bus/Breaker View)** | Choice box | Bus/breaker voltage level: the bus of the terminal. Choosing another bus moves the equipment, connected or not as before. Read-only in a node/breaker voltage level. |
| **Bus (Bus/Branch View)** | Read-only | The electrical node of the terminal. |
| **CC**, **SC** | Read-only | Connected and synchronous component numbers. |

### Local Targets section

**Local Target V** (kV) and **Local Target Q** (MVar): the targets used when the equipment regulates its own
terminal (text fields).

### Voltage Regulation section

| Field | Editor | Meaning |
|---|---|---|
| **Defined** | Read-only | Whether the equipment has a voltage regulation. The delete button next to it (**Remove the voltage regulation**) removes it. |
| **Regulating** | Check box | Whether the regulation is active. |
| **Regulation Mode** | Choice box | **Voltage**, **Reactive Power**, **Voltage per Reactive Power** or **Reactive Power per Active Power (tan φ)**, depending on the equipment. |
| **Target Value**, **Target Deadband** | Text field | In kV or MVar, depending on the mode. |
| **Slope** | Text field | In kV/MVar, or the tan φ (MVar/MW) in the **Reactive Power per Active Power** mode. |
| **Regulated Terminal** | Link | **Local**, or a link to the voltage level of the remote regulated terminal. The pencil button (**Choose the regulated terminal**) opens a terminal picker; **Regulate locally** comes back to the local terminal. |
| **Regulated Bus Voltage** | Read-only | Solved voltage of the regulated bus (kV). |

Editing a field of an equipment without regulation creates one, not regulating.

### Converter station rows

VSC and LCC converter stations show after their general rows: **Loss Factor** (%, text field), **HVDC Type** (`VSC`
or `LCC`), **HVDC Line** (a link to its [details](hvdc_line.md)) and **Other Converter Station** (a link to the
station at the other end).

## Detail views

One page per kind of equipment describes its detail view:

```{toctree}
---
maxdepth: 1
---
substation
voltage_level
busbar_section
switch
generator
battery
load
line
tie_line
boundary_line
two_winding_transformer
three_winding_transformer
shunt_compensator
static_var_compensator
hvdc_line
vsc_converter_station
lcc_converter_station
ground
area
overload_management_system
```

## What you can do

### Edit values

- Type a new value and press Enter, or leave the field, to apply it; Escape restores the current value.
- A value refused by PowSyBl is shown again with an error message and a red flash; an applied one flashes green.
  Every other view is updated.
- Editing is disabled while a computation (load flow, security analysis, export...) runs on the network.
- Changing the **Id** keeps the view open on the renamed equipment. Other references to the old id, such as
  [Contingencies](../../inputs/contingencies.md), are not updated.

### Edit reactive limits

1. Choose the **Kind**: **Min/max** or **Capability curve**.
2. Enter **Min Q** and **Max Q**, or edit the curve points, adding and removing them with **Add point** and
   **Remove point**.
3. Click **Apply** to replace the reactive limits, or **Revert** to discard the changes.

A capability curve can also be edited on the tab's chart: changes are staged in the table, until **Apply**.

### Edit on the capability chart

On a capability chart (the **Main** tab's, or the **Reactive Limits** tab's):

- drag a point of a capability curve to change its P and its min or max Q;
- right-click a point and choose **Remove point** (a curve keeps two points at least), or right-click elsewhere in the
  chart and choose **Add point** to add a point at that P, its min and max Q interpolated along the curve;
- drag the **Min P** or **Max P** line to change the equipment's minimum or maximum active power (not for a VSC
  converter station, whose range is its HVDC line's **Max P**).

On the **Main** tab, each change is written to the network when the mouse is released. On the **Reactive Limits** tab,
curve changes wait for **Apply**, as in the table, while the P lines are written at once, P limits not being reactive
limits.

### Edit tap changers

- **Add** creates a ratio or phase tap changer on a winding that has none, **Remove** deletes it.
- Edit **Load Tap Changing Capabilities**, **Low Tap Position**, the tap position, the regulation and the steps in
  place; **Add step** and **Remove step** (for the selected step) change the step list.

### Edit operational limits

- Add a group with **Group id** and **Add group**; remove one with **Remove group**.
- Check **Selected** to add a group to those in use for its side, uncheck it to deselect the group.
- **Add limits** adds current, active power or apparent power limits to a group; **Remove limits** removes them.
- Edit the limits in place: the permanent limit name and value, and each temporary limit's name, value, acceptable duration
  and fictitious flag; **Add temporary limit** and **Remove temporary limit** change the temporary limits. The permanent limit can't be removed alone: remove the limits instead.

These limits are the ones checked for the [Load Flow Violations](../../results/violations.md) and by the security analysis.

### Edit extensions, properties and aliases

- **Add extension** lists the extensions that can be added to the equipment; **Remove** in a section removes it.
- Add a property or an alias by filling the fields under its table and clicking **Add**; select a row and click
  **Remove** to delete it.
