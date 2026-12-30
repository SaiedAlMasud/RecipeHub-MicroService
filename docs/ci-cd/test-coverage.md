# CI test and coverage behavior

GitHub Actions runs backend unit tests and PostgreSQL-backed integration tests
in separate reusable workflows. Maven uses the existing `ci-unit`,
`ci-integration`, and `ci-coverage` profiles; the normal local Maven test
command remains unchanged. Frontend CI invokes Vitest directly with its
existing V8 coverage provider and JUnit reporter.

JUnit and coverage output is retained as a workflow artifact for 14 days.
The pipeline currently requires successful tests and report generation but
does not set a numeric coverage threshold. It also does not merge reports
from independent runners or claim a cross-partition aggregate. A future
coverage aggregation gate should use a supported native reporter/action or a
reviewed build-tool plugin rather than custom Python.
