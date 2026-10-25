# Smart Food Delivery Management System — Project Rules

**Document ID:** `PROJECT_RULES.md`  
**Version:** 1.0 — Team engineering baseline  
**Scope:** Phase 1 + Phase 2, Sprints 1–5  
**Team:** Mohammed, Omar, Ibraheem  
**Stack:** Java 25, Maven, JUnit 5, Mockito, JaCoCo, GitHub, GitHub Actions, SonarQube, PlantUML  
**Workflow:** GitHub Flow  
**Status:** Mandatory working rules; proposed design contracts require team approval before being treated as frozen.

> **Instruction for every contributor and AI coding assistant:** Read this entire file before proposing or changing anything. Also read the relevant requirements, `../../Downloads/DESIGN_SPEC.md`, the canonical UML, and the actual existing code. Work on the assigned task only. **Do not guess missing requirements, silently change shared contracts, or claim checks passed without running them.**

## 1. Authority, scope, and change control

### 1.1 Sources of truth

Use these references in this order for the *kind of information they govern*:

| Reference | Governs |
|---|---|
| Official course assignment (provided by the team) | Required user stories, acceptance criteria, tools, design patterns, deliverables |
| `PROJECT_RULES.md` | Team-wide engineering, review, testing, Git, and assistant behavior |
| `../../Downloads/DESIGN_SPEC.md` | Proposed/approved classes, packages, fields, constructors, method contracts, invariants |
| `docs/uml/SmartFoodDelivery_Full_UML.puml` | UML representation of the current design |
| Actual source code and tests | What has really been implemented and verified |

- The assignment controls **what must work**. The design specification controls **how our team proposes to organize it**. Neither the proposed specification nor UML automatically overrides an acceptance criterion.
- `../../Downloads/DESIGN_SPEC.md` and UML began as a **proposed baseline**, not a proven implementation. Before coding a shared API, confirm that the team approved it. Never misrepresent an unapproved design decision as fixed.
- If sources conflict, **stop on the conflicting part**, identify the exact conflict, and request a team decision. Do not quietly choose a new design.
- Do not introduce unrequested features (GUI, SQL, web server, online payments, authentication framework, extra architectural layers, etc.) as prerequisites. The baseline is a **console application using in-memory repositories** unless a team-approved decision changes it.
- The inventory currently describes **62 proposed Java types**, not an obligation to create 62 empty files immediately. Implement only types needed by the assigned story, while preserving the agreed interfaces.

### 1.2 Approval required for architectural changes

A Pull Request with team approval is required before any of these changes:

- Adding, removing, renaming, relocating, or merging shared classes, packages, or interfaces.
- Changing public method names, visibility, parameters, return types, constructors, enums, or exceptions relied on by other modules.
- Changing inheritance, Strategy/Observer contracts, repository contracts, ownership of business rules, or dependency direction.
- Changing order lifecycle rules, pricing formulas, delivery policies, driver eligibility, or external behavior.
- Adding dependencies, changing Java/Maven/plugin versions, changing the test framework, modifying CI or coverage exclusions.
- Changing `../../Downloads/DESIGN_SPEC.md`, the canonical UML, or this rules file.

**Process:** open an Issue or design discussion → explain motivation, affected classes/tests, and migration impact → obtain explicit agreement → change design docs, source, and tests together in a reviewed PR. Small internal refactors that preserve public behavior and contracts can proceed within an assigned branch.

## 2. Required architecture

Use the agreed packages below (subpackages are allowed only if approved and justified):

```text
src/main/java/com/smartfooddelivery/
  domain/model/
  domain/enums/
  service/
  strategy/driver/
  strategy/delivery/
  strategy/pricing/
  strategy/discount/
  observer/
  integration/
  repository/
  repository/memory/
  presentation/
src/test/java/com/smartfooddelivery/   # mirror production packages
```

**Dependency rules:**

- `domain`: business objects and invariant enforcement. Must not import presentation, persistence implementations, IntelliJ APIs, or integration adapters.
- `service`: coordinates use cases, repositories, strategies, and event publication. Must not implement UI or embed duplicated domain calculations.
- `strategy`: interchangeable decision/calculation algorithms behind stable interfaces; avoid selecting algorithms with giant `if`/`switch` chains.
- `observer`: order event publication and consumer notification logic; avoid hardcoding output or sending mechanisms in `Order`.
- `repository`: interfaces used by services. `repository.memory`: their in-memory implementations. UI never manipulates internal repository maps.
- `integration`: boundaries for notification delivery and cash payment processing; easy to substitute with Mockito.
- `presentation`: console input/output and wiring; must not contain business rules.

**Dependency direction:** high-level use cases depend on interfaces, not concrete adapters. Use **constructor injection**. Avoid service locators, global mutable state, cyclic dependencies, and unnecessary singletons.

## 3. Non-negotiable domain rules

### Orders and catalog

1. Each order belongs to **one restaurant** and one customer; never combine items from multiple restaurants.
2. Place-order validation rejects: empty orders, nonpositive quantities, unavailable/nonexistent items, invalid addresses, restaurants outside the delivery zone, and orders below the restaurant minimum.
3. Check menu item IDs, availability, and authoritative price against the current restaurant menu. **Do not trust client-provided item names/prices.**
4. `OrderItem` stores a **unit-price snapshot** so later menu changes do not alter past order totals.
5. The order begins as `PENDING`. Allowed forward transitions are:
   `PENDING → CONFIRMED → PREPARING → READY → OUT_FOR_DELIVERY → DELIVERED`.
6. Cancellation is permitted **only from `PENDING`**; cancellation sets `CANCELLED` and is terminal. Skip/backward transitions are invalid. `DELIVERED` is terminal and cannot be modified.
7. An order needs an assigned driver before entering `OUT_FOR_DELIVERY`. Baseline driver assignment is allowed when the order is `READY`.
8. `Order` enforces its lifecycle and invariants. `OrderService` coordinates validation, persistence, and events. **Do not duplicate the transition table in the UI or other services.**

### Drivers and delivery

9. Only `AVAILABLE` and type-eligible drivers are considered. On successful assignment, the driver becomes `BUSY` and the order stores that driver's ID.
10. No eligible/available driver means a clear rejection; **never mark a driver Busy if assignment fails**.
11. Candidate eligibility is evaluated before `DriverSelectionStrategy` ranks candidates. `NearestDriverStrategy` uses driver-to-restaurant pickup distance; `FastestDriverStrategy` uses an explicitly documented estimated travel time.
12. `BicycleDriver`, `MotorcycleDriver`, `CarDriver`, and `ElectricVehicleDriver` enforce their distinct eligibility rules. Vehicle limits must be configurable and tested at their boundaries.
13. Distinguish **pickup distance** (driver → restaurant) from **delivery distance** (restaurant → customer). Do not interchange them in eligibility or pricing.

### Pricing, payment, time, notifications

14. Use `BigDecimal` for all monetary values. No `double`/`float` for money. Centralize currency and rounding rules.
15. Price breakdown: `total = subtotal + deliveryFee + surcharge − discount`. All values must have valid signs; the final total must not be negative.
16. Apply **one dynamic pricing strategy per order** under the current baseline. Express surcharge must be charged **exactly once**; promotional discounts must not be applied twice. Do not silently stack peak, express, and promotions.
17. Delivery fee depends on delivery distance. The chosen formula and rates are team-approved configuration, not unexplained constants.
18. Only **cash payment** is required. Reject invalid amounts and duplicate processing; record payment status consistently. Do not add real payment gateways.
19. Use `Instant` for event/scheduled timestamps, `Clock` for testable time-dependent behavior, and an explicit `ZoneId` for peak-hour policies. Avoid direct `Instant.now()`/`LocalDateTime.now()` inside core services and rules.
20. Use Observer for order-status and driver-assignment notifications. Notify customers of assignment, out-for-delivery, and delivery. **Do not publish successful-change notifications when a state transition or assignment fails.** Publish after the corresponding successful update.
21. A notification transport failure must not silently corrupt a valid order update. Handle/report that failure according to the approved baseline.

### Security and data integrity

22. Never commit passwords, tokens, secrets, `.env` files with credentials, or personal production data. Use safe local sample data.
23. Never store or compare plaintext passwords in application data. Keep stored password hashes private and use a team-approved secure verification mechanism.
24. Validate `null`, blank strings, invalid UUID references, coordinates, negative money, quantities, capacity/range limits, and absent entities at appropriate boundaries.
25. Protect invariants: private fields, controlled mutations, immutable/defensive collection views, and no generic setters on completed orders.

## 4. Unresolved business values — do not fabricate

**Not defined numerically by the course document:** currency/rounding, minimum-order figures, restaurant radii, travel-distance approximation, base/per-km fee, peak-hour interval/rate/timezone, express fee, promotion rate, driver speeds and restrictions, EV remaining-range assumptions, notification wording, and precise credential/sample-data policy.

Before implementing a rule that depends on any of these, record a team-approved choice in `../../Downloads/DESIGN_SPEC.md` (and tests/configuration as relevant). **No assistant or teammate may present a guessed threshold as an official course requirement.** If a value is undecided, identify it as **OPEN DECISION** and focus on unrelated work rather than hardcoding a guess.

## 5. Clean code and object-oriented design

**Required:**

- Use Java conventions: `UpperCamelCase` classes/interfaces/enums; `lowerCamelCase` methods/fields; `UPPER_SNAKE_CASE` constants; descriptive names. Match existing approved names exactly.
- One primary responsibility per class, with methods doing one coherent job. Prefer composition and small interfaces over bloated abstractions; use inheritance only for the agreed subtype relationships.
- Follow SOLID, DRY, KISS, and encapsulation **without creating complexity purely to satisfy an acronym**.
- No duplicated business validation across multiple layers. Keep calculations deterministic and side effects explicit.
- Avoid magic numbers, unexplained boolean flags, deep nesting, giant methods/classes, broad `catch (Exception)`, swallowed exceptions, unnecessary `null`, wildcard imports, dead code, and commented-out implementations.
- Prefer `Optional<T>` for expected missing repository results; do not use it for every field/parameter. Return immutable/defensive collections where callers must not mutate internal state.
- Use appropriate exceptions with messages that explain the failure without exposing secrets. Never use exceptions for ordinary successful control flow.
- Use `BigDecimal.compareTo()` for numerical monetary comparisons; define rounding centrally; do not rely on `BigDecimal.equals()` for monetary equality when scale may differ.
- Avoid `System.out`/`Scanner` outside `presentation` or the explicitly approved `ConsoleNotificationSender`.
- Add comments for **why**, constraints, and non-obvious decisions; do not narrate obvious code. Keep Javadoc accurate. At least **one entire class, including its fields, constructors, and methods, must be fully documented with Javadoc** as required by the assignment.
- No placeholder methods, fabricated implementations, skipped failures, or silent behavior changes. Build only what the assigned acceptance criteria need.

**Review heuristics (not rigid automatic failures):** if a method is hard to understand without scrolling, a class has many unrelated responsibilities, or a conditional repeats across subclasses, propose decomposition or polymorphism and explain why it improves maintainability.

## 6. Tests are part of every feature

**Tools:** JUnit 5 + Mockito; JaCoCo for coverage. Test files mirror the packages under `src/test/java`.

- Every applicable user-story acceptance criterion must have a test. Include **positive, negative, boundary, and state-transition** scenarios.
- Test public behavior and observable outcomes; don't tie tests to private implementation details.
- Mock **external collaborators** (especially `NotificationSender`, `PaymentProcessor`, repositories when isolating a service, and injected `Clock` as appropriate). Do not mock the actual class/algorithm under test.
- Ensure tests are deterministic: fixed clocks, explicit inputs, isolated fixtures, controlled ordering, no arbitrary sleeps, no dependency on current local time or execution order.
- Verify both **returned state** and relevant interactions: persisted changes, correct notifications, no notifications on rejected transitions, exactly-once handling where applicable.
- Money tests assert calculations and boundary rounding. Pricing tests cover normal, peak, express, and promotional cases, plus incorrect strategy combinations.
- Driver tests cover nearest/fastest differences, unavailable drivers, no eligible driver, all four driver types, and limits exactly at/around thresholds.
- Order tests cover every valid adjacent transition, invalid forward/backward jump, cancellation boundary, immutable delivered orders, bad quantities, unavailable items, delivery-zone/minimum checks, and scheduled orders in the past/future.
- Prefer **small focused tests** with descriptive names (`shouldRejectUnavailableMenuItem`, etc.). Do not weaken or delete valid failing tests just to obtain green CI.
- Do not game coverage by adding meaningless assertions or tests that execute code without verifying behavior.

### Coverage policy

- **Team target:** at least **80% line coverage of business-critical domain and service code**, plus thorough branch/negative-path testing. This is a **team goal**, not a number specified by the assignment.
- Coverage percentages must be measured by JaCoCo on real compiled tests; never report them from guesses.
- Do not exclude difficult production code simply to improve percentages. Any exclusion must be justified, minimal, documented, and approved in a PR.
- Generated coverage output belongs in `target/` and must not be committed. HTML report normally appears at `target/site/jacoco/index.html` **once the Maven JaCoCo plugin is configured**.
- IntelliJ's JaCoCo runner and the **Maven JaCoCo plugin** are separate configurations. The presence of JaCoCo in IntelliJ does not prove Maven coverage works.

## 7. Maven, build, and CI consistency

- Use **Java 25** for the agreed build. All three contributors and GitHub Actions must target a compatible JDK 25 toolchain unless an approved change says otherwise.
- Maven's `pom.xml` is the source of truth for dependencies/plugins. Do not manually add JARs or use different dependency versions on different machines.
- Required build/test ecosystem: JUnit Jupiter (5), Mockito, Maven Surefire, JaCoCo Maven plugin, GitHub Actions, SonarQube. Configure versions explicitly/compatibly when added; do not assume they are already configured.
- Run from repository root (once plugins/dependencies are set up):

  ```bash
  mvn clean verify
  ```

- A PR must pass compilation, tests, and any configured static-analysis/coverage checks. Keep `.github/workflows/` updated when build expectations change.
- Keep `.gitignore` appropriate for Java/Maven/IntelliJ (`target/`, `.idea/`, `*.iml`, logs, local secrets, etc.). Commit source, tests, `pom.xml`, approved docs, and workflow definitions; do not commit generated binaries or coverage reports.
- If a build or tool isn't available, clearly report **NOT RUN** and why. Never claim **BUILD SUCCESS**, coverage values, or green SonarQube status without evidence.

## 8. SonarQube quality standards

- Aim for a **passing configured SonarQube Quality Gate**. The assignment does not supply an exact numerical gate, and a local target does not override whichever gate the team/configuration actually uses.
- No newly introduced blocker/critical bugs or security vulnerabilities; review and resolve security hotspots appropriately.
- Review maintainability issues: duplication, cognitive complexity, dead code, inappropriate visibility, resource leaks, and exception handling. Fix root causes rather than silencing rules.
- Avoid unjustified `@SuppressWarnings`, analyzer exclusions, and superficial refactors made only to hide findings.
- If a rule is a genuine false positive, explain and document the rationale during review. Do not call an analysis clean if it has not run.
- Re-run relevant tests after fixing static-analysis issues; maintain behavior and update tests when contract-approved changes require them.

## 9. GitHub Flow — mandatory collaboration process

**No normal feature development directly on `main`.** `main` represents reviewed, working code.

1. Create or take an Issue/Trello task with scope, acceptance criteria, owner, and affected areas.
2. Update local `main` before branching: `git switch main` → `git pull --ff-only origin main`.
3. Create a short-lived branch **from the latest main**, e.g. `feature/order-placement`, `test/driver-strategies`, `fix/cancel-validation`, `docs/uml-update`.
4. Change only files needed for the assigned task. Commit in small logical units with clear messages.
5. Push your branch and open a Pull Request against `main`; link the task/Issue.
6. Require **at least one review from someone other than the author**, passing required CI checks, and resolved comments before merging. Team Lead also submits PRs and receives reviews.
7. Use **Squash and merge** by default unless the team explicitly chooses another consistent merge method. Delete the merged branch; pull updated `main` before the next task.

**Never:** force-push `main`, push directly to `main` for routine work, commit secrets, commit another member's unfinished changes, resolve conflicts blindly, or overwrite shared interfaces to make one local feature compile.

**If two tasks affect the same API:** coordinate first, agree on signatures and ownership, and sequence PRs or split interfaces deliberately. Don't wait until merge conflicts reveal the design problem.

**Recommended GitHub protection:** require PR before merge, at least one approval, required CI status checks once created, and block force pushes/deletion of `main` where repository settings permit. Repository permissions and GitHub plan can affect which settings are available.

## 10. Pull Request quality checklist

Every PR description must contain:

- **Task / story:** what requirement it addresses.
- **Scope:** touched classes and why.
- **Behavior:** what changed, including negative cases.
- **Tests:** tests added/updated and actual command/result.
- **Quality:** JaCoCo/SonarQube result if available, or clearly **NOT RUN**.
- **Design impact:** whether signatures, dependencies, UML, or `../../Downloads/DESIGN_SPEC.md` changed; link approval if so.
- **Risks / open decisions:** unresolved values, edge cases, conflicts, or follow-up work.

Do not merge when acceptance criteria fail, the build fails, unresolved conflicts remain, or a required design approval is missing.

## 11. Definition of Done (DoD)

A feature is **DONE** only when all applicable checks are satisfied:

- [ ] Requirement and acceptance criteria are understood and covered.
- [ ] Code follows approved architecture/contracts and clean-code rules.
- [ ] Inputs, invalid paths, and domain invariants are handled.
- [ ] Unit tests cover meaningful happy, unhappy, boundary, and relevant interaction paths.
- [ ] `mvn clean verify` passes in the configured environment.
- [ ] JaCoCo coverage is reviewed against the team target; no unjustified exclusions.
- [ ] SonarQube findings/Quality Gate are checked when CI integration is available.
- [ ] UML and design spec match any **approved** changed public structure.
- [ ] Javadoc/documentation remains accurate; required fully documented class is maintained.
- [ ] PR reviewed by another teammate; CI green; merged through GitHub Flow.

If any item is unavailable/not configured, the task remains **IN PROGRESS / BLOCKED**, not automatically DONE. Clearly identify the missing check.

## 12. Mandatory operating instructions for AI assistants

These rules apply whether the assistant is used in IntelliJ, ChatGPT, Claude, Copilot, Cursor, or another editor.

**Before answering or editing:**

1. Read `PROJECT_RULES.md`, relevant parts of `../../Downloads/DESIGN_SPEC.md`, the canonical UML, the assigned Issue/Trello card, and relevant current code/tests.
2. Identify the specific user story, files likely affected, interfaces consumed, and acceptance criteria. **Do not assume repository files were read if you don't have access to them.** Ask for needed content or explicitly state the limitation.
3. Check for existing classes/services before proposing new ones. Preserve existing package names, signatures, public behavior, and style.
4. Flag missing business values or source conflicts as **OPEN DECISION**. Do not invent details or silently reinterpret the assignment.

**While helping:**

5. Work only within the authorized scope. Do not perform broad cleanup, change unrelated files, update dependencies, rename packages, or modify architectural contracts without approval.
6. Keep suggestions minimal, specific, maintainable, and consistent with Java 25, Maven, JUnit 5, Mockito, JaCoCo, and SonarQube.
7. Preserve business invariants, security, and tests. Do not suggest removing validations or weakening tests to make the build pass.
8. When recommending a change, explain **why**, which contract/files/tests are affected, and whether UML/docs require an update.
9. **Never fabricate:** code execution results, test counts, coverage %, SonarQube findings, package contents, method signatures not found in sources, professor requirements, completed merges, or approvals.
10. When uncertain, prefer a narrow clarification/design decision over changing shared behavior. When answering conceptual questions, distinguish **agreed team rules**, **documented course requirements**, and **your own suggestion**.

**After helping:**

11. Give a concise change summary, exact files affected, relevant verification commands, and clearly separate **verified results** from **not executed** checks.
12. If a design change was approved, remind the contributor to update `../../Downloads/DESIGN_SPEC.md` and `docs/uml/SmartFoodDelivery_Full_UML.puml` in the same PR.

**Priority:** correctness and acceptance criteria → architectural consistency → deterministic tests → security and maintainability → minimal scope → convenience. No assistant may override an explicit team-approved decision without surfacing the conflict.

## 13. Project-specific acceptance coverage map

| Sprint | Stories | Minimum validation focus |
|---|---|---|
| 1 — Authentication & Catalog | US1.1–US1.3 | valid/invalid login; open-only restaurants; available-only menu items; prices |
| 2 — Orders & Policies | US2.1–US2.4 | PENDING creation; correct total; reject invalid items/quantities/address/zone/minimum; cancellation rules |
| 3 — Drivers & Notifications | US3.1–US3.4 | available/eligible selection; nearest/fastest strategies; Busy state; notifications + mocked sender |
| 4 — Status, Pricing, Payment | US4.1–US4.4 | lifecycle transitions; delivery distance fee; normal/peak/express/promo; cash payment state |
| 5 — Polymorphism | US5.1–US5.4 | standard/express/scheduled rules; bicycle/motorcycle/car/EV restrictions |

## 14. Keeping this file active for every teammate and model

- Commit this document at **repository root** as `PROJECT_RULES.md`.
- Link it prominently from `README.md` and each major development Issue or Pull Request template.
- Every teammate must explicitly provide access to this file (open it, attach it, or instruct their assistant to read it). **A file in GitHub is not automatically read by every AI model or chat.**
- Start a new AI work session with this short instruction:

  > Read `PROJECT_RULES.md`, `../../Downloads/DESIGN_SPEC.md`, and the applicable UML before proceeding. Follow their approved architecture and contracts, identify any conflicts/open decisions, and limit changes to my assigned task. Do not claim tests or analysis passed unless actually run.

- If the chosen coding assistant supports dedicated repository instruction files, the team may add a small pointer file that references `PROJECT_RULES.md`. Keep **one authoritative rules document** instead of maintaining conflicting copies.

---

**Maintenance:** Update this file only via a reviewed Pull Request. Keep it synchronized with the approved design, actual code, CI configuration, and any new written course instructions. The goal is a correct, maintainable, testable team project—not paperwork or class-count targets.
