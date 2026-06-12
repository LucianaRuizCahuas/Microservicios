#!/usr/bin/env bash
set -euo pipefail
kubectl set env deployment/catalog-service -n library CATALOG_DELAY_MS="${1:-2000}"
kubectl rollout status deployment/catalog-service -n library
