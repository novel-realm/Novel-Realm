# Set up the deployment

This guide shows you how to set up GitHub and a server once, so that the Release workflow can sign the app and the server deploys each release on its own. Both commands it uses can be run again at will: each step keeps what it finds and only adds what is missing, so running them again also brings an older setup up to date. [Releases and deployment](../operations/deployment.md) explains what the pieces do once they are in place.

## Before you start

You need the following on your own machine and on the server:

- A clone of the repository on your machine, with the tools of `mise.toml` installed by `mise install`, since the release key is created with the `keytool` of its JDK.
- The GitHub CLI logged in with the account that owns the repository: `gh auth status` names it.
- A Linux server with Docker Engine and its Compose plugin, git, curl, openssl, sha256sum and cron.
- On the server, a user in the `docker` group who can run `sudo` without a password, which the service of the runner needs, for instance through a file under `/etc/sudoers.d/`.
- An SSH host for that user in the `~/.ssh/config` of your machine.
- If you want them, the Cloudflare tunnel token, the mail account and the Discord webhook that [Configuration](../operations/configuration.md#set-in-env) describes.

## Set up GitHub

Run these steps once per repository, from the clone on your machine:

1. Run `mise release:setup`. It creates the release key of the app in `~/.config/novelrealm/`, with random passwords that are never printed, points `apps/mobile/local.properties` at it, sends the four secrets `NOVELREALM_STORE_BASE64`, `NOVELREALM_STORE_PASSWORD`, `NOVELREALM_KEY_ALIAS` and `NOVELREALM_KEY_PASSWORD` to GitHub, and sets the Actions settings of the repository.
2. Read its last lines. You should see `Release key: created` (or `kept` on a later run), `Secrets: the release key of the app`, and `Actions: read-only token, every outside pull request waits for approval`.
3. Copy `~/.config/novelrealm/` off the machine, to a password manager or an encrypted drive.

> [!CAUTION]
> Android installs an update only when it carries the signature of the installed app. Without the key of `~/.config/novelrealm/`, no release ever installs over the app again, and every member has to uninstall it.

The Actions settings make the token of the workflows read-only by default and make every pull request from outside the repository wait for the owner's approval before a workflow runs. [Continuous integration](../operations/ci.md#what-the-owner-sets-on-github) lists the other settings the owner sets on GitHub.

## Install the server

Run these steps from the clone on your machine, with `gh` still logged in as the owner:

1. Run `mise server:install <host>`, where `<host>` is the SSH host of the server. Over SSH, it clones the repository into `~/novelrealm`, or the folder that `--dir` names, and runs `tools/server/setup.sh` there with a token that registers the runner. The token travels through the standard input of SSH, never on a command line.
2. Read what it prints. On a first run you should see `.env: written from .env.example`, `Runner: registered and started` with the folder `~/actions-runner-novelrealm`, `Backup: every day at 03:17`, and `Set up:` followed by the folder of the deployment.
3. On the server, edit `~/novelrealm/.env`. The script wrote it from `.env.example` with a random `JWT_SECRET` and `DB_PASSWORD`, the site on port 80, and the API and the database reachable from the server alone. Fill in `FRONTEND_URL`, `CLOUDFLARE_TUNNEL_TOKEN` and the mail account, and the optional keys you use.
4. Deploy a release. If a release exists, run `bash ~/novelrealm/tools/server/deploy.sh <tag>` on the server with its tag, such as `v1.5.0`; otherwise [Publish a release](publish-a-release.md), and its last job deploys it here. You should see `Deployed <tag>.` at the end.

The setup script refuses to go on when a tool is missing or the user is not in the `docker` group, and says what to install. To start from the `.env` of a former server or clone instead of `.env.example`, pass `--env-from <file>` with a path on the server; [Move to a new server](move-to-a-new-server.md) does that. On later runs the script keeps the `.env` and adds only the keys of `.env.example` it lacks.

> [!WARNING]
> The runner runs as a user of the `docker` group, which amounts to root on the server, and the repository is public. A workflow of a pull request from a fork could target the runner, which is why `mise release:setup` makes every outside pull request wait for approval: never approve the run of a pull request whose `.github/` you have not read.

## Check the setup

On GitHub, Settings, Actions, Runners lists a runner named `novelrealm-<hostname of the server>` with the label `novelrealm`, idle between deployments. On the server, `crontab -l` shows the backup line marked `# novelrealm-backup`, and `cat ~/novelrealm/.deployed` names the release that runs once the first deployment succeeded.
