#!/usr/bin/env bash
set -euo pipefail
URL="${1:-$(minikube service loan-service -n library --url)}"
COUNT="${2:-100}"
for i in $(seq 1 "$COUNT"); do
  curl -s -o /dev/null -X POST "$URL/loans" -H 'Content-Type: application/json' \
    -d '{"bookId":"1","user":"estudiante"}' &
done
wait
echo "Se enviaron $COUNT solicitudes"
