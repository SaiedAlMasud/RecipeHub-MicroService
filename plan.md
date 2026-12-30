# RecipeHub — Project Development Plan

**Document Type:** Master Project Plan  
**Project Name:** RecipeHub  
**Status:** Initial Planning  
**Architecture:** Microservices  
**Development Approach:** Phase-by-Phase Implementation  
**AI Development Tool:** OpenCode

---

# 1. Project Overview

## 1.1 Introduction

RecipeHub is a web-based recipe management and sharing platform where users can discover, create, manage, and share recipes.

The platform will provide an organized environment for food enthusiasts to explore recipes, share cooking experiences, interact with other users, and manage their personal cooking collections.

The application will be developed from scratch using a modern frontend and backend architecture.

The project will follow a microservices architecture to maintain separation of responsibilities, independent service development, and future scalability.

## 1.2 Main Objectives

- Build a modern, responsive, and user-friendly recipe platform.
- Allow users to create, manage, discover, and share recipes.
- Provide secure authentication and authorization.
- Organize backend functionality into well-defined microservices.
- Use PostgreSQL for persistent data storage.
- Maintain clean, maintainable, testable, and well-documented code.
- Follow the provided frontend design references accurately.
- Prepare the application for future Dockerization and CI/CD integration.
- Build the system with production-quality engineering practices.

## 1.3 Development Principles

The project must follow these principles:

1. Understand requirements before implementation.
2. Follow the approved architecture.
3. Implement features incrementally.
4. Keep frontend and backend responsibilities separate.
5. Maintain clear service boundaries.
6. Prioritize security and data integrity.
7. Write testable and maintainable code.
8. Document important technical decisions.
9. Avoid unnecessary complexity.
10. Never sacrifice correctness for implementation speed.

---

# 2. Technology Stack

The following technologies are the approved initial technology choices.

## 2.1 Frontend

- React
- TypeScript
- Vite
- React Router
- Tailwind CSS
- Axios or native Fetch API for HTTP communication
- React Hook Form for form management, where appropriate
- Zod for frontend schema validation, where appropriate

Additional libraries must only be introduced when there is a clear requirement.

## 2.2 Backend

- Java 21 or an approved newer LTS version
- Spring Boot
- Spring Web
- Spring Security
- Spring Data JPA
- Hibernate
- Bean Validation
- Spring Boot Actuator
- Maven
- Flyway

Use compatible, stable versions of Spring Boot and its dependencies. Verify compatibility before introducing or upgrading dependencies.

## 2.3 Database

- PostgreSQL
- Flyway for database schema migrations
- JPA/Hibernate for ORM
- SQL for complex queries when appropriate

PostgreSQL is the only approved application database.

Do not introduce MongoDB, MySQL, SQLite, or another database without explicit approval.

## 2.4 API Documentation

- OpenAPI
- Swagger UI

API contracts should be documented and kept consistent with the actual implementation.

## 2.5 Version Control

- Git
- GitHub

Use meaningful commits and maintain a clean repository history.

## 2.6 Future Infrastructure

These technologies will be introduced in later phases:

- Docker
- Docker Compose
- GitHub Actions
- CI/CD pipeline
- Deployment infrastructure

Do not begin deployment implementation during the initial development phases.

---

# 3. System Architecture

## 3.1 Architecture Style

RecipeHub will follow a microservices architecture.

The backend must be divided into independent services based on business responsibilities.

Each service should have:

- A clearly defined responsibility.
- Its own application logic.
- Its own data ownership.
- Clearly defined API contracts.
- Independent test coverage.
- Proper error handling.
- Appropriate security controls.

Avoid creating unnecessary microservices for functionality that belongs together.

## 3.2 Initial Architecture Components

The following components are proposed:

1. API Gateway
2. Authentication and User Service
3. Recipe Service
4. Interaction Service
5. Notification Service
6. Reporting and Moderation Service
7. Payment and Subscription Service, if premium functionality is confirmed.

These are proposed service boundaries, not permission to implement every service immediately.

Before implementation, analyze the actual requirements and finalize the responsibilities of each service.

## 3.3 API Gateway

The API Gateway will act as the central entry point for frontend requests.

Responsibilities:

- Route requests to appropriate backend services.
- Apply appropriate authentication checks.
- Handle cross-origin configuration where necessary.
- Apply request-level policies.
- Provide a consistent external API interface.
- Avoid exposing unnecessary internal service details.

Do not place business logic inside the API Gateway.

## 3.4 Service Communication

Use synchronous REST communication when an immediate response is required.

Asynchronous communication may be introduced when there is a genuine business requirement, such as notifications or background processing.

Do not introduce Kafka, RabbitMQ, or another message broker without documenting the requirement and receiving approval.

## 3.5 Database Ownership

Each microservice must own its data.

Rules:

- A service must not directly modify another service's database tables.
- Cross-service data access must happen through approved APIs or messaging contracts.
- Avoid tightly coupled database relationships between services.
- Use database migrations for schema changes.
- Maintain data consistency within each service.
- Document any cross-service consistency requirements.

Separate databases or PostgreSQL schemas may be selected based on the finalized service architecture.

The chosen approach must be documented before implementation.

---

# 4. User Roles and Permissions

The following roles are proposed:

## 4.1 Guest User

A guest user can:

- Visit the website.
- Browse publicly available recipes.
- Search recipes.
- View public recipe details.
- Register for an account.
- Log in.

Guests must not access protected user functionality.

## 4.2 Registered User

A registered user can:

- Manage their profile.
- Create recipes.
- Edit their own recipes.
- Delete their own recipes.
- Browse recipes.
- Search and filter recipes.
- Add recipes to favorites.
- Like recipes.
- Interact with other users through approved features.
- Report inappropriate content.

Users must not modify resources owned by other users unless explicitly authorized.

## 4.3 Premium User

Premium functionality is subject to final product requirements.

Potential features:

- Access to premium recipes.
- Additional recipe management capabilities.
- Advanced filtering.
- Additional personalization features.

Do not implement payment or subscription functionality until the premium requirements and business rules are finalized.

## 4.4 Admin

An administrator may:

- Manage users.
- Review reported content.
- Moderate recipes.
- Manage categories.
- Manage platform-level configurations.
- View administrative reports.
- Perform authorized administrative actions.

Administrative functionality must be protected by server-side authorization.

Hiding frontend buttons is not sufficient security.

---

# 5. Functional Requirements

The following features define the initial product scope.

Detailed business rules, validation rules, permissions, and acceptance criteria must be documented before implementing each feature.

## 5.1 Authentication and Account Management

- User registration.
- User login.
- User logout.
- Password hashing.
- Authentication and authorization.
- User profile management.
- Password change.
- Account management.
- Appropriate authentication error handling.

Additional features such as password reset, email verification, and social login must be evaluated before implementation.

## 5.2 Recipe Management

Users should be able to:

- Create recipes.
- View recipe details.
- Edit their own recipes.
- Delete their own recipes.
- Upload recipe images.
- Add recipe descriptions.
- Specify ingredients.
- Specify cooking instructions.
- Specify preparation time.
- Specify cooking time.
- Specify servings.
- Categorize recipes.
- Set recipe visibility where required.

Recipe ownership and permissions must always be validated on the backend.

## 5.3 Recipe Discovery

Users should be able to:

- Browse recipes.
- Search by recipe name.
- Filter by category.
- Filter by ingredients.
- Filter by preparation or cooking time.
- Sort recipes.
- View recipe details.

Search and filtering must be implemented efficiently.

Avoid loading the entire recipe collection into the frontend.

Use backend pagination, sorting, and filtering.

## 5.4 Favorites

Users should be able to:

- Add recipes to favorites.
- Remove recipes from favorites.
- View their favorite recipes.

Prevent duplicate favorite records for the same user and recipe.

## 5.5 Likes and Interactions

Users may be able to:

- Like recipes.
- Remove likes.
- View recipe engagement information.
- Add comments and ratings, if included in the finalized requirements.

Define interaction ownership, validation, and duplicate prevention rules.

## 5.6 Reporting and Moderation

Users should be able to report inappropriate recipes or content.

Administrators should be able to:

- View reports.
- Review reported content.
- Update report status.
- Take appropriate moderation actions.

Define report categories, statuses, and moderation permissions before implementation.

## 5.7 Notifications

Potential notifications include:

- Account-related notifications.
- Recipe interaction notifications.
- Moderation updates.
- Subscription-related notifications.

Notification channels and delivery requirements must be finalized before implementation.

## 5.8 Payment and Subscription

Payment and subscription functionality is conditional on the final product requirements.

If approved, define:

- Subscription plans.
- Pricing.
- Payment provider.
- Payment lifecycle.
- Payment verification.
- Subscription activation and expiration.
- Refund and cancellation rules.
- Webhook verification.
- Payment failure handling.

Never trust payment status supplied directly by the frontend.

All payment state transitions must be validated by the backend.

---

# 6. Authentication and Security

## 6.1 Authentication Technology

Use Spring Security for authentication and authorization.

Do not introduce Better Auth, Firebase Authentication, Auth0, or another external authentication platform without explicit approval.

## 6.2 Authentication Strategy

Before implementation, finalize:

- Session-based or JWT-based authentication.
- Access token lifetime, if JWT is selected.
- Refresh token strategy, if applicable.
- Token storage and transport.
- Logout and token invalidation behavior.
- Cross-service authentication and authorization.
- Password reset and email verification requirements.

Do not assume that JWT is automatically the correct choice merely because the project uses microservices.

Select the authentication approach based on the security requirements and document the decision.

## 6.3 Password Security

- Never store plain-text passwords.
- Use Spring Security's supported secure password hashing mechanisms.
- Validate password requirements on the backend.
- Never expose passwords or password hashes through APIs.
- Avoid logging sensitive authentication information.

## 6.4 Authorization

Use role-based access control where appropriate.

Authorization must be enforced on the backend.

The system must verify resource ownership before allowing users to modify or delete resources.

## 6.5 API Security

- Validate all incoming requests.
- Protect sensitive endpoints.
- Configure CORS deliberately.
- Apply appropriate CSRF protection based on the selected authentication mechanism.
- Prevent unauthorized access to internal service endpoints.
- Avoid exposing sensitive internal information in error responses.
- Apply rate limiting where appropriate.
- Protect against common web vulnerabilities.

## 6.6 Secret Management

- Never commit passwords, API keys, tokens, or private credentials.
- Use environment variables or an approved secret-management solution.
- Provide `.env.example` files containing placeholders only.
- Never place actual secrets in documentation or source code.

---

# 7. Frontend Development Requirements

## 7.1 General Requirements

The frontend must use React and TypeScript.

The frontend must:

- Be responsive.
- Be component-based.
- Use reusable components.
- Follow a consistent design system.
- Communicate with backend services through documented APIs.
- Handle loading, success, empty, and error states.
- Provide appropriate user feedback.
- Avoid unnecessary complexity.

## 7.2 Frontend Architecture

Use a feature-oriented folder structure.

Organize code by responsibility, such as:

- Components.
- Pages.
- Features.
- Hooks.
- Services/API clients.
- Types.
- Utilities.
- Routes.
- State management.

Avoid placing the entire application inside a single component or creating excessively large files.

## 7.3 API Integration

- Keep API communication separate from UI components where practical.
- Use a centralized API client where appropriate.
- Handle authentication consistently.
- Handle API errors consistently.
- Use TypeScript types for request and response contracts.
- Avoid hardcoded API URLs throughout the application.
- Use environment-based configuration.

## 7.4 Form Handling

Forms must include:

- Proper validation.
- Meaningful error messages.
- Loading states.
- Submission feedback.
- Appropriate disabled states.
- Backend validation compatibility.

Frontend validation must never replace backend validation.

## 7.5 State Management

Choose the simplest state management approach that meets actual requirements.

Do not introduce Redux or another complex state management library without a clear need.

---

# 8. Frontend Design Implementation

## 8.1 Design Source of Truth

The primary frontend design reference is:

`design/RecipeHub redesign.html`

This HTML file is the authoritative visual reference for the RecipeHub frontend redesign.

Before implementing any frontend page or component:

1. Inspect the complete HTML file.
2. Analyze its layout, styling, colors, typography, spacing, and components.
3. Identify all pages, sections, and interactive elements represented in the design.
4. Identify reusable UI components.
5. Understand the responsive behavior, where specified.
6. Prepare a design implementation breakdown before writing frontend code.

Implementation rules:

- Reproduce the provided design as closely as possible using React and TypeScript.
- Use the HTML file as a visual reference, not as permission to copy its entire implementation directly into the React application.
- Convert appropriate UI elements into reusable React components.
- Preserve the design's visual identity.
- Do not independently redesign existing sections.
- Do not remove design elements without approval.
- If a design detail is ambiguous, document the assumption or request clarification.

During Phase 0, inspect the HTML file and prepare a page/component breakdown. Do not begin implementation until the design analysis has been reviewed and approved.

## 8.2 Design Implementation Rules

- Follow the supplied design as closely as practical.
- Preserve the intended layout.
- Maintain consistent spacing.
- Follow the provided colors and typography.
- Reuse design components where appropriate.
- Maintain visual consistency across pages.
- Implement responsive behavior.
- Use supplied images and assets when available.
- Avoid unnecessary visual changes.

## 8.3 Missing Design Information

If a page or component has no design reference:

1. Check whether an existing component establishes the design pattern.
2. Reuse the established design system.
3. Avoid introducing an unrelated visual style.
4. Document significant assumptions.
5. Ask for clarification when the missing information affects important design decisions.

## 8.4 Design Validation

After implementing a page:

- Compare the implementation with its reference.
- Check desktop responsiveness.
- Check mobile responsiveness.
- Check spacing and alignment.
- Check typography and colors.
- Check interactive states.
- Correct noticeable visual differences.

---

# 9. Database Design and Management

## 9.1 Database Technology

PostgreSQL is the only approved application database.

Use Spring Data JPA and Hibernate where appropriate.

Use Flyway to manage database schema changes.

## 9.2 Database Design Principles

- Use meaningful table and column names.
- Define primary keys.
- Define appropriate foreign keys within service-owned data.
- Add unique constraints where required.
- Add not-null constraints where appropriate.
- Use suitable data types.
- Add indexes based on query requirements.
- Avoid unnecessary duplicated data.
- Maintain data integrity.

## 9.3 Database Ownership

Every microservice must have clearly defined data ownership.

A service must not directly modify another service's data.

If cross-service information is needed, use an approved API or messaging mechanism.

## 9.4 Database Migrations

- Every schema change must have a migration.
- Do not rely on Hibernate automatic schema updates in production-oriented configurations.
- Never silently modify existing migration files that have already been applied.
- Test migrations.
- Document destructive database changes.
- Do not drop or overwrite data without explicit authorization.

## 9.5 Development Data

Use synthetic or anonymized development data.

Never use real user credentials or production secrets in test fixtures.

---

# 10. API Design Standards

All backend APIs must follow consistent conventions.

## 10.1 REST API Standards

- Use meaningful resource-based URLs.
- Use appropriate HTTP methods.
- Use appropriate HTTP status codes.
- Maintain consistent request and response structures.
- Use pagination for collection endpoints.
- Support filtering and sorting where required.
- Validate request payloads.
- Document endpoints using OpenAPI.

## 10.2 Error Handling

Use a consistent error response structure.

Error responses should provide:

- HTTP status.
- Error code.
- Human-readable message.
- Relevant validation details.
- Request correlation identifier where appropriate.

Do not expose stack traces, internal class names, SQL queries, credentials, or sensitive information to clients.

## 10.3 API Versioning

Choose and document an API versioning strategy before exposing the APIs as stable contracts.

Avoid unnecessary breaking changes.

---

# 11. Testing Strategy

Testing is mandatory throughout development.

## 11.1 Backend Testing

Use appropriate testing tools from the Spring Boot ecosystem.

Include:

- Unit tests.
- Service-layer tests.
- Repository tests.
- Controller/API tests.
- Integration tests.
- Security tests.
- Validation tests.
- Database migration tests.

## 11.2 Frontend Testing

Include:

- Component tests.
- Form validation tests.
- Routing tests.
- API integration tests.
- Important user workflow tests.

## 11.3 Microservices Testing

Test:

- Service-to-service communication.
- Authentication propagation.
- Authorization enforcement.
- Error handling.
- Service failure scenarios.
- Data consistency requirements.

## 11.4 Testing Rules

- Do not claim a test passed without actually executing it.
- Fix relevant failing tests before marking a feature complete.
- Do not remove tests merely to make a build pass.
- Do not weaken assertions to hide implementation defects.
- Document tests that cannot be executed and explain why.

---

# 12. Code Quality and Development Standards

## 12.1 General Standards

- Follow clean code principles.
- Use meaningful variable and method names.
- Keep methods focused.
- Avoid unnecessary duplication.
- Avoid excessively large classes and components.
- Separate business logic from presentation logic.
- Handle exceptions properly.
- Avoid unnecessary dependencies.
- Follow established framework conventions.

## 12.2 Backend Standards

- Follow standard Spring Boot project organization.
- Separate controllers, services, repositories, entities, DTOs, and configuration.
- Do not expose JPA entities directly as public API responses.
- Use DTOs for API requests and responses.
- Use appropriate transaction boundaries.
- Keep business rules inside the appropriate service layer.
- Avoid business logic inside controllers.

## 12.3 Frontend Standards

- Use TypeScript properly.
- Avoid unnecessary use of `any`.
- Use reusable components where appropriate.
- Keep API logic separate from presentation logic.
- Avoid unnecessary prop drilling.
- Use consistent naming conventions.
- Handle asynchronous operations correctly.

## 12.4 Logging

- Use structured and meaningful application logs.
- Do not log passwords, tokens, or sensitive personal information.
- Include useful context for debugging.
- Avoid excessive logging.

## 12.5 Documentation

Document:

- Important architectural decisions.
- Service responsibilities.
- API contracts.
- Database schemas.
- Environment configuration.
- Important business rules.
- Setup and testing instructions.

---

# 13. Docker and CI/CD

This section defines future requirements only.

Dockerization and CI/CD implementation must happen in a later approved phase.

## 13.1 Docker

Future Docker requirements:

- Containerize frontend and backend services.
- Define appropriate Dockerfiles.
- Use Docker Compose for local multi-service development where appropriate.
- Configure service networking.
- Configure environment variables.
- Provide PostgreSQL infrastructure for local development.
- Use persistent volumes where appropriate.
- Add health checks.
- Avoid hardcoding secrets.

## 13.2 CI/CD

Use GitHub Actions as the initial CI/CD platform unless explicitly changed.

The future pipeline should include:

1. Source checkout.
2. Dependency installation.
3. Code quality checks.
4. Frontend build.
5. Backend build.
6. Automated tests.
7. Docker image build.
8. Security and dependency checks where appropriate.
9. Deployment only after explicit deployment approval.

## 13.3 Deployment Restriction

Deployment is not part of the initial development scope.

Do not deploy the application, configure production infrastructure, or incur paid cloud costs without explicit approval.

---

# 14. Implementation Roadmap

Development must follow a controlled, phase-by-phase process.

Do not begin a new phase until the previous phase has been reviewed and approved.

The following roadmap is the proposed sequence. Exact service boundaries, dependencies, and phase deliverables must be finalized during architecture planning.

## Phase 0 — Requirements and Architecture

Objectives:

- Review this master plan.
- Inspect all provided design files.
- Identify missing requirements.
- Finalize user roles and permissions.
- Finalize feature scope.
- Define microservice boundaries.
- Define service responsibilities.
- Define database ownership.
- Define authentication strategy.
- Define service communication.
- Define API Gateway responsibilities.
- Prepare architecture documentation.
- Identify technical risks.

Deliverables:

- Approved requirements document.
- System architecture document.
- Microservice responsibility document.
- Authentication design.
- Database ownership document.
- Initial API contract strategy.
- Updated implementation roadmap.

No feature implementation should begin until the architecture and requirements are approved.

## Phase 1 — Project Foundation

Objectives:

- Initialize the frontend project.
- Initialize backend service projects.
- Establish repository structure.
- Configure Java and Maven.
- Configure React and TypeScript.
- Configure code formatting and linting.
- Configure application-level error handling.
- Establish environment configuration.
- Configure PostgreSQL development connectivity.
- Establish testing conventions.
- Create initial project documentation.

Deliverables:

- Working frontend foundation.
- Working backend service foundations.
- Verified PostgreSQL connectivity.
- Basic health-check endpoints.
- Initial automated tests.
- Setup documentation.

## Phase 2 — Authentication and User Management

Objectives:

- Implement Spring Security.
- Implement the approved authentication mechanism.
- Implement registration and login.
- Implement logout.
- Implement user management.
- Implement authorization.
- Implement role-based access.
- Integrate frontend authentication.
- Test protected endpoints.

Deliverables:

- Working authentication service.
- User management functionality.
- Secure frontend integration.
- Authentication and authorization tests.
- API documentation.

## Phase 3 — Core Recipe Management

Objectives:

- Implement recipe creation.
- Implement recipe retrieval.
- Implement recipe updates.
- Implement recipe deletion.
- Implement recipe ownership validation.
- Implement recipe image handling based on the approved storage approach.
- Implement recipe categories where required.
- Integrate recipe management with the frontend.

Deliverables:

- Working recipe functionality.
- Database migrations.
- Documented APIs.
- Frontend recipe management pages.
- Automated tests.

## Phase 4 — Recipe Discovery and Interactions

Objectives:

- Implement recipe browsing.
- Implement search.
- Implement filtering.
- Implement sorting.
- Implement pagination.
- Implement favorites.
- Implement likes.
- Implement comments and ratings if approved.

Deliverables:

- Recipe discovery functionality.
- Interaction functionality.
- Frontend integration.
- API and database tests.

## Phase 5 — Additional Platform Features

Implement approved additional features such as:

- Reporting.
- Content moderation.
- Notifications.
- Premium functionality.
- Subscription management.
- Administrative dashboards.

Each feature must have finalized requirements and acceptance criteria before implementation.

Do not implement unapproved optional features.

## Phase 6 — Frontend Completion and Integration

Objectives:

- Complete all approved frontend pages.
- Integrate all required backend APIs.
- Follow the supplied design references.
- Implement loading and error states.
- Implement responsive layouts.
- Validate complete user workflows.
- Perform visual consistency checks.

Deliverables:

- Complete frontend implementation.
- Integrated application workflows.
- Responsive UI.
- Frontend test coverage.

## Phase 7 — System Testing and Stabilization

Objectives:

- Run complete backend tests.
- Run frontend tests.
- Test service-to-service communication.
- Test authorization.
- Test important user workflows.
- Review database performance.
- Review application logs.
- Fix identified defects.
- Review security concerns.
- Update technical documentation.

Deliverables:

- Stable integrated application.
- Test reports.
- Resolved critical defects.
- Updated documentation.
- Readiness assessment.

## Phase 8 — Docker and CI/CD

The CI pipeline restructuring was explicitly authorized on 2026-12-30. This
authorization covers modular GitHub Actions YAML, test/build/security gates,
and the local Docker image build/scan flow. It does not authorize production
deployment, registry publication, or any Phase 9 activity.

Objectives:

- Dockerize approved services.
- Configure Docker Compose.
- Configure local infrastructure.
- Implement GitHub Actions.
- Automate builds and tests.
- Configure image creation.
- Validate containerized application behavior.

Deliverables:

- Dockerfiles.
- Docker Compose configuration.
- CI workflow.
- Automated validation pipeline.
- Infrastructure documentation.

## Phase 9 — Deployment Preparation and Deployment

This phase is also subject to separate approval.

Objectives:

- Select deployment infrastructure.
- Review production configuration.
- Configure secrets management.
- Configure monitoring and logging.
- Configure backup and recovery.
- Review security.
- Prepare production deployment.
- Deploy only after explicit approval.

---

# 15. Strict Development Rules — What to Do and What Not to Do

These rules apply throughout the project.

## 15.1 What Must Be Done

1. Read this `plan.md` before starting development.
2. Read `AGENTS.md` and follow its instructions.
3. Inspect the repository before making changes.
4. Inspect relevant design references before implementing frontend pages.
5. Understand the requirements before writing code.
6. Work only on the currently approved phase.
7. Explain the implementation approach before making significant changes.
8. Follow the approved architecture.
9. Maintain clear microservice boundaries.
10. Write tests for implemented functionality.
11. Run relevant tests after making changes.
12. Update documentation when architecture or implementation changes.
13. Report completed work accurately.
14. Clearly identify incomplete work and known limitations.
15. Ask for approval when requirements are unclear or architectural changes are necessary.

## 15.2 What Must Not Be Done

1. Do not change the approved technology stack without permission.
2. Do not replace PostgreSQL with another database.
3. Do not introduce an external authentication provider without approval.
4. Do not convert the architecture into a monolith without approval.
5. Do not create unnecessary microservices.
6. Do not skip approved implementation phases.
7. Do not start future phases without approval.
8. Do not implement optional features without approval.
9. Do not redesign provided frontend references without approval.
10. Do not modify unrelated files unnecessarily.
11. Do not delete existing functionality without approval.
12. Do not make destructive database changes without approval.
13. Do not introduce unnecessary libraries or dependencies.
14. Do not hardcode secrets or credentials.
15. Do not commit generated files or build artifacts unnecessarily.
16. Do not claim functionality is complete when it is only partially implemented.
17. Do not claim tests passed without running them.
18. Do not silently ignore errors.
19. Do not hide failing tests or warnings.
20. Do not deploy or incur paid infrastructure costs without approval.

## 15.3 Architectural Change Approval

If an implementation requires changing:

- Technology stack.
- Microservice boundaries.
- Database ownership.
- Authentication strategy.
- API contracts.
- Major dependencies.
- Security architecture.

Stop and explain:

1. What needs to change.
2. Why the change is necessary.
3. What alternatives exist.
4. What impact the change will have.

Wait for approval before proceeding.

---

# 16. Definition of Done

A feature is considered complete only when all applicable requirements below are satisfied.

## Backend

- Requirements are implemented.
- Business rules are enforced.
- Input validation is implemented.
- Authentication and authorization are enforced where required.
- Error handling is implemented.
- Database migrations are included.
- API documentation is updated.
- Relevant automated tests pass.

## Frontend

- The feature follows the provided design.
- Responsive behavior is implemented.
- API integration works.
- Loading states are implemented.
- Error states are implemented.
- Form validation is implemented where applicable.
- Relevant automated tests pass.

## Integration

- Frontend and backend communicate correctly.
- API contracts match.
- Authorization works across service boundaries.
- Error scenarios are handled.
- Important workflows are verified.

## Documentation

- Relevant technical documentation is updated.
- Configuration requirements are documented.
- Known limitations are recorded.

A feature must not be marked complete if critical requirements or tests are missing.

---

# 17. OpenCode Development Workflow

OpenCode will be the primary AI development tool.

Follow this workflow for every phase.

## Step 1 — Understand

- Read `plan.md`.
- Read `AGENTS.md`.
- Inspect the existing project structure.
- Review relevant documentation.
- Identify the current phase.
- Understand the task and its acceptance criteria.

## Step 2 — Analyze

- Identify dependencies.
- Identify affected services and files.
- Check architectural compatibility.
- Identify potential risks.
- Identify missing requirements.

## Step 3 — Plan

Before implementing significant work:

- Explain the proposed approach.
- Identify the files and services that will be affected.
- Define expected outcomes.
- Define required tests.
- Identify assumptions.

Use OpenCode's planning capabilities for analysis before implementation.

## Step 4 — Approval

Wait for approval before beginning significant implementation work.

Do not interpret a request to analyze or plan as permission to modify code.

## Step 5 — Implement

- Implement only the approved scope.
- Follow existing conventions.
- Avoid unrelated changes.
- Write tests.
- Update documentation where necessary.

## Step 6 — Verify

- Run relevant tests.
- Run build commands.
- Review modified files.
- Check for regressions.
- Verify acceptance criteria.

## Step 7 — Report

Provide a clear completion report containing:

- What was implemented.
- Which files were created or modified.
- Which tests were executed.
- Test results.
- Known issues.
- Remaining work.
- Recommended next step.

## Step 8 — Phase Completion

At the end of each phase:

- Update project documentation.
- Summarize completed deliverables.
- List unresolved issues.
- Identify the next phase.
- Wait for explicit approval before proceeding.

---

# 18. Documentation Structure

Maintain project documentation in the `docs/` directory.

Suggested structure:

```text
docs/
├── requirements/
│   ├── functional-requirements.md
│   ├── non-functional-requirements.md
│   └── business-rules.md
│
├── architecture/
│   ├── system-architecture.md
│   ├── microservices.md
│   ├── service-communication.md
│   └── architecture-decisions/
│
├── database/
│   ├── database-design.md
│   ├── database-ownership.md
│   └── data-dictionary.md
│
├── api/
│   ├── api-conventions.md
│   └── service-api-contracts/
│
└── testing/
    └── testing-strategy.md
```

Create detailed documents when their respective phases require them.

Do not generate large amounts of speculative documentation before requirements are finalized.

---

# 19. Final Project Constraints

The following decisions are fixed unless explicitly approved for change:

| Area | Approved decision |
|---|---|
| Project | RecipeHub |
| Frontend | React + TypeScript + Vite |
| Backend | Java + Spring Boot |
| Architecture | Microservices |
| Database | PostgreSQL |
| Authentication | Spring Security |
| ORM | Spring Data JPA / Hibernate |
| Database migration | Flyway |
| API style | REST |
| API documentation | OpenAPI |
| Version control | Git + GitHub |
| AI development tool | OpenCode |
| Frontend design | Provided design files |
| Containerization | Later phase |
| CI/CD | Later phase |
| Deployment | Later phase |

Additional constraints:

- This is a new project developed from scratch.
- Do not copy old application source code into the new project.
- Existing RecipeHub functionality may be used as a reference only when explicitly requested or approved.
- Do not assume that every previously existing feature must be recreated.
- All new requirements must be documented and approved.
- PostgreSQL is the only approved application database.
- Deployment is outside the initial implementation scope.

---

# 20. Final Instruction

Treat this document as the central project development plan.

However, do not blindly implement every item in this document.

Some features and architectural details are proposed and require confirmation during Phase 0.

Your responsibility is to:

1. Understand the project.
2. Identify ambiguities and missing requirements.
3. Help finalize the architecture.
4. Follow the approved implementation roadmap.
5. Build reliable, secure, maintainable software.
6. Keep the project documentation accurate.
7. Never make significant unapproved decisions.

**Start with Phase 0 only.**

First inspect the repository, read the available instructions and design references, analyze this plan, and prepare a detailed Phase 0 review.

Do not initialize application code, create microservices, modify databases, or begin feature implementation until the Phase 0 scope and architecture have been reviewed and explicitly approved.

---

**End of RecipeHub Master Development Plan.**
