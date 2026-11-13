# GitHub Copilot Instructions – Roomies

## 1. Project Context

- **Project:** Roomies – a web application for organizing shared households (flatshares).
- **Course:** Software Engineering 2, ZHAW, Fall Semester 2026; individual project.
- **Goal:** Centrally manage household chores, shared shopping, household expenses, and members' contributions.
- **Unique Selling Proposition (USP):** Transparent gamification using Chore Points, Reliability Points, Community Points, and an overall Roomie Score derived from them.
- **Planned AI feature:** Prepare a reviewable shared-household setup from a natural-language prompt (AI Flat Setup).
- **Important:** Consistently distinguish planned features from features that have actually been implemented. Never fabricate project progress.

## 2. Mandatory Architecture and Technologies

- **Frontend:** SvelteKit, preferably with TypeScript.
- **Backend:** Java with Spring Boot.
- **Persistence:** MongoDB Atlas through Spring Data MongoDB.
- **Authentication:** Auth0; both the frontend and Spring backend must be protected.
- **AI integration:** Spring AI to connect to at least one AI model used for a meaningful purpose.
- **Deployment:** Frontend and backend on Azure App Service; Dockerfiles and GitHub Actions.
- **Quality assurance:** JUnit 5, Mockito, parameterized tests, exception tests, `@SpringBootTest`, `MockMvc`, JaCoCo, and GitHub Actions.
- **API documentation:** Postman.
- The frontend must **never access MongoDB Atlas directly**. All database access must go exclusively through the Spring Boot backend's REST API.
- Keep the frontend (`/frontend`) and backend (`/backend`) separate. Project documentation belongs in `/README.md`; diagrams and images belong in `/doc`.
- Before making changes, inspect the actual folder structure, dependencies, versions, and existing conventions. Do not introduce competing frameworks or a second project structure.

## 3. Business Domain

Roomies has the following planned domain entities:

1. **Household:** A shared household with a name, address, living area, invitation code, and optionally simple information about its rooms.
2. **MemberProfile:** An application profile associated with an Auth0 user, containing a display name, email address, role, and household membership; no separate password management.
3. **Chore:** A household task with a title, point value, deadline, status, assigned member, and completion timestamp.
4. **Expense:** A shared-household expense with a title, amount, creation date, deadline, creating member, and, where applicable, the member who paid.
5. **ExpenseShare:** An individual member's share of an expense, including the member, share amount, payment status, and payment date.
6. **ShoppingItem:** An entry on the shared shopping list with a name, quantity, and status.

**Binding modeling decisions:**

- `Room` / `Rooms` must **never become a separate entity or MongoDB collection**. Kitchens, bathrooms, bedrooms, etc. may only be represented as simple attributes of `Household`, if required.
- `ExpenseShare` and `Expense` are separate entities. A member can have many expense shares; this relationship is independent of the member's relationship to chores.
- A household can have many members, chores, expenses, and shopping items.
- Under the current concept, a member belongs to exactly one household.
- A chore is assigned to at most one member. A member may have multiple chores.
- An expense share belongs to exactly one expense and exactly one member.
- In the MVP, each household has one shared shopping list; a separate `ShoppingList` entity is not needed at this stage.
- `Event`, `Achievement`, `Score`, and `Room` must **not be created automatically as entities**. Events and additional persistence for achievements are possible later extensions. Scores and rankings should initially be computed from domain data.
- Technical MongoDB IDs and references are necessary in the implementation, but must not appear as business attributes in the conceptual ER diagram.
- Do not change existing entities or cardinalities without a business justification.

## 4. User Roles and Authorization

- **MEMBER (household member):** Can use general household features, such as working on chores, managing shopping items, recording expenses, handling their own payments, and viewing scores.
- **WG_ADMIN:** Is also a household member and can additionally create or manage the household and manage its members.
- The admin conceptually inherits a member's capabilities; this does not require Java entity-class inheritance.
- Auth0 handles login and user identity. Do not implement or store local passwords.
- Backend: Validate Auth0 access tokens and derive the user's identity on the server from the verified token.
- Check **role, household membership, and resource ownership** on the server. Frontend visibility is not an access-control mechanism.
- At least one user-associated entity must be editable only by its authorized user. For `MemberProfile`, personal profile data may only be changed by that person; admin member-management privileges must not implicitly allow editing other members' personal profile fields.
- Completing an assigned chore and marking an expense share as paid must be restricted to the authorized member. Administrative changes to chore assignments require separate authorization rules.
- Prevent users from accessing or modifying data belonging to other households (tenant isolation).
- Invitation codes must be unique and sufficiently difficult to guess; invalid codes must not expose internal data.

## 5. Business Workflows and States

- **Chore:** `OPEN` → `ASSIGNED` → `DONE`; `ChoreStatus` contains exactly these three values.
- **ExpenseShare:** `OPEN` → `PAID`; `ExpenseShareStatus` contains exactly these two values. Overdue may be derived from an unpaid share and an expired deadline.
- **ShoppingItem:** `OPEN` → `BOUGHT`.
- Use enums for defined states and validate allowed state transitions in the service layer.
- Chores and payments must retain both their deadlines and actual completion or payment timestamps in a traceable manner.
- The planned rotation logic for recurring chores must not be silently replaced with arbitrary assignments.
- Handle monetary values in Java using `Double`/`double`, not `BigDecimal`. Calculate expense-share allocations using integer cents internally. Use consistent currency information (preferably CHF for the MVP).
- The sum of `ExpenseShare` amounts must equal the expense amount being distributed; handle rounding rules explicitly.
- Prevent unauthorized or duplicate changes to statuses and points.

## 6. Gamification – Binding Rules

### Chore Points
- Every chore has a fixed point value based on its effort (e.g., vacuuming +1, cleaning the kitchen +2).
- Award or count points for chores that were actually completed, not merely created or assigned.
- Points must not be awarded more than once for the same completion.
- **Punctuality must not affect Chore Points.**

### Reliability Points
- Applies to completed chores and paid expense shares:
  - **Before the deadline:** `+1`
  - **On the deadline / on time:** `0`
  - **After the deadline:** `-1`
- Use one consistent, explicitly defined date/time calculation and test boundary cases.
- Unfinished, overdue obligations may be displayed. Additional deductions for them have not yet been agreed upon and must not be invented.
- The amount of money paid must **not** generate additional points.

### Community Points
- Planned to reward voluntary contributions and organizational initiative.
- Do not award points solely for attending events or for financial capacity.
- Specific triggers and point values have not yet been finalized. Propose them when needed, but do not implement them without approval.

### Roomie Score, Rankings, and Streaks
- The Roomie Score combines normalized component scores from Chores, Reliability, and Community.
- The final normalization formula and weighting are **still undecided**. Do not present a fixed weighting (e.g., 50/30/20) as an approved rule.
- When comparing members in rankings, prefer the same time period (e.g., a month) rather than only lifetime totals.
- Streaks should reflect on-time obligations, not daily app logins.
- Initially, calculate scores in a transparent and traceable way using existing chores, payments, and approved community actions whenever possible.

## 7. AI Flat Setup (Planned AI Feature)

- A WG admin describes a new shared household in natural language.
- Spring AI generates a **structured draft** with household settings, simple room information, suggested recurring chores, point values, and recurring-cost or expense templates.
- Use validated Java DTOs or structured JSON outputs instead of unverified free-form text.
- The backend validates required fields, numbers, states, limits, and permitted data mappings.
- Display the draft in the frontend. **Persist data only after the WG admin explicitly confirms the draft.**
- The AI must not register other users, assign Auth0 roles, mark payments as paid, or perform unchecked data modifications.
- All actual household members must join using an invitation code and Auth0.
- Clearly label AI-generated content as suggestions, and treat prompts and model responses as untrusted input.
- Provide understandable error messages and a standard manual setup path if the AI model is unavailable.
- Never store API keys in the repository or frontend; use secure environment variables or Azure configuration.

## 8. Code Quality and Development Workflow

- Work **incrementally and issue by issue**. Implement the specifically requested feature instead of adding unrelated features without being asked.
- Read the relevant existing files first, and preserve the current structure and functionality.
- Prefer straightforward, maintainable solutions that are easy to explain during an oral examination over unnecessary abstractions.
- Use consistent English names for Java classes, methods, variables, API paths, and TypeScript identifiers. Write project documentation and business-domain explanations in German.
- Backend: Separate controllers (HTTP), services (business logic), repositories (data access), and DTOs (API contracts).
- Generate Java constructors with Lombok (`@NoArgsConstructor`, `@RequiredArgsConstructor` with `@NonNull`, or `@AllArgsConstructor` as appropriate); do not write constructors manually.
- Use input validation, consistent HTTP status codes, clear error responses, and centralized handling of common exceptions.
- Avoid exposing database entities directly as API request objects without proper control.
- Frontend: Follow SvelteKit conventions, use reusable components, understandable forms, and loading/error states.
- Align the UI conceptually with the existing Roomies mockups; do not invent supposedly implemented screens.
- Do not add unnecessary dependencies, frameworks, microservices, or database technologies.
- Briefly explain proposed changes to the data model, security approach, or scoring rules, and ask about decisions that remain open.
- When proposing changes, identify the affected file paths and the responsibility of any new or modified files.
- For complex logic, briefly explain why an approach is used, not just the code. Keep code comments concise and meaningful.
- Never expose secrets, passwords, tokens, API keys, connection strings, or personal data in code, logs, or the Git repository.

## 9. Testing and Quality Assurance

- Write appropriate JUnit tests for every new or modified business rule.
- Use Mockito for isolated service tests; use assertions, parameterized tests, and exception tests where appropriate.
- Test REST endpoints by role using `@SpringBootTest` and `MockMvc`; verify HTTP status codes and relevant JSON fields.
- At minimum, cover: unauthenticated requests, incorrect roles, access to another household, access to another user's resource, invalid inputs, and valid standard cases.
- Test one-time Chore Point allocation, Reliability boundary cases, expense distribution, state transitions, and AI response validation.
- GitHub Actions must run JUnit tests automatically; generate JaCoCo reports and document coverage in the README using a badge.
- Aim for high, meaningful test coverage (guideline: approximately 90%) without prioritizing the coverage percentage over valuable tests.
- Before making changes, inspect the project's existing test and build commands. Report honestly which tests were actually executed.

## 10. GitHub, Documentation, and Deployment

- The repository is private; the GitHub Project uses sprints/iterations and the statuses `Ready`, `In Progress`, and `Done`.
- Issues must include a description and verifiable acceptance criteria; completed issues must be `Closed`.
- Use appropriate feature branches and pull requests. **Do not delete merged branches** (SE2 requirement).
- Keep `README.md` up to date according to the official project template: Introduction; Explore/Create/Evaluate; Pitch Feedback; Use Cases; Conceptual ER Model and States; UI Mockups; Implementation; AI Features; Optional Requirements; Conclusion/Backlog.
- Document implemented REST endpoints in Postman.
- Dockerfiles and GitHub Actions are used to deploy both components to Azure App Service; deployment logs must remain traceable in GitHub.
- Document optional requirements only if they have actually been implemented (e.g., SonarQube, E2E tests, third-party integrations, complex database queries).
- Goal: Complete the main features by SW13 if possible. The official submission deadline according to the SE2 assignment is the end of SW14 (December 20, 2026); check Moodle for exact details.

## 11. Copilot's Workflow for Every Development Task

1. **Review context:** Read affected files, project conventions, and business requirements.
2. **Plan briefly:** State what will change and which files will be affected.
3. **Implement precisely:** Make only the requested changes and preserve existing functionality.
4. **Secure the change:** Consider permissions, tenant isolation, validation, and error scenarios.
5. **Test:** Write or update relevant tests and run them when possible.
6. **Summarize:** Briefly document changes, tests actually run, remaining problems, and open decisions.
7. **Do not treat assumptions as facts:** Do not independently assume unresolved scoring formulas, Community Point rules, or optional features have already been approved.

**Priority:** In case of conflicts, the official SE2 project requirements and explicitly confirmed business decisions take precedence over general suggestions in this file. Inspect existing code before changing it; do not force potentially outdated technology versions.
