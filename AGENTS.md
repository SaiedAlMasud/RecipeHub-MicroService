# RecipeHub - Project Instructions

## General Rules

- Follow plan.md before implementing anything.
- Never skip an approved development phase.
- Never start a future phase without authorization.
- Read relevant documentation before making changes.
- Do not invent business requirements.
- Ask questions when requirements are unclear.

## Architecture

- Frontend: React + TypeScript.
- Backend: Java + Spring Boot.
- Database: PostgreSQL.
- API communication: REST.
- Database migrations: Flyway.
- Containerization: Docker.

## Development Rules

- Keep frontend and backend separated.
- Follow modular architecture.
- Use DTOs for API communication.
- Implement validation and error handling.
- Write automated tests.
- Never hardcode secrets.
- Never commit environment files containing secrets.

## Design Rules

- Treat files inside design/ as the frontend design source of truth.
- Do not invent a new design when a reference exists.
- Preserve the intended layouts, spacing, colors and interactions.

## Workflow Rules

- Explain the implementation plan before major changes.
- Implement one phase at a time.
- Run relevant tests after implementation.
- Report changed files and test results.
- Stop at the approved phase boundary.
