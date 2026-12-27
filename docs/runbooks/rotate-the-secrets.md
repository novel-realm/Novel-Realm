# Rotate the secrets

This guide shows you how to replace each secret of the server's `.env` and of the GitHub repository, for instance after a leak or when someone who knew it leaves, and what each replacement breaks while it happens. [Configuration](../operations/configuration.md#set-in-env) describes what each variable does.

## Before you start

You need an SSH session on the server and, for the secrets of the release key, the clone on your machine with `gh` logged in as the owner. Take a backup first with `bash ~/novelrealm/tools/server/backup.sh`, since the database password is part of the rotation.

The containers read `.env` only when Compose creates them, so a new value reaches the API once the running release is deployed again. On the server, run the Deploy workflow with the tag of `~/novelrealm/.deployed`, or run the following command, which backs up, recreates the containers whose configuration changed and checks that the site answers:

```bash
bash ~/novelrealm/tools/server/deploy.sh "$(cat ~/novelrealm/.deployed)"
```

In the development stack, `mise stack:up` recreates the API with the values of `.env`, which `mise stack:restart-api` does not do. The following table sums up what each rotation costs:

| Secret | Where it lives | What the replacement breaks |
|---|---|---|
| `JWT_SECRET` | `.env` | Every session: each member signs in again on each device. |
| `DB_PASSWORD` | `.env` and the database | Nothing visible when both change together. |
| `FIREBASE_CREDENTIALS_BASE64` | `.env` and the Firebase project | Nothing, if the old key is deleted after the deployment. |
| `KLIPY_API_KEY` | `.env` and KLIPY | The GIF search, until the deployment. |
| `MODERATION_DISCORD_WEBHOOK` | `.env` and the Discord channel | The alerts of the moderation, until the deployment; the reports still wait in the admin space. |
| `CLOUDFLARE_TUNNEL_TOKEN` | `.env` and the Cloudflare dashboard | Access from outside, until the deployment. |
| `MAIL_PASSWORD` | `.env` and the Google account | The welcome emails, until the deployment; registrations still succeed. |
| `NOVELREALM_STORE_PASSWORD`, `NOVELREALM_KEY_PASSWORD` | GitHub and `~/.config/novelrealm/` | Nothing; the key itself cannot change. |

## Rotate the session key

To replace `JWT_SECRET`, follow these steps on the server:

1. Generate a key with `openssl rand -base64 48`.
2. Set it as `JWT_SECRET` in `~/novelrealm/.env`.
3. Deploy the running release again.

Every token signed with the old key is refused from then on, so every member is signed out on every device and signs in again. That is the point when a key leaked, and the reason to avoid it otherwise.

## Rotate the database password

PostgreSQL reads `DB_PASSWORD` only when it creates its data volume, so the password changes in the database first, then in `.env`:

1. Generate a password with `openssl rand -hex 24`.
2. From `~/novelrealm`, open psql in the container with `docker compose -p novelrealm exec postgres psql -U novelrealm -d novelrealm`.
3. Type `\password novelrealm`, enter the new password twice, then `\q`. The password never shows on a command line or in the history of the shell.
4. Set it as `DB_PASSWORD` in `~/novelrealm/.env`, and deploy the running release again at once.

Between steps 3 and 4, the API keeps its open connections, but a new connection fails, so keep that interval short. The backups and the migrations connect inside the container and need no password.

## Rotate the Firebase key

In the Firebase console, open Project settings, Service accounts, and generate a new private key. Encode it with `base64 -w0 <key>.json`, set the result as `FIREBASE_CREDENTIALS_BASE64` in `~/novelrealm/.env`, and deploy the running release again. Then delete the old key of the service account in the Google Cloud console, and delete the JSON file from your machine. Push notifications keep working throughout, since the API uses the old key until it restarts.

## Rotate the KLIPY key

On partner.klipy.com, create a key under API Keys, set it as `KLIPY_API_KEY` in `~/novelrealm/.env`, deploy the running release again, then delete the old key. The clients hide the GIF button when the API has no key, and a revoked key makes the GIF search fail until the deployment, so revoke the old key last.

## Rotate the Discord webhook

In Discord, open Edit channel, Integrations, Webhooks, delete the webhook, which stops its address at once, and create another one. Set its URL as `MODERATION_DISCORD_WEBHOOK` in `~/novelrealm/.env`, and deploy the running release again.

## Rotate the tunnel token

In the Cloudflare dashboard, under Zero Trust, Networks, Tunnels, open the tunnel of the API and refresh its token. Set the new token as `CLOUDFLARE_TUNNEL_TOKEN` in `~/novelrealm/.env` and deploy the running release again. The app cannot reach the API from outside the home network between the refresh and the deployment, so do both in one sitting, and check with `docker compose -p novelrealm --profile tunnel logs cloudflared`, from `~/novelrealm`, that the tunnel logs `Registered tunnel connection` again.

## Rotate the mail password

In the Google account that sends the mail, create an app password, set it as `MAIL_PASSWORD` in `~/novelrealm/.env`, deploy the running release again, then revoke the old app password. A welcome email that fails meanwhile is lost, and the registration it belongs to still succeeds.

## Rotate the passwords of the release key

The release key signs every release for good, and the passwords that protect it are the secrets of GitHub. To change them, follow these steps on your machine:

1. Change the password of the keystore with `keytool -storepasswd -keystore ~/.config/novelrealm/release.jks -storetype PKCS12`. A PKCS12 keystore has one password for the store and its key, so this changes both.
2. Write the new password in `~/.config/novelrealm/release.properties`, on the lines `novelrealm.storePassword` and `novelrealm.keyPassword`.
3. Run `mise release:setup`. It keeps the key, writes the lines of `local.properties` again and sends the four secrets to GitHub again.
4. Copy `~/.config/novelrealm/` off the machine again, replacing the former copy.

> [!CAUTION]
> The release key itself cannot be rotated. Android installs an update only when it carries the signature of the installed app, so a release signed with another key would make every member uninstall the app and lose the settings of their device.

## Check the rotation

After each deployment, `docker compose -p novelrealm ps` in `~/novelrealm` shows every service up, the app signs in and loads the library, and the feature that depends on the secret works again: a push notification, the GIF search, a message in the Discord channel, the API from outside the home network or a welcome email.
