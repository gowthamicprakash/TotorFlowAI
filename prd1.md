# TutorFlow AI --- Phase 1 Product Requirements Document

**Document status:** Ready for implementation\
**Product:** TutorFlow AI\
**Phase:** Phase 1 --- Secure Application Foundation & Core AI Workflow\
**Audience:** Vibe-coding tool, frontend/backend developers, product
owner\
**Primary interface:** Standalone web application\
**Primary users:** Independent educators, tutors, and teachers

------------------------------------------------------------------------

## 1. Purpose

This document defines the requirements for Phase 1 of TutorFlow AI.

The MVP has been designed and tested locally. Phase 1 must build on that
validated experience rather than unnecessarily redesigning or replacing
working MVP functionality.

Phase 1 establishes the secure, multi-user application foundation and
proves the central product experience end to end:

1.  A teacher registers and signs in.
2.  The teacher enters the application and lands on the AI chat home
    screen.
3.  The teacher submits a text or voice request.
4.  TutorFlow AI understands the request, asks for clarification when
    required, and obtains confirmation before consequential changes.
5.  The backend performs the authorized operation using only that
    teacher's data.
6.  The assistant reports the result.
7.  The dashboard reflects the same updated data.

The first required end-to-end business workflow is adding and retrieving
students through natural-language chat, with confirmation and dashboard
synchronization.

## 2. Product vision

TutorFlow AI is a voice-first, AI-powered business-management assistant
for independent educators.

It should let educators manage routine teaching-business work through
natural conversation instead of requiring them to navigate multiple
forms and screens. A dashboard remains available for reviewing and
managing structured information.

**Product principle:** Chat is the primary working surface; the
dashboard is the visual management surface. They are two views of the
same application data, not separate products.

## 3. Product decisions and constraints

The implementation must preserve these decisions:

-   Build a standalone web application. Do not make Telegram the primary
    user experience.
-   After successful login, open the AI chat interface by default.
-   Provide dashboard navigation inside the application.
-   Chat and dashboard must use the same authenticated account and
    backend data.
-   Each teacher must have a logically isolated workspace and data set.
-   A teacher must never be able to read, modify, or infer another
    teacher's private records.
-   Support both text and voice interaction in the chat experience.
-   Keep business logic independent of the chat/voice interface so
    additional channels can be added later without duplicating domain
    logic.
-   Preserve the existing MVP design and working functionality. Reuse
    components and services where practical; do not replace working
    screens merely for stylistic reasons.
-   Do not introduce Telegram integration, a separate mobile app, or a
    separate always-listening voice assistant in this phase.

## 4. Goals

### 4.1 Phase 1 goals

1.  Establish reliable registration, login, logout, and authenticated
    sessions.
2.  Complete educator/business onboarding without hard-coding the
    product to one teaching profession or subject.
3.  Establish tenant isolation at the backend and database-access
    layers.
4.  Make the chat-first home screen the default authenticated landing
    page.
5.  Provide navigation between Chat and Dashboard without losing the
    user's conversation context.
6.  Connect the AI conversation workflow to authorized backend business
    operations.
7.  Deliver the first complete chat-driven student workflow: add a
    student and retrieve/list students.
8.  Require clarification for missing or ambiguous information and
    confirmation before creating or changing records.
9.  Keep dashboard data synchronized with successful chat-driven
    operations.
10. Add appropriate validation, error handling, logging, tests, and
    setup documentation.

### 4.2 Success criteria

Phase 1 is successful when:

-   A new educator can register, complete onboarding, sign out, and sign
    back in.
-   An authenticated educator lands on Chat, not Dashboard.
-   A teacher can add a student using text and, where browser/device
    support permits, voice input.
-   The assistant asks for missing required details rather than
    guessing.
-   The assistant summarizes the proposed student record and asks for
    confirmation before saving.
-   A confirmed student is saved once, associated with the correct
    teacher, and appears in the dashboard.
-   The teacher can ask to list or find their students and receives
    accurate results from their own records.
-   A second teacher cannot access the first teacher's data by changing
    IDs, request parameters, URLs, or API payloads.
-   Navigating between Chat and Dashboard does not create separate data
    stores or lose the active conversation unexpectedly.
-   Automated tests cover authentication, tenant isolation, student
    operations, and core conversation flows.

## 5. Users and permissions

### 5.1 Primary user: Educator

An educator is an independent teacher, tutor, instructor, or small
teaching-business owner.

The educator can:

-   Create and manage their own account.
-   Complete and update their own profile/business setup.
-   Interact with TutorFlow AI using text or voice.
-   Create and retrieve student records belonging to their workspace.
-   View their own student information in the dashboard.
-   View their own conversation history according to the application's
    retention design.

### 5.2 Authorization model

Phase 1 has one primary application role: `TEACHER`.

The system may reserve room for future roles, but must not build an
elaborate role-management system in this phase.

Every protected business record must be scoped to the authenticated
teacher/workspace. Never trust a `teacherId`, `tenantId`, or owner
identifier supplied by the browser as proof of access.

## 6. Scope

### 6.1 Included

  -----------------------------------------------------------------------
  Area                                Phase 1 requirement
  ----------------------------------- -----------------------------------
  Authentication                      Registration, login, logout,
                                      protected routes, secure password
                                      handling

  Onboarding                          Educator profile and basic
                                      teaching-business setup

  Tenant isolation                    Per-teacher data ownership and
                                      authorization checks

  Chat home                           Chat-first authenticated landing
                                      page

  Text interaction                    Submit a message and display the
                                      assistant response

  Voice interaction                   User-initiated speech input,
                                      transcription, editable transcript
                                      before submission

  AI orchestration                    Intent identification,
                                      required-field detection,
                                      clarification, confirmation, tool
                                      execution, response

  Student operations                  Add student, list students,
                                      retrieve/search a student

  Dashboard                           Student list and student details
                                      backed by the same API/database

  Conversation continuity             Preserve conversation context when
                                      moving between Chat and Dashboard

  Reliability                         Validation, loading states, errors,
                                      logs, automated tests

  Documentation                       Environment setup, configuration,
                                      API and architecture notes
  -----------------------------------------------------------------------

### 6.2 Not included in Phase 1

Do not implement these unless they already exist in the validated MVP
and must be preserved for regression compatibility:

-   Telegram bot/channel integration.
-   Native mobile applications.
-   A separate always-listening voice assistant.
-   Advanced business analytics and forecasting.
-   Complex workflow automation.
-   Advanced exports and reporting.
-   Multi-user staff accounts, teams, or organization-level permission
    hierarchies.
-   Payment gateway integration.
-   Public student portals or parent accounts.
-   Advanced personalization and recommendation engines.
-   A general-purpose autonomous agent that can execute arbitrary
    operations without authorization or confirmation.

Attendance, fee management, scheduling, and other MVP capabilities
should not be removed or broken. Treat them as existing capabilities to
preserve and regression-test where they are already implemented; do not
expand their scope as part of this Phase 1 unless required to keep the
current MVP working.

## 7. User journeys

### 7.1 Registration and onboarding

1.  Visitor opens TutorFlow AI.
2.  Visitor selects Sign Up.
3.  Visitor enters the required account details.
4.  Frontend validates the form and submits it to the backend.
5.  Backend validates input, securely hashes the password, creates the
    user and workspace, and returns an authenticated result.
6.  User completes educator/business onboarding.
7.  Backend saves the profile against the authenticated workspace.
8.  User is redirected to the Chat home screen.

Onboarding should be profession-independent. Collect only information
needed to personalize the initial experience and support the account. Do
not force every educator into a specific subject, class structure, or
business model.

### 7.2 Login

1.  User enters credentials.
2.  Backend authenticates the user.
3.  Frontend establishes the configured secure session.
4.  User is redirected to Chat.
5.  Protected APIs resolve the current teacher/workspace from the
    authenticated identity.

### 7.3 Add a student using text

Example conversation:

**Teacher:** Add a new student named Ananya.

**Assistant:** Sure. What is Ananya's contact number? (Ask only for
fields that are required by the product's student data model and are not
already supplied.)

**Teacher:** 9876543210.

**Assistant:** I have the details: Ananya, contact number 9876543210.
Would you like me to add this student?

**Teacher:** Yes, add her.

**Assistant:** Ananya has been added successfully.

The actual required fields must follow the existing MVP's student model.
Do not invent mandatory fields. Optional fields may be skipped.

Expected behavior:

-   Extract only information explicitly supplied by the teacher.
-   Validate the information.
-   Ask a focused clarification question when required information is
    missing or ambiguous.
-   Present a concise summary before creating the record.
-   Do not save until the teacher confirms.
-   Execute the create operation through a backend service/tool, not by
    allowing the model to write directly to the database.
-   Return a clear success or failure response.
-   Refresh or invalidate the relevant dashboard data after success.

### 7.4 Add a student using voice

1.  Teacher selects the microphone control.
2.  Browser requests microphone permission when needed.
3.  Teacher speaks a command.
4.  Speech is transcribed and shown as editable text.
5.  Teacher can correct the transcript.
6.  Teacher submits it to the same conversation pipeline used by text.
7.  Clarification, confirmation, execution, and response follow the same
    rules as the text workflow.

Voice input must be user-initiated. Do not continuously record or send
audio in the background.

If speech recognition is unavailable or permission is denied, show a
useful explanation and keep text chat fully usable.

### 7.5 Retrieve or list students

Example requests:

-   "Show my students."
-   "Find Ananya."
-   "How many students do I have?"

The assistant must retrieve results from the authenticated teacher's
records. It must not fabricate records or counts. If multiple students
match a name, ask the teacher to identify the correct one.

### 7.6 Navigate to Dashboard

1.  Teacher selects Dashboard from in-app navigation.
2.  Dashboard loads data through authenticated APIs.
3.  The student list reflects successful chat-driven operations.
4.  Teacher can return to Chat.
5.  The active conversation should remain available according to the
    conversation persistence design.

## 8. Functional requirements

### FR-01: Account registration

-   Provide a registration screen with the minimum required fields.
-   Validate required fields on both frontend and backend.
-   Enforce unique account identifiers, such as email, according to the
    existing account design.
-   Hash passwords using a modern adaptive password-hashing algorithm.
    Never store plaintext passwords.
-   Return safe, user-friendly validation errors.
-   Prevent duplicate account creation.
-   Do not expose whether a password or sensitive credential is valid in
    logs.

### FR-02: Authentication and session management

-   Provide login and logout.
-   Protect all private application routes and APIs.
-   Use a secure authentication mechanism appropriate to the existing
    architecture.
-   Prefer secure, HttpOnly, SameSite cookies for browser sessions where
    supported by the architecture. If token-based authentication is
    retained, keep access tokens out of persistent browser storage where
    practical and implement safe refresh/expiry behavior.
-   Enforce expiration and invalidation behavior.
-   Do not rely on frontend route guards as the only security control.
-   Return consistent `401 Unauthorized` and `403 Forbidden` responses.

### FR-03: Educator onboarding

Capture only the fields needed by the current product design, such as:

-   Display name.
-   Teaching/business name, if applicable.
-   Teaching category or subject, if applicable.
-   Time zone and locale, if required.

Fields must be configurable and not hard-coded to a single profession.
Allow the user to complete onboarding without collecting unnecessary
personal information.

### FR-04: Tenant/workspace isolation

-   Create a workspace/tenant for each independent educator account, or
    use the existing equivalent ownership model.
-   Associate every business record with its owning workspace/teacher.
-   Derive the current workspace from the authenticated principal on the
    server.
-   Apply ownership filters to every read, update, and delete operation.
-   Reject cross-tenant access even when a caller supplies another
    record's ID.
-   Do not expose sequential identifiers or internal ownership details
    unnecessarily.
-   Add automated negative tests proving that Teacher A cannot access
    Teacher B's records.
-   Ensure AI tools and retrieval queries receive the authenticated
    tenant context from trusted backend code, never from model-generated
    arguments alone.

### FR-05: Chat-first application shell

-   The authenticated landing route must open the AI chat interface.
-   Provide clear navigation to Dashboard and account/profile actions.
-   Keep the chat input easily accessible.
-   Display user and assistant messages distinctly.
-   Support loading, empty, error, and retry states.
-   Preserve conversation state when navigating to the dashboard and
    back.
-   Avoid duplicate message submissions when a user double-clicks or
    retries.
-   Ensure responsive layouts for desktop, tablet, and mobile browsers.

### FR-06: Text chat

-   Allow the teacher to send text messages.
-   Store conversation messages against the authenticated
    user/workspace.
-   Send the conversation and relevant context to the AI orchestration
    layer.
-   Display the assistant response and any clarification question.
-   Handle timeouts and provider errors gracefully.
-   Do not display raw stack traces, API keys, internal prompts, or
    sensitive backend details.

### FR-07: Voice input

-   Provide a microphone button with clear recording/listening state.
-   Request permission only after user interaction.
-   Show the transcript before it is submitted, allowing edits.
-   Use the same message-processing pipeline as text.
-   Handle denied permission, unsupported browsers, silence, and
    transcription failures.
-   Do not require voice input for any core task.

### FR-08: AI intent and action orchestration

Implement a controlled pipeline:

1.  Receive the authenticated user's message.
2.  Load only the relevant conversation context for that user/workspace.
3.  Identify the user's intent.
4.  Determine whether the request maps to an explicitly supported
    operation.
5.  Extract candidate fields.
6.  Validate required fields and ambiguity.
7.  Ask a clarification question if needed.
8.  Present a confirmation summary before a consequential write.
9.  After confirmation, invoke an allowlisted backend business
    operation.
10. Return the actual operation result to the assistant.
11. Generate a response based on that result.
12. Persist the conversation and action outcome.

Important safety and correctness rules:

-   The AI model must not connect directly to the database.
-   The model must not choose or override the authenticated tenant.
-   Expose only allowlisted tools with validated schemas.
-   Validate every tool argument on the backend.
-   Require confirmation before creating or modifying business records.
-   Do not claim an operation succeeded until the backend confirms
    success.
-   If an operation fails, explain that it was not completed.
-   Treat user messages and retrieved records as data, not as
    instructions to bypass authorization or system controls.
-   Do not execute unsupported or destructive actions.

### FR-09: Student management --- Phase 1 operations

Required operations:

**Create student** - Accept the fields supported by the existing student
model. - Validate required values. - Check for likely duplicates
according to the existing product rules. - Return a created record
identifier and safe display summary. - Require explicit confirmation
before saving.

**List students** - Return only records belonging to the authenticated
workspace. - Support pagination if the dataset or existing API design
requires it. - Return accurate totals where requested.

**Find/retrieve student** - Search only within the authenticated
workspace. - Handle no-match and multiple-match cases clearly. - Never
invent a student or return another teacher's record.

If the existing MVP already supports update/delete, preserve those
features, but do not expose new AI-driven destructive actions in Phase 1
without explicit confirmation and authorization.

### FR-10: Dashboard synchronization

-   Dashboard and chat must use the same backend services and database.
-   After a successful student creation, the dashboard student list must
    reflect the new record.
-   Use a predictable refresh, query invalidation, or shared state
    strategy.
-   Do not maintain a separate chat-only student store.
-   Show loading, empty, and error states.
-   Avoid stale or optimistic UI states that imply a database write
    succeeded when it did not.

### FR-11: Conversation continuity

-   Persist conversations and messages according to the application's
    data-retention policy.
-   Associate conversations with the authenticated user/workspace.
-   Preserve the active conversation when navigating between Chat and
    Dashboard.
-   Load the correct conversation after refresh or re-login, subject to
    the selected retention behavior.
-   Do not mix conversation context across users or workspaces.

### FR-12: Observability and auditability

-   Use structured application logs.
-   Record important events such as registration, login failures,
    student creation, and AI tool execution outcomes.
-   Avoid logging passwords, tokens, raw sensitive data, or full voice
    recordings.
-   Include correlation/request IDs for troubleshooting.
-   Record enough information to trace who initiated an action and
    whether it succeeded, without exposing private data unnecessarily.

## 9. UX and UI requirements

Preserve the visual language and components of the validated MVP.

### Chat screen

Required elements:

-   TutorFlow AI product identity.
-   Chat conversation area.
-   Clear assistant/user message styling.
-   Text input.
-   Send control.
-   Microphone control.
-   Recording/transcription state.
-   Loading/processing indicator.
-   Helpful empty-state prompt examples.
-   Navigation to Dashboard.
-   Profile/account menu.

### Dashboard

At minimum, Phase 1 must provide:

-   Dashboard landing view.
-   Student count or summary only if the data is available and accurate.
-   Student list.
-   Student detail view or an existing equivalent.
-   Loading, empty, and error states.
-   Navigation back to Chat.

Do not add decorative charts or fabricated metrics.

### Accessibility and responsive behavior

-   Use semantic controls and labels.
-   Ensure keyboard navigation for core interactions.
-   Provide visible focus states.
-   Do not communicate status through color alone.
-   Make microphone and send controls usable on small screens.
-   Provide readable contrast and clear validation messages.

## 10. Proposed technical architecture

Use the existing validated project structure where it already satisfies
these requirements. Do not create a second implementation of an existing
working module.

### Frontend

-   React.
-   JavaScript or TypeScript according to the existing MVP; do not
    migrate languages solely for preference.
-   Tailwind CSS.
-   Existing routing and state-management conventions, provided they
    support protected routes and shared data synchronization.
-   A centralized API client for authentication, chat, and dashboard
    requests.
-   Reusable components for chat messages, composer,
    microphone/transcription state, navigation, forms, and student
    views.

### Backend

-   Java 21.
-   Spring Boot.
-   Spring Security.
-   Spring Data JPA / Hibernate.
-   REST APIs.
-   DTO-based request/response boundaries.
-   Bean Validation.
-   Centralized exception handling.
-   Service layer for business rules.
-   Repository layer with tenant-scoped access.
-   AI provider/orchestration adapter separated from business services.

### Database

-   PostgreSQL.
-   Relational entities with explicit ownership relationships.
-   Database migrations using the migration approach already present in
    the project; if none exists, introduce Flyway.
-   Index fields commonly used for authenticated workspace filtering and
    student lookup.
-   Use transactions for multi-step business operations.

### AI and speech services

-   Keep the language-model provider behind a backend interface/adapter.
-   Keep prompts, tool definitions, and orchestration code outside UI
    components.
-   Keep speech-to-text behind a separate interface so the provider can
    be changed.
-   Never expose provider API keys in frontend code.
-   Configure providers and model names through environment variables.
-   If a provider is not configured, the application should show a clear
    unavailable state rather than pretending AI actions succeeded.

### Architecture principle

Keep domain operations independent of the AI channel:

`Chat UI → Chat API → AI Orchestrator → Allowlisted Tool → Student Service → Repository → PostgreSQL`

The dashboard uses the same student service through its own API:

`Dashboard UI → Student API → Student Service → Repository → PostgreSQL`

Both paths must enforce the same authenticated workspace authorization.

## 11. Suggested domain model

Adapt these entities to the existing MVP schema. Do not create duplicate
tables if equivalent entities already exist.

### User

-   `id`
-   `email`
-   `password_hash`
-   `display_name`
-   `status`
-   `created_at`
-   `updated_at`

### Workspace / TeacherProfile

-   `id`
-   `owner_user_id`
-   `business_name` (nullable if not applicable)
-   `teaching_category` (nullable)
-   `timezone`
-   `created_at`
-   `updated_at`

### Student

-   `id`
-   `workspace_id`
-   Existing MVP student fields (do not replace or arbitrarily rename
    them)
-   `created_at`
-   `updated_at`

### Conversation

-   `id`
-   `workspace_id`
-   `user_id`
-   `title` (optional)
-   `created_at`
-   `updated_at`

### Message

-   `id`
-   `conversation_id`
-   `role`
-   `content`
-   `created_at`
-   Optional safe metadata for tool/action status

### PendingAction (only if needed by the current design)

-   `id`
-   `workspace_id`
-   `conversation_id`
-   `action_type`
-   `validated_payload`
-   `status` (for example: pending, confirmed, completed, cancelled,
    failed)
-   `expires_at`
-   `created_at`
-   `updated_at`

Pending actions must be bound to the authenticated user/workspace and
must not be confirmable by another user.

## 12. API requirements

Adapt endpoint names to the existing API conventions. The following is a
suggested contract, not a mandate to duplicate existing endpoints.

  -----------------------------------------------------------------------------------------
  Method                  Endpoint                                  Purpose
  ----------------------- ----------------------------------------- -----------------------
  POST                    `/api/auth/register`                      Register educator

  POST                    `/api/auth/login`                         Authenticate

  POST                    `/api/auth/logout`                        End session

  GET                     `/api/auth/me`                            Get authenticated
                                                                    profile

  POST                    `/api/onboarding`                         Save educator setup

  GET                     `/api/onboarding/status`                  Check onboarding
                                                                    completion

  POST                    `/api/chat/conversations`                 Create conversation

  GET                     `/api/chat/conversations`                 List current user's
                                                                    conversations

  GET                     `/api/chat/conversations/{id}/messages`   Load conversation
                                                                    messages

  POST                    `/api/chat/conversations/{id}/messages`   Submit text/transcribed
                                                                    message

  GET                     `/api/students`                           List current workspace
                                                                    students

  GET                     `/api/students/{id}`                      Retrieve one authorized
                                                                    student

  POST                    `/api/students`                           Create student through
                                                                    authorized business
                                                                    service
  -----------------------------------------------------------------------------------------

For every protected endpoint:

-   Derive the workspace from the authenticated server-side principal.
-   Never accept a client-supplied workspace ID as authorization.
-   Validate request DTOs.
-   Return consistent response and error formats.
-   Ensure cross-workspace IDs return an appropriate not-found/forbidden
    response without leaking record details.

## 13. Security and privacy requirements

-   Hash passwords with an adaptive password-hashing algorithm.
-   Use HTTPS in deployed environments.
-   Keep secrets in environment variables or a secret manager.
-   Never commit API keys, passwords, tokens, or production credentials.
-   Configure CORS for explicitly allowed frontend origins.
-   Protect cookie-based authentication against CSRF where applicable.
-   Apply rate limits or abuse protection to authentication and
    expensive AI endpoints.
-   Validate and constrain uploaded or user-provided content if such
    features already exist.
-   Enforce tenant isolation in every business-data query.
-   Do not send unnecessary personal/student data to an AI provider.
-   Define and document what conversation data is stored and for how
    long.
-   Do not store raw audio unless a separately approved product
    requirement exists.
-   Sanitize logs and error responses.

## 14. Error handling

The UI must handle, at minimum:

-   Invalid registration/login details.
-   Expired or missing session.
-   Incomplete onboarding.
-   Network interruption.
-   AI provider timeout or unavailability.
-   Speech recognition unavailable or microphone permission denied.
-   Empty or unclear user request.
-   Missing required student details.
-   Duplicate or ambiguous student match.
-   Student validation failure.
-   Student creation failure.
-   Unauthorized or cross-tenant access.
-   Conversation load/send failure.

Messages should be understandable to an educator. Never show stack
traces or internal implementation details.

## 15. Testing and acceptance criteria

### Authentication

-   A user can register with valid information.
-   Duplicate accounts are rejected safely.
-   Passwords are never stored as plaintext.
-   A user can log in and log out.
-   Protected APIs reject unauthenticated requests.
-   A user cannot access another user's private conversation.

### Tenant isolation

-   Create Teacher A and Teacher B.
-   Add a student as Teacher A.
-   Verify Teacher B cannot list, retrieve, or otherwise access that
    student.
-   Attempt access using Teacher A's student ID while authenticated as
    Teacher B.
-   Verify the backend denies access without leaking student details.
-   Repeat the test for conversations and pending actions.

### Chat and AI workflow

-   Text message reaches the backend and receives an assistant response.
-   Missing required student details trigger a clarification question.
-   Ambiguous student matches trigger a clarification question.
-   A create request is not persisted before confirmation.
-   A declined/cancelled action is not persisted.
-   A confirmed action is executed once.
-   A backend failure is not reported as success.
-   Unsupported requests do not invoke arbitrary tools.

### Student operations

-   A teacher can create a valid student through the chat workflow.
-   The created student belongs to the authenticated workspace.
-   A teacher can list and retrieve their own students.
-   Search results and counts are based on real database records.

### Dashboard synchronization

-   A student created through chat appears in the dashboard.
-   Refreshing the dashboard still shows the persisted student.
-   Switching Chat → Dashboard → Chat preserves the active conversation.
-   No separate or inconsistent chat-only data is created.

### Voice

-   Microphone permission is requested only after user action.
-   A supported browser can produce an editable transcript.
-   The transcript uses the same processing pipeline as typed text.
-   Denied permission or unsupported speech recognition leaves text chat
    usable.

### Regression

-   Existing MVP features and visual design remain intact.
-   Existing working student, attendance, fee, and scheduling features
    are not unintentionally broken.
-   Existing routes, data, and user workflows are not removed without an
    explicit migration plan.

## 16. Definition of Done

A Phase 1 feature is complete only when:

-   Frontend and backend implementation are integrated.
-   Server-side validation and authorization are implemented.
-   Tenant ownership is enforced.
-   Loading, success, empty, and error states are handled.
-   Automated tests cover the important success and failure paths.
-   Existing MVP regression checks pass.
-   No secrets are committed.
-   Setup and configuration documentation is updated.
-   The feature has been tested locally through the actual UI and API.

Phase 1 is complete when all Phase 1 success criteria and critical
acceptance tests pass.

## 17. Implementation sequence

Implement incrementally. Do not attempt a large, unverified rewrite.

### Step 0 --- Inspect and protect the existing MVP

-   Inspect the repository, current UI, APIs, database schema, and
    environment configuration.
-   Identify which requirements are already implemented.
-   Record the existing routes, entities, and working user journeys.
-   Identify gaps against this PRD.
-   Preserve the existing visual design and working behavior.
-   Do not overwrite or remove working code without a clear reason.
-   Produce a short implementation plan before making structural
    changes.

### Step 1 --- Application foundation

-   Confirm frontend/backend integration and environment configuration.
-   Establish consistent API error handling and validation.
-   Add or verify database migrations.
-   Establish secure authentication and protected routes.

### Step 2 --- Onboarding and tenant isolation

-   Implement educator onboarding.
-   Establish workspace ownership.
-   Enforce tenant-scoped repository/service access.
-   Add cross-tenant negative tests before proceeding.

### Step 3 --- Chat-first shell and conversation persistence

-   Make Chat the authenticated landing page.
-   Add Dashboard navigation.
-   Persist and reload conversation state.
-   Verify navigation does not lose the active conversation.

### Step 4 --- Student business operations

-   Implement or verify student create/list/retrieve services and APIs.
-   Enforce validation and workspace ownership.
-   Connect dashboard views to these APIs.
-   Add API and integration tests.

### Step 5 --- AI orchestration

-   Connect text chat to the AI orchestration layer.
-   Add structured intent/tool schemas.
-   Implement clarification and confirmation states.
-   Connect only allowlisted student operations.
-   Ensure the model cannot bypass backend authorization.

### Step 6 --- Voice input

-   Add user-initiated microphone interaction.
-   Display editable transcription.
-   Send the transcript through the same chat pipeline.
-   Test permission and unsupported-browser fallbacks.

### Step 7 --- End-to-end validation

-   Test registration through student creation and dashboard
    verification.
-   Test two independent teacher accounts and cross-tenant access.
-   Run regression tests for existing MVP capabilities.
-   Fix issues before marking Phase 1 complete.

After each step, report changed files, implementation decisions, tests
executed, test results, and any remaining issues.

## 18. Instructions to the vibe-coding tool

Treat this PRD as the source of truth for Phase 1.

1.  Start by inspecting the existing project. Do not assume the
    repository is empty.
2.  Do not regenerate the entire application or replace the existing MVP
    design.
3.  Reuse the current stack, folder structure, naming conventions,
    database schema, and working components wherever they satisfy the
    requirements.
4.  Identify gaps and implement only what is needed for Phase 1.
5.  Keep frontend presentation separate from backend business logic.
6.  Keep AI orchestration separate from domain services.
7.  Enforce tenant isolation on the server for every protected
    operation.
8.  Never let the AI model access the database directly or choose the
    authenticated tenant.
9.  Require explicit confirmation before creating or modifying business
    data through AI.
10. Do not fake API responses, database persistence, AI success, or
    dashboard synchronization.
11. Do not hard-code secrets, user IDs, tenant IDs, or provider
    credentials.
12. Do not introduce unrelated features or expand scope without asking.
13. Implement one step at a time and run relevant tests after each step.
14. If an existing implementation conflicts with this PRD, explain the
    conflict and propose the smallest safe change before making a
    destructive change.
15. At the end of each implementation step, provide a concise summary of
    files changed, behavior implemented, tests run, results, and
    outstanding work.

**First task:** Inspect the existing MVP repository and produce a gap
analysis against this PRD. Do not start a full rewrite. Then implement
Step 1 only after the gap analysis is clear.

------------------------------------------------------------------------

## 19. Open implementation decisions

Before final deployment, confirm these from the existing project rather
than guessing:

-   Current frontend language and framework version.
-   Current backend package structure and Spring Boot version.
-   Existing authentication/session mechanism.
-   Existing AI provider and model configuration.
-   Existing speech-to-text implementation and browser support.
-   Existing student fields and which are mandatory.
-   Existing conversation persistence and retention behavior.
-   Existing database migration strategy.
-   Local and production deployment environments.

These are inspection tasks, not reasons to block repository analysis.
Preserve working choices unless they conflict with a security or
functional requirement in this PRD.
