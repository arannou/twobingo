#!/bin/sh
# Copies the database to BACKUP_DIR, checks the copy, then keeps the last KEEP copies (TB-26).
# An old copy is deleted only after a new valid one: when the backup fails for days, the last good copies stay.
# Needs DB_URL (the JDBC address of the backend), DB_USERNAME and DB_PASSWORD.
set -eu
# a copy holds the hashes of the passwords: only for the owner
umask 077

: "${DB_URL:?}" "${DB_USERNAME:?}" "${DB_PASSWORD:?}"
BACKUP_DIR=${BACKUP_DIR:-/backups}
KEEP=${KEEP:-7}

fail() {
    echo "BACKUP FAILED: $1" >&2
    exit 1
}

case $KEEP in
    '' | *[!0-9]* | 0) fail "KEEP must be a number from 1" ;;
esac
# without this check, a missing bucket would write the copy in the container, which is then deleted
[ -d "$BACKUP_DIR" ] || fail "$BACKUP_DIR does not exist"

# same address as the backend, in the form that pg_dump reads
url=$(printf '%s' "${DB_URL#jdbc:}" | sed 's/channelBinding=/channel_binding=/')
export PGUSER="$DB_USERNAME" PGPASSWORD="$DB_PASSWORD" PGCONNECT_TIMEOUT=60

name=twobingo-$(date -u +%Y-%m-%dT%H-%M-%SZ).dump
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

pg_dump --format=custom --no-owner --no-acl --dbname="$url" --file="$work/$name" || fail "pg_dump"

# the copy can be read, and holds the data of each table
content=$(pg_restore --list "$work/$name") || fail "the copy cannot be read"
for table in useraccount grid cell participation databasechangelog; do
    printf '%s\n' "$content" | grep -q " TABLE DATA public $table " || fail "the table $table is missing"
done

cp "$work/$name" "$BACKUP_DIR/$name" || fail "the copy cannot be saved"
cmp -s "$work/$name" "$BACKUP_DIR/$name" || fail "the saved copy is not complete"

# the names start with the date: the last ones are the most recent
ls "$BACKUP_DIR" | grep '^twobingo-.*\.dump$' | sort -r | tail -n +$((KEEP + 1)) | while read -r old; do
    rm -f "$BACKUP_DIR/$old"
    echo "Deleted the old copy $old"
done

echo "BACKUP OK: $name ($(wc -c < "$BACKUP_DIR/$name") bytes)"
