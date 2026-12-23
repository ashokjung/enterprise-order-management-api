#!/usr/bin/env bash
# Runs the same Maven command as github-actions-platform's java-ci.yml and writes everything to build.log.
#   ./build.sh          unit + integration tests + quality checks (needs JDK 25, Maven and a running Docker)
#   ./build.sh unit     unit tests only (no Docker)
set -uo pipefail
cd "$(dirname "$0")" || exit 1

RULES=https://raw.githubusercontent.com/ashokjung/github-actions-platform/v1/configs/java
JACOCO=org.jacoco:jacoco-maven-plugin:0.8.16
# "clean" also removes duplicates such as "Foo 2.class" that file syncing can leave in target; they break the coverage report.
args=(-B -ntp clean)

if [[ "${1:-all}" == unit ]]; then
  args+=(verify -DskipITs)
else
  args+=("$JACOCO:prepare-agent" verify "$JACOCO:report"
    org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check
    -Dcheckstyle.failOnViolation=true -Dcheckstyle.consoleOutput=true -Dcheckstyle.violationSeverity=error
    "-Dcheckstyle.config.location=$RULES/checkstyle.xml"
    com.github.spotbugs:spotbugs-maven-plugin:4.10.5.0:check
    -Dspotbugs.failOnError=true "-Dspotbugs.excludeFilterFile=$RULES/spotbugs-exclude.xml")
fi

{
  echo "== $(date) =="
  mvn -version
  docker version --format 'Docker {{.Server.Version}}' 2>&1
  mvn "${args[@]}"
  code=$?
  if command -v helm >/dev/null; then
    helm lint deploy/helm/oms --strict -f deploy/helm/oms/values-dev.yaml --set image.tag=test || code=1
    helm template oms deploy/helm/oms -f deploy/helm/oms/values-prod.yaml --set image.tag=test >/dev/null || code=1
  else
    echo "helm is not installed: chart check skipped"
  fi
  echo "EXIT CODE $code"
  exit "$code"
} 2>&1 | tee build.log
exit "${PIPESTATUS[0]}"
