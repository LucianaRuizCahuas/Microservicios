#!/usr/bin/env bash
set -euo pipefail
kubectl delete namespace library --ignore-not-found
helm uninstall monitoring -n monitoring || true
kubectl delete namespace monitoring --ignore-not-found
if [[ "${1:-}" == "--cluster" ]]; then minikube delete; fi
