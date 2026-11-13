# Roomies — Codex Repository Instructions

## 1. Purpose and priorities

Roomies is an individual Software Engineering 2 project at ZHAW (HS26): a web application for organizing a shared household. Its core functions are household management, chores, shared shopping, expense splitting, and transparent gamification.

The USP is the **Roomie Score**, which combines chore contributions, reliability, and voluntary community contributions. The planned AI highlight is **AI Flat Setup**: generating a reviewable household setup from one natural-language prompt.

- Implement the user's current request, not speculative extras.
- Follow the official SE2 assignment and confirmed Roomies decisions. If documentation and implementation disagree, investigate and report the discrepancy; do not silently change business rules.
- Treat planned features as planned until their implementation is verified. Do not claim tests, deployments, or features are working without checking.
- Prefer small, maintainable changes that the student can explain in the oral exam.

## 2. Architecture — mandatory boundaries

- Frontend: **SvelteKit** (prefer TypeScript when consistent with the existing project).
- Backend: **Java / Spring Boot**, providing the REST API and enforcing business rules.
- Database: **MongoDB Atlas**, accessed only through Spring Boot / Spring Data MongoDB.
- Authentication: **Auth0**; protect both frontend routes and backend endpoints.
- AI integration: **Spring AI** communicating with at least one model for a meaningful feature.
- Deployment: **Azure App Service**, Dockerfiles, and GitHub Actions.
- Tests: JUnit, Mockito, parameterized and exception tests, `@SpringBootTest`, MockMvc, JaCoCo.
- API documentation: Postman.

Expected layout (verify the actual repository before editing):

```text
/
  AGENTS.md
  .github/copilot-instructions.md
  README.md
  doc/
  frontend/
  backend/
```

**Never connect SvelteKit directly to MongoDB.** Do not add an alternative database, authentication mechanism, framework, or second application structure without an explicit requirement.

## 3. Domain model and invariants

The current conceptual model contains these six entities:

| Entity | Responsibility |
| --- | --- |
| `Household` | WG settings: name, address, living area, invitation code, optional room details as attributes |
| `MemberProfile` | Application-specific member profile linked to an Auth0 identity and household |
| `Chore` | Chore title, points, deadline, status, assigned member, completion time |
| `Expense` | Shared expense amount, title, date, deadline, creator/payer |
| `ExpenseShare` | One member's amount, payment status, paid-at timestamp, related expense |
| `ShoppingItem` | One item on the household's shared shopping list, quantity, status |

Rules:

- **`Room` / `Rooms` must never be a standalone entity or MongoDB collection.** Kitchen/bathroom/bedroom information may only be stored as attributes of `Household`.
- `Expense` and `ExpenseShare` are different entities. A member's assigned chores and expense shares are two **independent relationships**.
- A household has many members, chores, expenses, and shopping items. In the current scope, a member belongs to one household.
- A chore can be assigned to zero or one member. A share belongs to exactly one expense and one member.
- The MVP has one shared shopping list per household; do not introduce a `ShoppingList` entity without an agreed need.
- Do not invent persistent `Score`, `Achievement`, or `Event` entities. The event planner is a possible extension, not a confirmed MVP requirement; prefer calculating scores from verified domain data.
- Technical identifiers and references belong in code, but **not** as conceptual attributes in the ER diagram.
- Track the actual state and completion timestamps needed for scoring. Apply validation to state transitions.

Allowed states: `ChoreStatus` contains exactly `OPEN`, `ASSIGNED`, `DONE`; `ExpenseShareStatus` contains exactly `OPEN`, `PAID` (overdue can be derived from deadline); `ShoppingItem`: `OPEN`, `BOUGHT`. Confirm the existing implementation before adding or changing status values.

## 4. Authentication, roles, and data protection

- `MEMBER`: ordinary WG functions, such as assigned chores, shopping, expenses, own payment shares, and score views.
- `WG_ADMIN`: inherits ordinary member capabilities and additionally manages the household and membership. Actor inheritance in the use-case diagram **does not** require Java class inheritance.
- Use validated Auth0 access-token identity; never trust a client-supplied user ID or role alone.
- Enforce role permissions, membership, ownership, and household isolation **in the backend**, not only by hiding UI controls.
- Preserve the SE2 requirement that at least one user-associated entity can be edited **only by its authorized user**. For example, personal profile fields are self-editable; admin membership management does not imply unrestricted editing of another user's profile.
- Protect each household's chores, payments, shopping items, and expense data from other households.
- Use non-predictable invitation codes and avoid exposing private household details on invalid codes.
- Never store Auth0 passwords locally. Never commit tokens, API keys, connection strings, or other secrets.

## 5. Exact gamification rules

### Chore Points

- Award points only for **completed** chores, using the chore's fixed point value (e.g., vacuuming `+1`, cleaning the kitchen `+2`).
- Punctuality does **not** change Chore Points.
- Do not count the same chore completion twice.

### Reliability Points

Use the agreed scheme for completed chores and paid expense shares:

- **Before** the deadline: `+1`.
- **On** the deadline / within the agreed due date: `0`.
- **After** the deadline: `-1`.

Date-only versus timestamp boundaries have not yet been finalized. Clarify or explicitly document the decision before implementing comparisons; test boundary cases. Do not invent extra penalties for unpaid or unfinished obligations.

### Community Points

Reward approved, measurable voluntary contributions or organizing work. **Do not** award points solely for event attendance, larger payments, more shopping entries, or arbitrary task creation. Specific triggers and point amounts are not yet finalized.

### Roomie Score, leaderboards, streaks

- The Roomie Score combines **normalized** Chore, Reliability, and Community sub-scores.
- The normalization formula and weightings are **not approved yet**. Never assume `50/30/20` is final.
- Compare members over the same period (e.g., calendar month). Keep lifetime achievements separate if needed.
- Streaks reflect timely obligations, not simply opening the application.
- Keep the calculation explainable and testable.

## 6. Expenses and money

- Use Java `Double`/`double` for monetary amounts, not `BigDecimal`. Calculate expense-share allocations using integer cents internally.
- Maintain a clear distinction between the person who recorded an expense, who paid it, and who owes an expense share.
- Validate that allocated shares sum to the original expense total, with explicit rounding behavior.
- Payments have deadlines and payment timestamps, used for Reliability calculations.
- Only authorized users may settle their own expense shares; design payment confirmation rules explicitly rather than silently trusting an arbitrary request.
- Never give points based on the size of a payment.

## 7. AI Flat Setup — planned workflow

1. The WG admin enters a natural-language description of their household.
2. Spring Boot invokes an AI model via Spring AI.
3. The model returns a **structured draft**, e.g., household settings, room attributes, recurring chore suggestions, point values, and recurring-expense templates.
4. The backend validates and normalizes the draft. Treat prompt and model output as **untrusted data**.
5. The frontend displays editable suggestions and requests explicit confirmation.
6. Only after confirmation may authorized backend code persist the new household and templates.

Do not let the AI register other members, assign Auth0 roles, create real debts without review, or directly write unvalidated records. Provide an understandable error state and a manual setup fallback. Keep model keys server-side.

## 8. Working style for Codex

- For each task, inspect only the **relevant** files, dependencies, scripts, and local conventions before editing.
- Give a short plan for multi-file or risky changes; keep straightforward fixes lightweight.
- Make the smallest coherent change. Avoid unrelated refactors, new dependencies, and speculative features.
- Backend: keep HTTP controllers, DTOs, domain services, repositories, and validation responsibilities clear.
- Generate Java constructors with Lombok (`@NoArgsConstructor`, `@RequiredArgsConstructor` with `@NonNull`, or `@AllArgsConstructor` as appropriate); do not write constructors manually.
- Frontend: use existing SvelteKit conventions, reusable components, accessible forms, loading states, and error handling.
- Use English code identifiers and API names; project README and user-facing documentation should normally remain in German.
- Preserve existing work from GitHub Copilot or other contributors. Never overwrite or undo unrelated changes.
- Do not perform destructive Git operations (`reset --hard`, force push, branch deletion) or modify production/cloud resources without explicit authorization.
- When requirements are ambiguous, implement the clearly defined portion and state the decision needed for the rest.
- Explain significant changes and trade-offs so the student can understand and demonstrate the code.

## 9. Verification and tests

- Write or update appropriate tests when changing behavior; don't add superficial tests just to increase coverage.
- Backend: JUnit, Mockito, assertions, parameterized and exception tests; MockMvc and `@SpringBootTest` for endpoints and role-specific JSON responses.
- Cover authorization failures, users from other households, ownership, invalid inputs, state transitions, duplicate scoring, expense allocation, deadline boundaries, and AI draft validation where relevant.
- Run the repository's **actual** configured checks (for example Maven tests or frontend check/build commands). Verify commands before executing them.
- GitHub Actions must execute tests; JaCoCo coverage should be measured and reported, with approximately 90% as a target rather than a reason to write meaningless tests.
- In the final task summary, state which checks actually ran, their results, and any checks that could not run.

## 10. GitHub, documentation, and deployment

- Respect existing GitHub Issues, iterations `SW01`–`SW13`, and project statuses `Ready`, `In Progress`, `Done`.
- Issues need verifiable acceptance criteria; completed issues should be `Closed`.
- Use branches sensibly; **do not delete merged branches**, as required by SE2.
- Keep the root `README.md` aligned with the official template: introduction; Explore/Create/Evaluate boards; pitch feedback; use-case and ER models; state descriptions; UI mockups; implementation; AI; optional requirements; conclusion/backlog.
- Store diagrams and images under `/doc`; document API endpoints in Postman.
- Don't present unimplemented optional features or autogenerated mockup screens as completed work.
- Frontend and backend deployments use Dockerfiles, GitHub Actions, and Azure App Service; retain deploy logs. Do not claim a deployment succeeded unless verified.
- The official submission date is **December 20, 2026** (end of SW14); check Moodle for the precise deadline time.

## 11. Switching between Copilot and Codex

- Both agents work on the **same repository and Git history**. Check the current branch, modified files, and recent changes before starting work.
- `.github/copilot-instructions.md` is primarily Copilot's repository guidance; this root `AGENTS.md` is Codex's guidance. Copilot may also consume `AGENTS.md` in supported environments.
- Keep their business rules **consistent** if either instruction file changes. Do not assume Codex automatically reads Copilot's special instructions file.
- Finish each task with a concise handoff: changed files, implemented behavior, tests run, known limitations, and next issue.
- If the requested change is covered by an existing GitHub Issue, use its scope and acceptance criteria. Do not silently mark issues closed or modify the GitHub Project without being asked.
