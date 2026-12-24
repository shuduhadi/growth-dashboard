#!/usr/bin/env bash
# Sets a new password when you are locked out. Run it on the laptop, after deploy.sh.
set -euo pipefail

cd "$(dirname "$0")/.."
set -a
source .env
set +a
java -cp "$HOME/growth-app/classes:$HOME/growth-app/lib/*" dev.shudu.growth.ResetPassword
