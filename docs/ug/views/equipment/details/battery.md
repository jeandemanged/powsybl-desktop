# Battery

The details of a battery. Open it from the info button of the [Batteries](../tables/batteries.md) table, or from the other places listed in [Equipment details](index.md).

![The battery view](../../../_generated/images/detail-battery.png)

## Header

A link to the voltage level, and the battery symbol with the solved values and the connection check box. On the right of the **Main** tab, the P/Q capability chart: the reactive limits, the **Min P** and **Max P** lines, the target operating point and the solved one, editable on the chart (see [Edit on the capability chart](index.md#edit-on-the-capability-chart)).

## Main tab

### Connection

See [Connection](index.md#connection-section).

### Active Power

| Field | Editor | Meaning |
|---|---|---|
| **Min P** | Text field | MW. |
| **Max P** | Text field | MW. |
| **Target P** | Text field | Active power target (MW). |

### Local Targets

**Local Target V** and **Local Target Q**, see [Local Targets](index.md#local-targets-section).

### Voltage Regulation

See [Voltage Regulation](index.md#voltage-regulation-section). Modes **Voltage**, **Reactive Power** and **Reactive Power per Active Power (tan φ)**; **Reactive Power** needs a
remote regulated terminal, **Reactive Power per Active Power** a local one, its **Slope** being the tan φ: the target
Q is then the slope times the target P.

## Other tabs

### Reactive Limits

The **Kind** of reactive limits, **Min/max** or **Capability curve**, and their values. See [Edit reactive limits](index.md#edit-reactive-limits).

### Extensions

The extensions that can be added: Active Power Control, Short Circuit, Manual Frequency Restoration Reserve, Connectable Position, Reference Priorities, Observability, Measurements, Dynamic Model.

### Properties and Aliases

See [Equipment details](index.md#edit-extensions-properties-and-aliases).
