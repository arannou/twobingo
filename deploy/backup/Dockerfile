# Daily backup of the database (TB-26), run as a Cloud Run job. See docs/technical/backup.md
# Build: docker build -t twobingo-db-backup deploy/backup
# pg_dump must not be older than the server: Neon creates PostgreSQL 18 databases (December 2026).
FROM postgres:18-alpine
COPY backup.sh /backup.sh
ENTRYPOINT ["/backup.sh"]
