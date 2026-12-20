---
name: module-verify-and-pr
description: >-
  Use this skill when the user wants to verify a Spring Boot module in
  eog-springboot3 before committing or opening a dev-to-main PR. Runs secret
  checks, Spotless and Gradle verification, and drafts a PR description matching
  this repository's rules.
---

# Module Verify & PR Checklist (`eog-springboot3`)

Run this workflow before committing changes or creating a `dev -> main` Pull Request in this repository.

## Steps

1. **Check Git status and secret safety**
   - Run `git status --short` from the repository root.
   - Confirm no `.env`, `application-local.properties`, or plaintext passwords/keys are staged or untracked in tracked paths.
   - Verify `.env.example` is updated whenever a new environment variable placeholder is added to `application.properties`.

2. **Run Gradle verification for the modified module**
   - Identify which module changed (`todo-in-memory`, `todo-mysql`, `minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql`, or `minilog-graphql-with-docker`).
   - Run full verification (Spotless formatting + tests):
     ```bash
     cd <module-dir> && ./gradlew check --no-daemon
     ```
   - For `todo-mysql`, `minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql`, and `minilog-graphql-with-docker`, ensure Docker is running for Testcontainers (`mysql:8.0.32`). If the module is mid-setup without `SecurityConfig` yet, run `./gradlew compileJava compileTestJava --no-daemon` and report the limitation clearly.

3. **Check commit & branch hygiene**
   - Confirm the active branch is `dev` (never commit directly to `main`).
   - Follow Conventional Commits (`<type>(<scope>): <summary>` without a trailing period) and keep unrelated changes (e.g., `chore`/`feat` vs `docs`) in separate commits per [CONTRIBUTING.md](../../../CONTRIBUTING.md).

4. **Draft the `dev -> main` PR summary (when requested)**
   - Inspect `git log origin/main..dev --oneline`.
   - Format the PR body using [.github/PULL_REQUEST_TEMPLATE.md](../../../.github/PULL_REQUEST_TEMPLATE.md) with exact commands verified.

## Validation

- `git status --short` shows no unintended files or secrets.
- `./gradlew check --no-daemon` (or compile check for WIP modules) exits with code `0`.
