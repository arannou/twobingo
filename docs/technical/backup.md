# Daily backup of the database

For the hosting on Cloud Run and Neon ([hosting-cloud-run.md](./hosting-cloud-run.md)), decision 2026-12-24.

Two protections work together:

| Problem | Solution | Data lost |
|---------|----------|-----------|
| A mistake found in the **last 6 hours** | "Restore" in the Neon console | Almost nothing |
| An older mistake, or Neon loses the data | The daily copy of this guide | Up to one day |

Every night, Cloud Scheduler starts a Cloud Run job. It copies the database with `pg_dump`, checks that the copy can be read
and holds all the tables, saves it in a private bucket, and keeps the **last 7 copies**. An old copy is deleted only after a
new valid one: if the backup fails for a month, the last good copies are still there.

Files: `deploy/backup/` (`Dockerfile`, `backup.sh`, `job.yaml`).

> Tested in local containers with PostgreSQL 18, **not yet on the real services**. Do the first run and the restore test below.

## Set up

After the steps 1 and 2 of [hosting-cloud-run.md](./hosting-cloud-run.md) (project, database secrets), and once the backend
has started one time: it creates the tables.

```bash
export PROJECT_ID=your-project
export VERSION=1
export REGION=europe-west1
export ACCOUNT=twobingo-backup@$PROJECT_ID.iam.gserviceaccount.com
export BUCKET=$PROJECT_ID-twobingo-backups
gcloud config set project $PROJECT_ID
gcloud services enable cloudscheduler.googleapis.com
```

**1. A private bucket.** The copies hold usernames and hashes of passwords: nobody else must read them.

```bash
gcloud storage buckets create gs://$BUCKET --location=$REGION --uniform-bucket-level-access \
  --public-access-prevention --soft-delete-duration=0
```

`--soft-delete-duration=0`: a deleted copy is really deleted, so the data of a deleted account does not stay longer than the 7
copies.

**2. An account for the job**, which can only read the database secrets and use this bucket.

```bash
gcloud iam service-accounts create twobingo-backup --display-name="Twobingo backup"
for name in url username password; do
  gcloud secrets add-iam-policy-binding twobingo-db-$name --role=roles/secretmanager.secretAccessor \
    --member=serviceAccount:$ACCOUNT
done
gcloud storage buckets add-iam-policy-binding gs://$BUCKET --role=roles/storage.objectUser \
  --member=serviceAccount:$ACCOUNT
```

**3. The job.**

```bash
IMAGE=$REGION-docker.pkg.dev/$PROJECT_ID/twobingo/backup:$VERSION
docker build --platform linux/amd64 -t $IMAGE deploy/backup
docker push $IMAGE
sed "s/PROJECT_ID/$PROJECT_ID/; s/VERSION/$VERSION/" deploy/backup/job.yaml > /tmp/job.yaml
gcloud run jobs replace /tmp/job.yaml --region $REGION
```

**4. A first run, now.** The log must say `BACKUP OK`, and the list must show one file.

```bash
gcloud run jobs execute twobingo-backup --region $REGION --wait
gcloud storage ls -l gs://$BUCKET
```

**5. Every day at 4:00.**

```bash
gcloud run jobs add-iam-policy-binding twobingo-backup --region $REGION --role=roles/run.invoker \
  --member=serviceAccount:$ACCOUNT
gcloud scheduler jobs create http twobingo-backup --location $REGION --schedule="0 4 * * *" \
  --time-zone=Europe/Paris --http-method=POST --oauth-service-account-email=$ACCOUNT \
  --uri=https://run.googleapis.com/v2/projects/$PROJECT_ID/locations/$REGION/jobs/twobingo-backup:run
# try it: a second copy must appear after a minute
gcloud scheduler jobs run twobingo-backup --location $REGION
```

**6. An email when it fails.** In the Google Cloud console: Monitoring > Alerting > Create policy. Metric: Cloud Run Job >
Completed Executions, filter `result = failed`, threshold above 0, and your email as the notification channel.

This alert says nothing when the job does not start at all. **Once per month, look at the date of the last copy** with
`gcloud storage ls -l gs://$BUCKET`.

## Restore

Never restore over the current database: restore in a new one, check it, then switch.

1. In the Neon console, create a new empty database, for example `twobingo_restored`.
2. Restore the copy. The command asks for the password:

```bash
gcloud storage ls gs://$BUCKET
gcloud storage cp gs://$BUCKET/twobingo-<date>.dump .
read -rsp "Password: " PGPASSWORD; echo; export PGPASSWORD
docker run --rm -v "$PWD:/copy:ro" -e PGPASSWORD --entrypoint pg_restore $IMAGE \
  --exit-on-error --single-transaction --no-owner --no-acl \
  -d "postgresql://<user>@<host>/twobingo_restored?sslmode=require&channel_binding=require" /copy/twobingo-<date>.dump
unset PGPASSWORD
rm twobingo-<date>.dump
```

3. Check some rows in the SQL editor of Neon.
4. Give the new address to the backend, then deploy it again (step 3 of the hosting guide), so that it reads the new value:

```bash
printf '%s' 'jdbc:postgresql://<host>/twobingo_restored?sslmode=require&channelBinding=require' \
  | gcloud secrets versions add twobingo-db-url --data-file=-
```

**Do this once before opening the site to the public**, up to step 3, then delete `twobingo_restored`. A backup that was never
restored is not sure.

The same file can be restored in any PostgreSQL 18 or later: it is also the way to leave Neon.

## Good to know

- **Version**: `pg_dump` must not be older than the database. The image uses PostgreSQL 18, the default of Neon in December
  2026. With a newer database, change the first line of `deploy/backup/Dockerfile`.
- **Cost**: a run of some seconds per day and a few small files, about €0. It wakes the database for about 5 minutes per day,
  that is a small part of the free hours of Neon.
- **Same Google project**: a problem with the Google account would block the site and the copies. From time to time, download a
  copy and keep it somewhere safe.
