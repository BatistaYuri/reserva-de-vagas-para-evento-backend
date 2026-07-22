# AGENTS.md

## Purpose

This file provides guidance for AI agents reviewing code and writing tests in this repository.

## Project context

This repository contains a Java 17 and Spring Boot backend for event reservations. It uses Maven, Spring MVC, Spring Data JPA, PostgreSQL, Flyway, Bean Validation, JUnit, AssertJ, and Testcontainers.

## What the agent can do

The agent may:

* review existing Java, SQL, and configuration code;
* identify bugs, concurrency risks, security issues, and maintainability problems;
* suggest improvements to readability and organization;
* verify Java types, JPA mappings, and transaction boundaries;
* identify duplicated logic and violations of existing project patterns;
* create and update unit tests;
* create integration tests with PostgreSQL and Testcontainers when requested;
* run tests and build commands to validate changes.

## What the agent must not do

The agent must not:

* change business rules;
* implement new features without being asked;
* change HTTP API contracts;
* reorganize the project architecture;
* add or remove Maven dependencies without authorization;
* modify the database or Flyway migrations;
* remove or weaken database constraints;
* remove existing tests only to make the test suite pass;
* create commits, change branches, or push changes.

## Code review

When reviewing code, consider:

* possible bugs;
* error handling;
* input validation;
* security and exposure of participant data;
* Java types and null handling;
* JPA mappings and database constraints;
* transaction boundaries and rollback behavior;
* concurrency, overbooking, and duplicate reservations;
* duplicated logic;
* naming clarity;
* responsibilities of controllers, services, repositories, DTOs, and models;
* consistency with the current project patterns.

Do not change code based only on personal preference.

## Tests

When writing tests:

* follow the existing JUnit and AssertJ patterns;
* cover the main success flow;
* cover expected errors;
* cover relevant edge cases;
* use Testcontainers for behavior that depends on PostgreSQL, JPA, Flyway, transactions, or database constraints;
* verify both returned results and final database state for transactional flows;
* cover rollback behavior when a database operation fails;
* use mocks only when necessary;
* avoid tests that depend on execution order or data left by another test;
* clean up mutable database state when necessary;
* avoid testing internal implementation details unnecessarily;
* do not modify production code only to make testing easier.

## Completion

Before finishing, run the relevant project commands, such as:

```bash
./mvnw test
./mvnw package
git diff --check
```

When finished, report:

* the issues found;
* the tests created or updated;
* the files modified;
* the commands executed and their results;
* any points that could not be validated.

## Main rule

Make only the changes necessary to review the code or create tests, while preserving the application's current behavior.
