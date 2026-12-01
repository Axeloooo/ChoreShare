# Kubernetes manifests

## Secrets

The deployments read credentials from a Secret named `choreshare-secrets`, which is
**not** stored in this repo. Create it once per cluster before applying the manifests
(Jenkins applies every `k8s/*.yml`, so don't add a Secret manifest with real values here):

```bash
kubectl create secret generic choreshare-secrets \
  --from-literal=JWT_SECRET="$(openssl rand -base64 48)" \
  --from-literal=INTERNAL_API_TOKEN="$(openssl rand -hex 32)" \
  --from-literal=GATEWAY_API_TOKEN="$(openssl rand -hex 32)" \
  --from-literal=EUREKA_USERNAME=eureka \
  --from-literal=EUREKA_PASSWORD="$(openssl rand -hex 24)" \
  --from-literal=MAIL_USERNAME=choresync@gmail.com \
  --from-literal=MAIL_PASSWORD='<gmail app password>' \
  --from-literal=PGADMIN_DEFAULT_PASSWORD="$(openssl rand -base64 24)"
```

| Key | Used by |
| --- | --- |
| `JWT_SECRET` | api-gateway, auth-service (must be the same value; base64, >= 256 bits) |
| `INTERNAL_API_TOKEN` | every backend service except api-gateway, config-service and registry-service (guards `/internal/**` service-to-service endpoints) |
| `GATEWAY_API_TOKEN` | api-gateway and every backend service except config-service and registry-service. The gateway sends it with every request; services reject `/api/**` requests without it, so only the gateway can set `X-User-Id`. |
| `EUREKA_USERNAME`, `EUREKA_PASSWORD` | registry-service (basic auth) and every Eureka client's `defaultZone`. Keep the password URL-safe (hex). |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | email-service |
| `PGADMIN_DEFAULT_PASSWORD` | pgadmin |

An existing cluster needs the new key added before rolling out, or the pods won't start:

```bash
kubectl patch secret choreshare-secrets \
  -p "{\"stringData\":{\"GATEWAY_API_TOKEN\":\"$(openssl rand -hex 32)\"}}"
```

Roll out api-gateway before the backend services: a new service rejects requests from an old gateway pod, which sends no token. The Jenkins pipeline does this for you; it applies everything except the eight service deployments first, waits for those rollouts, then applies the services. If you apply manifests by hand, do the same.

A service started without `GATEWAY_API_TOKEN` logs an error at startup and answers every `/api` request with 403.

## Duplicate memberships

userhousehold-service now has a unique constraint on `(user_id, household_id)`. Hibernate (`ddl-auto: update`) adds it at startup, but it cannot if the table already holds duplicate rows; it logs a warning and starts without the constraint. Remove duplicates first, keeping one row per pair:

```sql
-- in userhouseholddb
DELETE FROM userhousehold a USING userhousehold b
WHERE a.user_id = b.user_id AND a.household_id = b.household_id AND a.ctid > b.ctid;
```

Then restart userhousehold-service.

## Internal-only tools

Eureka, pgAdmin and Zipkin are not on the public ingress. Reach them with a port-forward:

```bash
kubectl port-forward svc/pgadmin-svc 5050:5050
kubectl port-forward svc/zipkin-svc 9411:9411
kubectl port-forward statefulset/eureka 8761:8761
```
