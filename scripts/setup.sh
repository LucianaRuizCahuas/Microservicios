#!/usr/bin/env bash
set -euo pipefail
for cmd in docker minikube kubectl helm; do command -v "$cmd" >/dev/null || { echo "Falta instalar $cmd"; exit 1; }; done

minikube status >/dev/null 2>&1 || minikube start --cpus=4 --memory=7000
minikube addons enable metrics-server
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
helm repo update
helm upgrade --install monitoring prometheus-community/kube-prometheus-stack \
  -n monitoring --create-namespace -f k8s/monitoring-values.yaml

eval "$(minikube docker-env)"
docker build -t catalog-service:1.0 microservices/catalog-service
docker build -t loan-service:1.0 microservices/loan-service
kubectl apply -f k8s/apps.yaml
kubectl apply -f k8s/monitoring.yaml
kubectl rollout status deployment/catalog-service -n library --timeout=180s
kubectl rollout status deployment/loan-service -n library --timeout=180s

echo "Catalogo:   $(minikube service catalog-service -n library --url)"
echo "Prestamos:  $(minikube service loan-service -n library --url)"
echo "Grafana:    $(minikube service monitoring-grafana -n monitoring --url)"
echo "Prometheus: $(minikube service monitoring-kube-prometheus-prometheus -n monitoring --url)"
