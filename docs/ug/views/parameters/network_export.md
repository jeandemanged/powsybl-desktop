# Network Export

The **Network Export** tab sets the parameters of each network export format, used by **Export** in the
[Networks](../network/networks.md) view.

![The Network Export tab](../../_generated/images/parameters-network-export.png)

The list on the left holds the formats of the export menu: **IIDM** first (its XML, binary and JSON variants share the
same parameters), then the other formats in alphabetical order.

Each format's fields are the parameters PowSyBl declares for it: the field shows the parameter's description, and its
tooltip the parameter's name and default value. Depending on the parameter, the field is a check box, a choice box or a
text field (comma separated for a list). Clearing a field, or setting it back to the default, restores the default
value. A format without parameters shows "This format has no parameters."

UCTE's **Post processors** field, a list of names, shows the installed post-processors in its tooltip and when empty:
`deenergized-branches-out-of-operation`, which sets the branches without voltage after the load flow out of operation.

The parameters of each format are documented in the
[PowSyBl grid exchange formats documentation](https://powsybl.readthedocs.io/projects/powsybl-core/en/latest/grid_exchange_formats/index.html).
