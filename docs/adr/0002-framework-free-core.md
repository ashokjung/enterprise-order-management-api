# 2. Use cases without Spring

**Status:** accepted

**Context.** Business rules outlive frameworks, and tests that start Spring take seconds instead of milliseconds.

**Decision.** Domain and application classes are plain Java. Transactions go through the `TransactionRunner` port, and
`ModuleConfiguration` creates all services.

**Consequences.** The complete saga can be tested in memory, thousands of times. The price is explicit wiring and mapping between
domain objects and JPA entities.
