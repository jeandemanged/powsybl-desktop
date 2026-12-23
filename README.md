# PowSyBl Desktop

[![Download for Windows, Linux or macOS](https://img.shields.io/badge/Download-Windows%20%7C%20Linux%20%7C%20macOS-2ea44f)](https://github.com/jeandemanged/powsybl-desktop/releases/latest)
[![User's guide: online](https://img.shields.io/badge/User's%20guide-online-0969da)](https://jeandemanged.github.io/powsybl-desktop/)
[![Powered by PowSyBl](https://img.shields.io/badge/Powered%20by-PowSyBl-8250df)](https://www.powsybl.org/)
[![License: MPL 2.0](https://img.shields.io/badge/License-MPL%202.0-6e7781)](LICENSE.txt)

PowSyBl Desktop is a desktop application for [PowSyBl](https://www.powsybl.org/), the open-source power system
blocks framework, to explore, edit and simulate power networks.

PowSyBl is a set of Java libraries, also available in Python through [PyPowSyBl](https://github.com/powsybl/pypowsybl):
using it usually means writing code, or first building your own tooling around it. PowSyBl Desktop removes three
barriers to adoption:

1. **Technical**: no Java, Python or PowSyBl programming skills are needed.
2. **Usability**: a graphical desktop environment instead of APIs or scripts.
3. **Adoption**: organizations can use PowSyBl without first building their own desktop tooling.

What PowSyBl Desktop brings is productivity, not access to the underlying Java or Python APIs.

It has three goals:

- **Make PowSyBl easy to try.** It is distributed as a self-contained application that bundles its own Java runtime:
  download, unzip and run. No Python, Docker, Java or any other third-party installation is needed.
- **Make PowSyBl's capabilities tangible.** Loading a network and clicking through its diagrams, tables and
  simulations shows what PowSyBl can do faster than reading its documentation and API references: understanding
  comes hands-on, from the first minutes.
- **Be a thin UI layer over PowSyBl.** The application has no business logic of its own: networks are PowSyBl IIDM
  networks, imports and exports are PowSyBl's, every value shown or edited is read from or written to the network
  through PowSyBl's API and validated by it, and computations, diagrams and limit violations come from PowSyBl
  libraries. What you see is what PowSyBl does. The notable exceptions are:
  - the **search**, a fuzzy search by id or name built by the application on its own index;
  - the **map**, drawn by the application itself from the network's geographical positions;
  - the **load flow convergence verdict** (converged / partially converged / not converged), derived by the
    application from PowSyBl's per-component statuses.

## Who is it for

| Audience                                                                                          | Use                                                                                                                |
|---------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------|
| Transmission and Distribution System Operators (TSOs, DSOs), Regional Coordination Centres (RCCs) | Network modelling and analysis, operational studies                                                                |
| Energy consultants and engineering companies                                                      | Faster engineering studies                                                                                         |
| Universities, research laboratories, electrical engineering departments                           | An accessible power-system simulation environment: network visualization and simulation without custom development |
| Developers building PowSyBl-based applications                                                    | An example of a desktop client over the PowSyBl APIs                                                               |

## Installation

Download the archive for your platform (Windows, Linux, macOS on Apple Silicon) from the
[releases](https://github.com/jeandemanged/powsybl-desktop/releases), extract it and run the executable inside:

- Windows: `PowSyBl Desktop <version>/PowSyBl Desktop.exe`
- Linux: `PowSyBl Desktop <version>/bin/PowSyBl Desktop`
- macOS: `PowSyBl Desktop <version>/PowSyBl Desktop.app`

The archive is a portable app-image, not an installer: nothing is installed system-wide.

## Getting started

Start the application, then either load one of the sample networks (_Sample Networks_ in the import menu of the
Networks view), open a network file (from the file chooser or by drag and drop), or create a new empty network. Run a
load flow from the toolbar, and browse the results in the equipment tables, diagrams and violations view.

The user's guide, with step-by-step load flow, security analysis, sensitivity analysis and remedial action
optimization tutorials, is [online](https://jeandemanged.github.io/powsybl-desktop/) ([PDF](https://jeandemanged.github.io/powsybl-desktop/powsybl-desktop-user-guide.pdf)) for the latest
development version, and in the application under _☰ > Help > User's Guide (PDF)_ or _(HTML)_ for the installed one. Its sources are in [`docs/ug`](docs/ug).

## What it can do

- **Browser-like windows and tabs**: each tab with its own network and history, links opening in the current tab, a new
  tab or a new window, tabs dragged between windows.
- **Networks**: import CGMES, UCTE-DEF, IIDM (XML, JSON, binary), MATPOWER, PSS®E, IEEE CDF and PowerFactory
  networks from a file, a folder or by drag and drop, with per-format import parameters; built-in sample networks;
  export with per-format parameters; create a new network; merge networks and detach subnetworks.
- **Substations**: substation / voltage-level tree with interactive single-line diagrams (switch operation, click to
  navigate) and network-area diagrams, with PNG/SVG export.
- **Equipment tables**: substations, voltage levels, busbar sections, buses (bus and bus/breaker views), switches,
  generators, batteries, loads, lines, tie lines, boundary lines, transformers, shunt and static var compensators, HVDC
  lines with VSC and LCC converter stations, grounds, areas, overload management systems and voltage angle limits,
  with in-place editing validated by PowSyBl.
- **Equipment details**: a detail view per equipment type, including reactive capability curves, tap changers,
  operational limits (editable) and IIDM extensions (editable).
- **Network editing**: create and remove substations, voltage levels and equipment, and edit the topology, through
  PowSyBl network modifications.
- **Map**: substations and lines drawn on a basemap from the network's geographical positions, with flow chevrons,
  overloaded lines and limit violation bubbles; substation positions and line routes can be edited from the map.
- **Search**: fuzzy search by id or name across the network's equipment.
- **Simulation**: AC and DC load flow (OpenLoadFlow) with its full parameters, security analysis with editable
  contingency lists (JSON import/export), and AC or DC sensitivity analysis with editable factor matrices and variable
  sets (GLSK), checked against what OpenLoadFlow computes; limit scalings (current, active and apparent power limits
  scaled for the base-case violations and the security analysis); load flow, security and sensitivity analysis results
  and limit violations views.
- **Remedial action optimization** (OpenRAO): CRACs imported from all OpenRAO formats, generated from the network or
  created and edited in the application, optimized with the search-tree RAO or FastRAO; results per CNEC and
  remedial action.
- **Reports, logs and notifications** for every operation; parameters saved to a per-user configuration file;
  English and French UI.
- **Studies**: save the parameters, chosen networks with their contingency lists, limit scalings, sensitivity factors,
  CRAC and load flow, security, sensitivity analysis and RAO results, reports and logs to a single `.psbx` file,
  and load it back.

## What it cannot do yet

PowSyBl offers much more than what the PowSyBl Desktop application currently exposes.

The following PowSyBl features are not supported yet in PowSyBl Desktop and are candidates for future work:

- **Other simulations**: [short-circuit analysis](https://powsybl.readthedocs.io/projects/powsybl-core/en/latest/simulation/shortcircuit/index.html),
  [flow decomposition](https://powsybl.readthedocs.io/projects/entsoe/en/latest/flow_decomposition/index.html),
  [dynamic simulation](https://powsybl.readthedocs.io/projects/powsybl-core/en/latest/simulation/dynamic/index.html) and
  [dynamic security analysis](https://powsybl.readthedocs.io/projects/powsybl-core/en/latest/simulation/dynamic_security/index.html).
- **Security analysis features**: operator strategies and remedial actions, two-pass security analysis.
- **Remedial action optimization features** ([OpenRAO](https://powsybl.readthedocs.io/projects/openrao)): GLSKs (and so
  loop-flow constraints and relative margins) and time-coupled optimization.
- **Optimization**: optimal power flow ([powsybl-optimizer](https://powsybl.readthedocs.io/projects/powsybl-optimizer)),
  multi-variant simulation ([powsybl-metrix](https://powsybl.readthedocs.io/projects/powsybl-metrix)).
- **Grid features**: [network reduction](https://powsybl.readthedocs.io/projects/powsybl-core/en/latest/grid_features/extraction.html),
  [scaling](https://powsybl.readthedocs.io/projects/powsybl-core/en/latest/grid_features/network_modifications/scaling.html),
  [load flow validation](https://powsybl.readthedocs.io/projects/powsybl-core/en/latest/grid_features/loadflow_validation/index.html),
  network variants, time series.

## Developer guide

### Build & run from source

Requires JDK 25 and Maven.

```
mvn clean install       # build + tests
mvn clean javafx:run    # run the app
```

### Dev container (Claude Code sandbox)

`.devcontainer/` runs Claude Code on this repository in a container with JDK 25 and Maven, behind a firewall that
only allows GitHub, Anthropic, Maven Central and the VS Code marketplace. How to use it:

- VS Code (WSL): run "Dev Containers: Reopen in Container", then run `claude` in its terminal.
- IntelliJ IDEA: open `.devcontainer/devcontainer.json`, click its gutter icon and choose "Create Dev Container and
  Mount Sources...", then "Connect" once it is built (Services tool window), and run `claude` in its terminal.
- Command line: install the CLI with `npm i -g @devcontainers/cli`, then run `devcontainer up --workspace-folder .`
  followed by `devcontainer exec --workspace-folder . claude`.

### Packaging a standalone app-image (jlink + jpackage)

This produces a self-contained app directory that bundles its own minimal Java runtime — end
users don't need Java installed. It's an **app-image**, not an installer (no `.msi`/`.deb`/`.dmg`):
just a folder you can zip and hand to someone, who runs the executable inside directly.

The app's own dependencies (PowSyBl, ControlsFX, Logback, etc.) aren't JPMS modules, so the app
stays classpath-based (as it runs today); only the JDK and JavaFX itself are jlinked into a
trimmed custom runtime. Because of that, this pipeline has one correctness rule worth knowing
before touching it: **the JavaFX jars must never end up in the same directory as the app's other
dependency jars.** Once JavaFX lives in the runtime image as real `javafx.*` modules, having its
classes *also* present on the classpath splits those packages between a named module and the
classpath, which the JVM rejects at startup with a module-layer error. `pom.xml`'s
`copy-dependencies` execution excludes `org.openjfx` for exactly this reason — don't remove that
exclusion.

#### Prerequisites (all platforms)

- A full JDK 25 (with `jmods/`, i.e. not a stripped-down JRE) — `jlink`/`jdeps`/`jpackage` must
  be on `PATH`.
- The **JavaFX 27 jmods** for your OS/architecture, downloaded separately — these are *not*
  the same as the JavaFX jars pulled from Maven Central, and jmods aren't published to Maven at
  all. Download from [gluonhq.com/products/javafx](https://gluonhq.com/products/javafx/) or
  [jdk.java.net/javafx27](https://jdk.java.net/javafx27/), matching this project's JavaFX version
  (`27.0.1` in `pom.xml`; the `27` jmods work with it) and your platform:
  - Windows: `windows-x64`
  - Linux: `linux-x64` or `linux-aarch64`
  - macOS: `osx-aarch64` (Apple Silicon only; Intel Macs aren't supported)

  Extract the zip; it unpacks straight into a `javafx-jmods-27/` folder containing the `.jmod`
  files themselves (no nested `jmods` subfolder) — pass that extracted folder's path to the
  packaging script below.
- `jpackage` builds an app-image for the OS it runs on — there is no cross-compilation. Build the
  Windows app-image on Windows, the Linux one on Linux, the macOS one on macOS.

#### Running the packaging scripts

One script per OS under `packaging/`, each running the same pipeline
(`mvn package` → removal of other platforms' OR-Tools jars → `jdeps` → `jlink` → user's guide copy →
`jpackage --type app-image`):

**Windows (PowerShell):**
```powershell
./packaging/package-windows.ps1 -JavafxJmods C:\path\to\javafx-jmods-27
```

**Linux:**
```bash
./packaging/package-linux.sh /path/to/javafx-jmods-27
```

**macOS:**
```bash
./packaging/package-macos.sh /path/to/javafx-jmods-27
```

All three also read the jmods path from a `JAVAFX_JMODS` environment variable, and accept
`-SkipBuild` / `--skip-build` to reuse an existing `target/app-libs` instead of re-running
`mvn clean package`.

Output:
- Windows: `target/dist/PowSyBl Desktop/PowSyBl Desktop.exe`
- Linux: `target/dist/PowSyBl Desktop/bin/PowSyBl Desktop`
- macOS: `target/dist/PowSyBl Desktop.app`

#### User's guide

The app-image ships the user's guide (Sphinx sources in `docs/ug`), opened from Help > User's Guide (PDF) or (HTML)
with the system's PDF viewer or web browser. It isn't built by the packaging scripts: build it first, on the same OS
(its screenshots are taken from the app, and differ between platforms), as described in
[`docs/ug/README.md`](docs/ug/README.md).

Requirements, on top of JDK 25 and Maven (details and install commands per OS in `docs/ug/README.md`):
- Python 3.12 or later, with `pip install -r docs/ug/requirements.txt` (Sphinx and its extensions);
- for the PDF only, a LaTeX distribution with `pdflatex` and `latexmk` (TeX Live on Linux, MacTeX on macOS, MiKTeX
  and Perl on Windows);
- `make` on Linux and macOS (`docs/ug/make.bat` on Windows).

```
mvn test -Pug-screenshots                # screenshots, to docs/ug/_generated/images
cd docs/ug
make html latexpdf                       # to _build/html and _build/latex/powsybl-desktop-user-guide.pdf
```

On Windows, `make.bat` takes a single target: run `make html`, then `make latexpdf`.

The scripts then copy `docs/ug/_build/latex/powsybl-desktop-user-guide.pdf` and `docs/ug/_build/html` to
`target/app-libs/user-guide`, which ends up next to the app's jar in the app-image. A format that wasn't built is
skipped with a message, and its Help menu item is disabled in the packaged app.

#### What the scripts do, step by step

If you need to debug the pipeline or adapt it, here's the same sequence run manually (Windows
paths shown; swap `;` → `:` and backslashes → forward slashes on Linux/macOS):

```
mvn clean package -DskipTests
# -> target/app-libs/powsybl-desktop-<version>.jar + all runtime dependency jars (no javafx-*.jar)

del target\app-libs\ortools-<other platforms>-*.jar
# -> keep ortools-java and this platform's ortools-<platform> jar (e.g. ortools-win32-x86-64)

jdeps --multi-release 25 --ignore-missing-deps --print-module-deps ^
      --class-path "target/app-libs/*" target/app-libs/powsybl-desktop-<version>.jar
# -> comma-separated list of JDK platform modules actually used (java.base, java.desktop, ...)

jlink --module-path "<jdk>/jmods;<javafx-jmods-dir>" ^
      --add-modules <jdeps output>,jdk.zipfs,javafx.controls,javafx.fxml,javafx.web ^
      --output target/runtime --strip-debug --no-header-files --no-man-pages --compress=zip-6

mkdir target\app-libs\user-guide
copy docs\ug\_build\latex\powsybl-desktop-user-guide.pdf target\app-libs\user-guide
xcopy /e /i docs\ug\_build\html target\app-libs\user-guide\html
# -> only if the user's guide was built, see above

jpackage --type app-image --input target/app-libs --dest target/dist ^
         --name "PowSyBl Desktop" --app-version <version without -SNAPSHOT> ^
         --main-jar powsybl-desktop-<version>.jar --main-class com.powsybl.powsybldesktop.Launcher ^
         --runtime-image target/runtime [--icon packaging/icons/app.ico]
```

The max heap defaults to the JVM's (25% of physical memory). Users change it in Help > Memory, which writes a
`java-options=-Xmx…` line to the app-image's launcher config (`app/PowSyBl Desktop.cfg`); it applies at the next start
and needs write access to the app-image folder.

#### Icons

`packaging/icons/app.png` is already provided (the app's existing logo), used automatically for
the Linux app-image. Windows needs `packaging/icons/app.ico` and macOS needs
`packaging/icons/app.icns` — neither is provided, since producing a valid multi-resolution
`.ico`/`.icns` needs image tooling this repo doesn't otherwise depend on. Generate one from
`src/main/resources/com/powsybl/powsybldesktop/logo.png` (e.g. with ImageMagick, an online
converter, or macOS's `iconutil`) and drop it at that path — the scripts pick it up automatically
if present, and fall back to jpackage's default icon otherwise.

#### Continuous integration and releases

All three scripts are run on GitHub Actions by `.github/workflows/package-release.yml`, triggered manually from the Actions tab ("Run workflow" on `main`;
pushes and merges do not release): it tags the commit with the version, packages the app-image on Windows, Linux and macOS (Apple Silicon) runners
with the downloaded JavaFX jmods, archives each one as `powsybl-desktop-<version>-<platform>.zip` (`.tar.gz` on Linux), holding a `PowSyBl Desktop <version>` folder, and
publishes them as a GitHub release. The version is semver, derived from the Maven one: `0.1.0-SNAPSHOT` gives
`0.1.0-beta.YYYYMMDD.<short sha>`. Each packaging job builds
its own platform's user's guide first, so that it is shipped in the app-image; the release also gets a
`…-user-guide.zip` asset with the HTML and PDF of all three platforms, a folder per platform. Every push is also built and tested on
the same three platforms by `.github/workflows/ci.yml`, which also builds the user's guide on each of them: the HTML
and PDF are downloadable from the run as a single `user-guide` artifact, with a folder per platform. A push to `main` also
publishes the Linux one to GitHub Pages.
