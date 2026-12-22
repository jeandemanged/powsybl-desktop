# AGENTS.md

Entry point for AI coding agents working on this repository. Not every tool reads this file automatically;
if you were pointed here, read it in full before changing anything.

## Project in one paragraph

PowSyBl Desktop is a JavaFX 27 / Java 25 desktop client (Maven, classpath application, not modular) for
[PowSyBl](https://www.powsybl.org/): load power networks, browse them through equipment tables and
single-line / network-area diagrams and a map, create, edit and remove equipment, run load flow, security
and sensitivity analysis (with contingencies, limit scalings and sensitivity factors), save and load studies, and
inspect violations, reports, logs and notifications. It is a thin UI over PowSyBl libraries: most
behavior questions are really questions about PowSyBl itself.

## Before you change code

1. Read [`docs/ai/README.md`](docs/ai/README.md) — the index of the knowledge base, with a task-to-document map.
2. Read the documents it lists for your task, and the canonical example classes they point to.
3. Find the closest existing implementation of what you are about to build and follow it. Do not introduce a
   new architectural style, framework, dependency-injection mechanism or cross-view communication path.

## Non-negotiable rules (details in `docs/ai/invariants.md`)

- `MainModel` is the single shared state; views talk to each other only through it and by opening
  pages (`SceneModel.open`, with a route from `Routes`). Per-network state goes in `NetworkStudy`, per-tab state in
  `SceneModel`.
- The application works as a web browser (`docs/ai/windows.md`): whatever leads to a page is a link, and dialogs are shown
  in their tab. Views never create a window.
- Swappable controllers extend `AbstractDisposableController` and register model listeners through
  `listenerManager.listen(...)`, never `addListener` directly.
- Never call slow PowSyBl APIs on the JavaFX Application Thread. Any background job reading or writing a loaded
  network is an `AbstractNetworkTask` run by a JavaFX `Service`; results are applied in `setOnSucceeded`.
- Editors must respect the network busy lock (`SceneModel.networkBusyProperty()`); add editor columns through
  `TableColumnSupport`. Creations and removals go through `NetworkChanges`.
- Every UI string goes in both `i18n/messages.properties` and `i18n/messages_fr.properties`; every `FXMLLoader`
  gets `Messages.bundle()`.
- Keep `fx:id` / `@FXML` field names and `onAction="#method"` handlers in sync between FXML and controller.
- Do not add dependencies without explicit justification and approval.

## Build and verify

```
mvn clean install                 # build + checkstyle + all tests (checkstyle failures fail the build)
mvn test -Dtest=ClassName         # one test class
mvn checkstyle:check@default     # style only, powsybl rules (NOT bare checkstyle:check, see build-and-testing)
mvn clean javafx:run              # run the app
mvn test -Pug-screenshots         # user's guide screenshots (docs/ug/_generated/images)
```

Requires JDK 25. Tests run headless (no display needed). Report test results faithfully, including failures.

Easy to get wrong:

- The code base is Java 25: write current Java, in tests too. `getFirst()`/`getLast()` (sequenced collections), never
  `get(0)` or `get(size() - 1)`; `Stream.toList()`; pattern matching for `instanceof` and `switch`; switch expressions;
  records for plain data carriers; text blocks; unnamed variables `_` for every unused lambda parameter, catch
  parameter or loop variable (`(_, _, newValue) -> ...`, `_ -> ...`, `catch (IOException _)`). Jackson `JsonNode` is
  not a `List`: keep `node.get(0)` there.
- PowSyBl module versions are not written in `pom.xml`: they are managed by the imported `powsybl-dependencies` BOM
  (see domain-and-persistence). Resolve them with `mvn -o dependency:tree` before reading a PowSyBl sources jar; don't
  trust whichever version sits in `~/.m2`.
- Line endings: the repository stores LF (`.gitattributes`: `* text=auto`); working copies use the platform's
  convention (CRLF on Windows, LF on Linux/macOS). Every file you create or rewrite must use the same endings as the
  rest of the working copy (on Windows, CRLF everywhere). Scripted rewrites (Python `open(...).write`, `sed`,
  heredocs) silently produce LF, so convert back if needed. Exception: `*.sh` are always LF (`eol=lf`). Check with
  `git ls-files --eol` (text files must match their `attr/`: `w/crlf` on Windows, `w/lf` for `eol=lf`).
- Keep the knowledge base current: a change to documented behavior updates the matching `docs/ai` document in the
  same change.
- Keep the user's guide current: a user-visible change updates the matching page of `docs/ug` (Sphinx, MyST Markdown;
  see `docs/ug/README.md`) in the same change, using the UI's exact English labels. The guide describes what users
  can do, not bug fixes: a fix restoring the behavior users expect anyway leaves it unchanged (its reason, if not
  obvious, goes in `docs/ai`).
