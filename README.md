# Biblioteca monitoreada en Kubernetes

Sistema mínimo con dos microservicios Java 17:

- `catalog-service`: administra libros.
- `loan-service`: crea préstamos consultando primero al catálogo mediante WebClient.

## Requisitos e instalación

En Windows, instalar Docker Desktop, Minikube, kubectl y Helm:

```powershell
winget install Docker.DockerDesktop
winget install Kubernetes.minikube
winget install Kubernetes.kubectl
winget install Helm.Helm
```

En Git Bash o WSL:

```bash
chmod +x scripts/*.sh load-testing/*.sh
./scripts/setup.sh
```

El script inicia Minikube con 4 CPU y 7 GB RAM, habilita metrics-server, instala
`kube-prometheus-stack`, construye las imágenes dentro de Minikube y despliega todo.
Al finalizar imprime las URLs. Grafana usa usuario `admin` y contraseña `biblioteca123`.

## API rápida

```bash
CATALOG=$(minikube service catalog-service -n library --url)
LOANS=$(minikube service loan-service -n library --url)
curl "$CATALOG/books"
curl -X POST "$LOANS/loans" -H 'Content-Type: application/json' -d '{"bookId":"1","user":"ana"}'
curl "$CATALOG/metrics"
```

Endpoints del catálogo: `GET /books`, `GET /books/{id}`, `POST /books`,
`PUT /books/{id}/availability`, `DELETE /books/{id}`.

Endpoints de préstamos: `GET /loans`, `GET /loans/{id}`, `POST /loans`,
`DELETE /loans/{id}`, `GET /loans/user/{user}`.

## Verificación

```bash
kubectl get pods -n library
kubectl get servicemonitors,prometheusrules -n library
minikube service monitoring-kube-prometheus-prometheus -n monitoring --url
minikube service monitoring-grafana -n monitoring --url
```

En Prometheus revisar `/targets`. Importar `docs/grafana-dashboard.json` en Grafana.

## Casuísticas

### 1. Servicio caído

- Contexto: una configuración inválida impide iniciar préstamos.
- Síntoma: la API deja de responder y aparece `CrashLoopBackOff`.
- Activación: `kubectl set env deployment/loan-service -n library JAVA_TOOL_OPTIONS=-XmxINVALID`
- Diagnóstico: pod reiniciándose, target DOWN y alerta `LoanServiceDown`.
- Resolución: `kubectl set env deployment/loan-service -n library JAVA_TOOL_OPTIONS-`
- Lección: readiness retira tráfico; liveness reinicia contenedores bloqueados.

### 2. Servicio lento

- Contexto: el catálogo tarda 2 segundos y préstamos espera solo 1 segundo.
- Síntoma: crear préstamos devuelve HTTP 503.
- Activación: `./scripts/slow-catalog.sh 2000`
- Diagnóstico: sube `catalog_delay_ms` y `loan_catalog_timeouts_total`.
- Resolución: `./scripts/slow-catalog.sh 0`
- Lección: la latencia de una dependencia se propaga y necesita métricas.

### 3. Libros agotados

- Contexto: usuarios intentan prestar un libro no disponible.
- Síntoma: reciben HTTP 409 y se pierden préstamos.
- Activación: `curl -X PUT "$(minikube service catalog-service -n library --url)/books/1/availability?available=false"` y luego `./load-testing/stress.sh`.
- Diagnóstico: aumenta `loan_rejected_total` y dispara `TooManyRejectedLoans`.
- Resolución: `curl -X PUT "$(minikube service catalog-service -n library --url)/books/1/availability?available=true"`
- Lección: las métricas de negocio detectan pérdidas aunque la infraestructura esté UP.

## Limpieza

```bash
./scripts/teardown.sh
./scripts/teardown.sh --cluster
```
