#!/usr/bin/env bash
# Saves an encrypted copy of the database to a private GitHub repo.
set -euo pipefail

cd "$(dirname "$0")/.."
set -a; source .env; set +a

folder="$HOME/growth-backups"
file="growth-$(date +%F).dump.age"
part="/tmp/$file.part"

# If anything goes wrong, clean up and show a message on the desktop
trap 'rm -f "$part"; notify-send "Growth backup failed" "Run scripts/backup.sh to see why" || true' ERR

# Lock the data before it is ever written to disk
PGPASSWORD="$DB_PASSWORD" pg_dump --format=custom -h localhost -U "$DB_USER" growth_dashboard \
  | age --encrypt --recipient "$BACKUP_PUBLIC_KEY" --output "$part"
mv "$part" "$folder/$file"

# The entries in the backup are scrambled, so they are no use without this key. It is locked the same way.
if [ -n "${DATA_KEY:-}" ]; then
  printf '%s' "$DATA_KEY" | age --encrypt --recipient "$BACKUP_PUBLIC_KEY" --output "$part"
  mv "$part" "$folder/data-key.age"
fi

cd "$folder"
git add "$file"
if [ -f data-key.age ]; then git add data-key.age; fi
git commit --quiet -m "Backup $(date +%F)"
git push --quiet

echo "Backed up $file"
