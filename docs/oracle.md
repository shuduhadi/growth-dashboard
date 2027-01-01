# Running it on Oracle Cloud

The app runs on a small server that never sleeps, at a public web address with HTTPS. Anyone can find the login page, so use a long password.

## 1. The server

1. Sign up at oracle.com/cloud/free. It asks for a bank card. Pick your home region carefully, because it can't be changed.
2. Create a compute instance: image Ubuntu 24.04, shape VM.Standard.A1.Flex with 1 OCPU and 6 GB (within Always Free). If it says it is out of capacity, try again later. Save the SSH key it gives you.
3. Connect: `ssh -i your-key.key ubuntu@<public-ip>`

Oracle may take back a free server that sits almost unused for 7 days. Keep your nightly backups on.

## 2. Install

```bash
sudo apt update && sudo apt install -y openjdk-21-jdk maven postgresql git age
sudo timedatectl set-timezone Africa/Johannesburg
sudo apt install -y caddy iptables-persistent
git clone https://github.com/shuduhadi/growth-dashboard ~/growth-dashboard
sudo -u postgres createuser --pwprompt growth
sudo -u postgres createdb -O growth growth_dashboard
```

## 3. Settings

On the laptop, copy your settings over (with your key): `scp -i your-key.key ~/growth-dashboard/.env ubuntu@<public-ip>:growth-dashboard/.env`

On the server, set `DB_PASSWORD` in `.env` to the one you just chose, then run `chmod 600 ~/growth-dashboard/.env`.

## 4. Start it

Create `~/.config/systemd/user/growth.service`:

```ini
[Unit]
Description=Growth dashboard

[Service]
EnvironmentFile=%h/growth-dashboard/.env
ExecStart=/usr/bin/java -cp "%h/growth-app/classes:%h/growth-app/lib/*" dev.shudu.growth.App
Restart=on-failure

[Install]
WantedBy=default.target
```

```bash
sudo loginctl enable-linger $USER
systemctl --user daemon-reload
systemctl --user enable growth.service
cd ~/growth-dashboard && ./scripts/deploy.sh
```

## 5. Web address and HTTPS

1. Get a name that points to the server's public IP: a domain you own, or a free one from duckdns.org.
2. In Oracle, open the subnet's security list and add ingress rules for TCP ports 80 and 443 from 0.0.0.0/0. Never open 7070 or 5432.
3. Open the same ports on the server itself:

```bash
sudo iptables -I INPUT -p tcp -m multiport --dports 80,443 -j ACCEPT
sudo netfilter-persistent save
```

4. Replace everything in `/etc/caddy/Caddyfile` with this, using your name:

```
yourname.duckdns.org {
    reverse_proxy localhost:7070
}
```

5. `sudo systemctl restart caddy`. It gets the HTTPS certificate by itself.
6. Add `APP_URL=https://yourname.duckdns.org` to `.env`, then `systemctl --user restart growth.service`.

## 6. Move your data

On the laptop, stop the app first so nothing new is written there:

```bash
systemctl --user stop growth.service
pg_dump --format=custom -h localhost -U growth growth_dashboard > /tmp/growth.dump
scp -i your-key.key /tmp/growth.dump ubuntu@<public-ip>:
rm /tmp/growth.dump
```

On the server. This replaces whatever is in the server's database:

```bash
systemctl --user stop growth.service
pg_restore --clean --if-exists --no-owner -h localhost -U growth -d growth_dashboard ~/growth.dump
rm ~/growth.dump
systemctl --user start growth.service
```

Check your entries are there. Then keep the laptop copy off: `systemctl --user disable growth.service`

## 7. Sign in with Google

1. At console.cloud.google.com, create a project and set up the OAuth consent screen (External). Under Audience, press **Publish app**, so that people you invite can sign in too. The app only asks for an email address.
2. Under Clients, create a **Web application** client. Authorised redirect URI: your web address followed by `/google/callback`.
3. Add to `.env` on the server, then `systemctl --user restart growth.service`:

```
GOOGLE_CLIENT_ID=...
GOOGLE_CLIENT_SECRET=...
GOOGLE_ALLOWED_EMAIL=you@gmail.com
```

That email opens your account. Your password still works too. Anyone else needs an invite link from **Invite people** in the menu.

## 8. Backups

`scripts/backup.sh` pushes to your private backup repository. On the server, clone that repository to `~/growth-backups`, give the server permission to push to it (a deploy key with write access), then run `crontab -e` and add:

```
0 21 * * * $HOME/growth-dashboard/scripts/backup.sh
```

Keep the server updated: `sudo apt update && sudo apt upgrade` now and then.

Each backup also holds `data-key.age`, a locked copy of `DATA_KEY`. To restore on a new server, put that key in `.env` before starting the app. On the machine with your backup key:

```bash
age --decrypt --identity growth-backup-key.txt data-key.age
```
