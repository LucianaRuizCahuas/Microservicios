# Informe técnico

## Parte A - Conceptos

1. **Micrometer** es una fachada de métricas para Java. El código registra métricas una vez
   y el registry las traduce a Prometheus, sin acoplar la aplicación a su librería directa.
2. **Counter** solo aumenta, por ejemplo `loan_created_total`. **Gauge** representa un valor
   actual, como `catalog_delay_ms`. **Timer** mide cantidad y duración, como
   `catalog_request_duration`.
3. Un **ServiceMonitor** describe qué Services raspar. El Operator encuentra el recurso por
   namespace/labels y este encuentra el Service con `matchLabels`; el endpoint usa el puerto
   nombrado `http`.
4. **Liveness** decide cuándo reiniciar un contenedor. **Readiness** decide cuándo puede
   recibir tráfico sin reiniciarlo.
5. Las imágenes construidas en el daemon de Minikube quedan disponibles para sus nodos.
   Sin eso, `imagePullPolicy: Never` no encuentra las imágenes locales.
6. Sin `serviceMonitorNamespaceSelector: {}` y el selector apropiado, Prometheus ignora los
   ServiceMonitors creados fuera de su selección predeterminada.

## Parte B - PromQL

```promql
# Requests por minuto de loan-service
sum(rate(http_server_requests_seconds_count{application="loan-service"}[5m])) * 60

# Latencia p95 del catálogo
histogram_quantile(0.95, sum(rate(catalog_request_duration_seconds_bucket[5m])) by (le))

# Estado de ambos servicios
up{namespace="library"}

# Pregunta de negocio: préstamos rechazados en los últimos 5 minutos
increase(loan_rejected_total[5m])
```

## Parte C - Evidencias de casuísticas

Las instrucciones completas de activación, diagnóstico, resolución y lección están en el
README. Agregar aquí las capturas de Grafana tomadas durante cada ejecución.

## Parte D - Evidencias del sistema

Agregar capturas de:

1. Prometheus `/targets` con ambos servicios UP.
2. Dashboard de Grafana con seis paneles.
3. `kubectl get pods -n library` con pods Running.
4. Una alerta en estado FIRING.
