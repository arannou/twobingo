# Deploy on Firebase Hosting, Google Cloud Run and Neon

Guide of [TB-26](../specifications/features/in-progress/TB-26_hosting-firebase-cloud-run.md). Prices and reasons:
[hosting-study.md](./hosting-study.md), option D.

> The image and the settings were tested in local containers, **not yet on the real services**. Do the checks of the last
> section after the first deployment.

```
browser ──https──> Firebase Hosting      -> site
        ──https──> Cloud Run, one port   -> nginx ──> /api/       -> backend:8081
                                                  └─> /socket.io/ -> backend:9092
                                              backend ──> Neon (PostgreSQL)
```

| File | Role |
|------|------|
| `Dockerfile`, target `cloudrun` | Backend and nginx in one image, port 8080. The default target, for `docker compose`, does not change. |
| `deploy/cloudrun/nginx.conf`, `start.sh` | One port for the API and the sockets. The port opens when the backend is ready. |
| `deploy/cloudrun/service.yaml` | Cloud Run settings: 0 to 1 instance, 1 CPU, 1 GB, secrets. |
| `application-cloudrun.properties` | Client address behind Cloud Run, connection pool that lets Neon sleep. |
| `frontend/firebase.json` | Deep links to `index.html`, cache of the files. |

## 1. What you need

- A Google Cloud project with billing, linked to Firebase. **Create a budget alert first** (Billing > Budgets): it only sends
  an email, it does not stop the service.
- A Neon project in an EU region.
- The tools `gcloud`, `docker` and `firebase` (`npx firebase-tools`).

```bash
export PROJECT_ID=your-project
export VERSION=1
gcloud config set project $PROJECT_ID
gcloud services enable run.googleapis.com artifactregistry.googleapis.com secretmanager.googleapis.com
gcloud artifacts repositories create twobingo --repository-format=docker --location=europe-west1
gcloud auth configure-docker europe-west1-docker.pkg.dev
```

**Reserve the address of the site first.** `https://twobingo.web.app` needs the Firebase site name `twobingo`, which must be
free in the whole world. It is not linked to the name of the project:

```bash
npx firebase-tools login
npx firebase-tools hosting:sites:create twobingo --project $PROJECT_ID
```

If your project itself is named `twobingo`, this site already exists: skip the second command. If the name is taken, choose
another one and change it in `frontend/firebase.json` (`site`) and `deploy/cloudrun/service.yaml`
(`TWOBINGO_CORS_ALLOWED_ORIGINS`).

## 2. Database

Take the **direct** address of Neon (without `-pooler` in its name): Liquibase needs it. The JDBC address has another form
than the one displayed by Neon, without the user and the password:

`jdbc:postgresql://<host>/<database>?sslmode=require&channelBinding=require`

Save the three values in Secret Manager. The commands ask for the value, so that it is not in the shell history:

```bash
for name in url username password; do
  read -rsp "Database $name: " value; echo
  printf '%s' "$value" | gcloud secrets create twobingo-db-$name --data-file=-
done
unset value
```

Allow the service to read them. The default account of Cloud Run is `PROJECT_NUMBER-compute@developer.gserviceaccount.com`:

```bash
NUMBER=$(gcloud projects describe $PROJECT_ID --format='value(projectNumber)')
for name in url username password; do
  gcloud secrets add-iam-policy-binding twobingo-db-$name --role=roles/secretmanager.secretAccessor \
    --member=serviceAccount:$NUMBER-compute@developer.gserviceaccount.com
done
```

## 3. Backend

```bash
IMAGE=europe-west1-docker.pkg.dev/$PROJECT_ID/twobingo/backend:$VERSION
docker build --platform linux/amd64 --target cloudrun -t $IMAGE .
docker push $IMAGE
sed "s/PROJECT_ID/$PROJECT_ID/; s/VERSION/$VERSION/" deploy/cloudrun/service.yaml > /tmp/service.yaml
gcloud run services replace /tmp/service.yaml --region europe-west1
# the API is public: the application checks the tokens
gcloud run services add-iam-policy-binding twobingo-backend --region europe-west1 \
  --member=allUsers --role=roles/run.invoker
export BACKEND_URL=$(gcloud run services describe twobingo-backend --region europe-west1 --format='value(status.url)')
curl $BACKEND_URL/api/twobingo/health
```

`TWOBINGO_CORS_ALLOWED_ORIGINS` in `service.yaml` must be the exact address of the site. Change it when you add a domain name.
Firebase also gives a second address, `https://twobingo.firebaseapp.com`: add it, with a comma, if you use it.

### Admin account (optional)

The admin account (TB-16) gives access to the cleanup page. Create two secrets, `twobingo-admin-username` and
`twobingo-admin-password`, like the ones of the database, allow the service to read them, and remove the `#` of their lines
in `service.yaml`.

The old data is deleted automatically, see [deployment.md](./deployment.md#admin-account-and-cleanup). Set up the backups first,
or set `TWOBINGO_CLEANUP_ENABLED` to `false`.

## 4. Site

The address of the backend is written in the site when it is built:

```bash
cd frontend
npm ci
VITE_BACKEND_URL=$BACKEND_URL npm run build
npx firebase-tools deploy --only hosting --project $PROJECT_ID
```

## 5. Backup

Follow [backup.md](./backup.md) before inviting players.

## What costs money

- The server runs, and is billed, while a player has the **play page** open. The other pages do not keep it running, and a
  tab hidden for 5 minutes closes its connection. A play page that stays visible on a screen does keep it running.
- One instance at most: the bill has a limit, see the study.

## Limits

- **Pause**: the first visitor sees "The server is starting". In a container with 1 CPU and 1 GB, the backend is ready in
  about **8 seconds**; the first page is displayed after 10. Add the time of Cloud Run and Neon, to measure.
- **Attempt limits** (TB-24) are in memory: they restart from zero when the server stops.
- **Backups**: Neon free keeps only 6 hours of history. A daily copy is kept 7 days, see [backup.md](./backup.md).

## Checks after the first deployment

1. Open a link `/join/...` directly: the page is displayed.
2. Play with two browsers: a check in one appears in the other.
3. **Client address**: try a wrong password from a phone (mobile network), then from a computer. The logs show
   `Failed login for username '...' from <address>`: the two addresses must be different, and be the real ones. If they are the
   same, all the players share the same limits: do not open the site to the public before fixing it.
4. Close all the tabs. After about 15 minutes, Cloud Run shows 0 instance and Neon shows the database as idle.
5. Come back: the loading screen is displayed, then the site.
6. After some days, compare the bill with the study.
