# Project rules: path-of-exile-starter end-to-end checks

Rules that apply only to this project. Read [AGENTS.md](AGENTS.md) first; this file adds to it.

## What this project tests

The running stack of this repository: the aggregator and the Telegram bot (webhook). How to start the stack and
run each test set: [docs/running.md](docs/running.md) and [docs/telegram-checks.md](docs/telegram-checks.md).

## Deliberate differences from the template

- **Java 25**, not 21: the rest of the repository and its CI use JDK 25 (`gradle/compilation.gradle`).
- **q4j 0.17.0**: the UI checks use its `selenide` module.
- **Selenide has no version here.** q4j keeps Selenide off its consumers' compile classpath, so it is declared
  without a version and `consistentResolution` in `gradle/compilation.gradle` takes the version q4j resolves.
  Do not add a Selenide version to the catalog.
- **Import grouping** in `tools/checkstyle/checkstyle.xml` treats `io.starter` as the project's own imports.

## Where code goes (additions to AGENTS.md section 2)

- Clients of systems that are not HTTP APIs live under `service.telegram`: the TDLight user client and its
  session helpers in `service.telegram`, the browser session and the Web K page object in
  `service.telegram.web`. Like an `ApiService`, they only talk to the outside and assert nothing.
- The Web K page object is split into components (`service.telegram.web.component`, each extends q4j
  `Component` and finds its elements with `@FindBy`). Web K selectors live only there and in the page.
- Offline checks of framework code (parsers, settings, session state) live in `test.framework` and run in the
  default `test`.

## Test sets

| Task              | Package              | Needs                                                        |
| ----------------- | -------------------- | ------------------------------------------------------------ |
| `test`            | everything else      | the running stack                                            |
| `telegramE2eTest` | `test.telegram.e2e`  | stack on the Telegram test environment, saved TDLight session |
| `telegramUiTest`  | `test.telegram.ui`   | the same stack, saved Telegram Web profile                    |

A new Telegram test goes into one of the two Telegram packages; anywhere else it would run in `test`, which has
no Telegram session.

## Test style

- Tests read as one chain: `steps.action().verify().expectation().backToSteps().action()`.
- Steps are created once in `BaseSteps` and must not open a session, start a browser or need a Telegram
  setting when created; sessions open in `openSession()` from `@BeforeClass`.
- UI tests carry `@Sequential`: Selenide binds the browser to one thread.
