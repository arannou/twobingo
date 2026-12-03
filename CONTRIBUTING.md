# Database

## Ensure postgres service and pgadmin are on the same network

wsl.exe --install
podman machine init
podman machine start


```
podman network ls
podman network create pg-network
```

## Start postgres

```
podman run -d   --name postgres-container   --network pg-network   -e POSTGRES_PASSWORD=1234   -p 5432:5432   postgres
```
pg_ctl -D mypostgredb -l C:\Users\M129531\DB\mypostgredb\pg_ctl.log start

## Start pgAdmin4 (optionnal)

```
podman run -d   --name pgadmin-container   --network pg-network   -p 8080:80   -e PGADMIN_DEFAULT_EMAIL=admin@test.com   -e PGADMIN_DEFAULT_PASSWORD=admin   dpage/pgadmin4
```
Open pgAdmin web console here: http://localhost:8080/browser/ and login with admin@test.com / 1234

# Backend

## launch app locally

```
mvn spring-boot:run
mvn spring-boot:run -DskipTests
#Kill previously running java sprocess with
taskkill /F /FI "MEMUSAGE gt 0" /IM java.exe 2>/dev/null || true
```
Ensure it runs by visiting http://localhost:8081/api/twobingo/health

# Frontend

Ensure node version = 25 and npm version = 11
```
node -v && npm -v
```

## Install project deps

```
cd frontend
npm install
```

## Run locally

```
npm run dev
```
Ensure it works by visiting http://localhost:5173/
