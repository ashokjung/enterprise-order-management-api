# Shortcuts for everyday work. Run "make" to list them.
# Ports and other local settings come from .env; copy .env.example to change them.
-include .env

APP_PORT      ?= 8080
POSTGRES_PORT ?= 5434
RABBITMQ_PORT ?= 5672
REDIS_PORT    ?= 6379
KEYCLOAK_PORT ?= 8180

COMPOSE := docker compose
MVN     := mvn -ntp
# Test classes are split over two JVMs, which is faster and still light enough for a laptop.
FORKS   := -DforkCount=2

.DEFAULT_GOAL := help
.PHONY: help up up-auth run deps down reset logs ps demo swagger build unit test check clean

help: ## List the available commands
	@awk -F ':.*## ' '/^[a-z-]+:.*## / {printf "  make %-10s %s\n", $$1, $$2}' Makefile

up: ## Build and start everything in Docker, without login
	AUTH_ENABLED=false $(COMPOSE) up --build --detach --wait
	@echo "Swagger UI: http://localhost:$(APP_PORT)/swagger-ui.html"

up-auth: ## The same with login: Keycloak runs and every API call needs a token
	AUTH_ENABLED=true $(COMPOSE) --profile auth up --build --detach --wait
	@echo "Swagger UI: http://localhost:$(APP_PORT)/swagger-ui.html (how to get a token: README.md)"

deps: ## Start only PostgreSQL, RabbitMQ and Redis
	$(COMPOSE) up --detach --wait postgres rabbitmq redis

run: deps ## Run the application with Maven, without login (stop with Ctrl+C)
	$(COMPOSE) stop app
	SERVER_ADDRESS=127.0.0.1 SERVER_PORT=$(APP_PORT) AUTH_ENABLED=false PAYMENT_GATEWAY=simulated \
	DB_URL=jdbc:postgresql://localhost:$(POSTGRES_PORT)/oms DB_PASSWORD=local-only \
	RABBITMQ_PORT=$(RABBITMQ_PORT) RABBITMQ_PASSWORD=local-only REDIS_PORT=$(REDIS_PORT) \
	$(MVN) spring-boot:run

down: ## Stop everything and keep the data
	$(COMPOSE) --profile auth --profile observability down

reset: ## Stop everything and DELETE the local database and queues
	$(COMPOSE) --profile auth --profile observability down --volumes

logs: ## Follow the application log
	$(COMPOSE) logs --follow app

ps: ## Show the state of the containers
	$(COMPOSE) ps

demo: ## Walk one order from catalogue to delivery (needs "make up", curl and jq)
	APP_PORT=$(APP_PORT) KEYCLOAK_PORT=$(KEYCLOAK_PORT) ./scripts/demo.sh

swagger: ## Open Swagger UI in the browser
	@open http://localhost:$(APP_PORT)/swagger-ui.html 2>/dev/null || xdg-open http://localhost:$(APP_PORT)/swagger-ui.html

build: ## Compile and package target/app.jar without tests
	$(MVN) clean package -DskipTests

unit: ## Unit tests only (no Docker)
	$(MVN) test

test: ## Unit and integration tests (needs a running Docker)
	$(MVN) clean verify $(FORKS)

check: ## Everything CI runs: tests, coverage, Checkstyle, SpotBugs
	MAVEN_ARGS="$(FORKS)" ./build.sh

clean: ## Delete the build output
	$(MVN) clean
