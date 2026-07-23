#!/usr/bin/env sh

set -eu

load_test_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
compose_file="$load_test_dir/docker-compose.yml"
project_name="${LOAD_TEST_PROJECT_NAME:-event-reservation-load-test}"

export LOAD_TEST_UID="${LOAD_TEST_UID:-$(id -u)}"
export LOAD_TEST_GID="${LOAD_TEST_GID:-$(id -g)}"

compose() {
  docker compose --project-name "$project_name" --file "$compose_file" "$@"
}

cleanup() {
  echo
  echo "Removing isolated load-test environment..."
  compose down --volumes --remove-orphans
}

trap cleanup EXIT INT TERM

mkdir -p "$load_test_dir/results"

echo "Removing any stale environment for project $project_name..."
compose down --volumes --remove-orphans

echo "Building and starting the isolated API, worker and infrastructure..."
compose up --build --detach --wait postgres rabbitmq redis api worker

echo
echo "Running 1000-user contention scenarios with k6..."
set +e
compose --profile load run --rm k6
k6_status=$?

echo
echo "Validating final PostgreSQL state..."
compose exec --no-TTY postgres \
  psql --username event_reservation --dbname event_reservation \
  --file /load-tests/validate.sql
database_status=$?
set -e

if [ "$k6_status" -ne 0 ] || [ "$database_status" -ne 0 ]; then
  echo
  echo "Load test failed: k6 status=$k6_status, database validation status=$database_status"
  exit 1
fi

echo
echo "Load test and database validation completed successfully."
