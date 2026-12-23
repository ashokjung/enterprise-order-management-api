# 1. Modular monolith in one Maven module

**Status:** accepted

**Context.** Ten modules, one team, and no part that needs separate scaling yet. Microservices would add network failures,
distributed deployments and versioned clients from the first day.

**Decision.** One deployable application with one Maven module. Packages form the module boundaries and `ArchitectureTest` enforces
them. A Maven module per business module was considered: it enforces the same rules through the compiler, but needs around thirty
`pom.xml` files to separate domain, application and adapters.

**Consequences.** Simple to build, test and run. Discipline depends on one test, which must never be disabled. If several teams start
to work here, move to Maven modules first, not to microservices.
