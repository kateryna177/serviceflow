# ADR 0001: Modular monolith instead of microservices

Status: accepted (6 Nov 2026)

## Context
The system is built by one author for one service company. It has several clearly separate areas
(requests, resources, scheduling, work orders, notifications, reporting), and the scheduling
engine is the only part with a different performance profile.

## Decision
One Spring Boot application, split into packages (modules) with explicit boundaries. The scheduling
algorithm lives in `scheduling/core` as plain Java with no Spring or database dependencies.

## Consequences
+ One deployable unit, simple transactions, simple local setup (`docker compose up`).
+ The scheduling core can be tested, benchmarked and later extracted into a service without rewriting it.
- No independent scaling per module (not needed at the target size).

## Alternatives considered
Microservices (Newman 2015; Pahl & Jamshidi 2016): independent scaling and deployment, but extra cost in
deployment, testing and distributed data that a single-author project cannot justify.
