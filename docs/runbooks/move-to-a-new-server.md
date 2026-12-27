# Move to a new server

This guide shows you how to move the deployment, its data and its runner from one server to another. The new server takes the `.env` of the old one, so it keeps its secrets, its database password and its tunnel, and the members notice nothing but the downtime of the move. [Releases and deployment](../operations/deployment.md#the-deployment) describes what runs on a server.

## Before you start

The new server is prepared as [Set up the deployment](set-up-the-deployment.md#before-you-start) describes: the tools, a user of the `docker` group with password-less `sudo`, and an SSH host in the `~/.ssh/config` of your machine. The old server is still reachable, and `gh` on your machine is logged in as the owner. In the commands below, `<old-host>` and `<new-host>` are the SSH hosts of the two servers.

## Move the deployment

To move the deployment, follow these steps in order:

1. On the old server, note the running release with `cat ~/novelrealm/.deployed`, then take a last backup with `bash ~/novelrealm/tools/server/backup.sh` and note the stamp of the files it prints.
2. On the old server, stop the stack, tunnel included, with `docker compose -p novelrealm --profile tunnel down` from `~/novelrealm`: both servers would otherwise serve the same tunnel.
3. Remove the runner of the old server. On GitHub, open Settings, Actions, Runners, choose the runner of the old server and Remove, which shows a removal token. Then, in `~/actions-runner-novelrealm` on the old server, run `sudo ./svc.sh stop`, `sudo ./svc.sh uninstall` and `./config.sh remove --token <token>`, so that the deployments go to the new server alone.
4. Copy the `.env` and the last backup through your machine. Run `scp <old-host>:novelrealm/.env old.env` and `scp "<old-host>:novelrealm/db/backups/*_<stamp>*" .`, then send the `.env` with `scp old.env <new-host>:old.env`.
5. From the clone on your machine, run `mise server:install <new-host> --env-from old.env`. The path is read on the new server, from the home folder of its user. You should see `.env: copied from old.env`, then the runner and the backup lines.
6. Send the backup into the deployment with `scp novelrealm_<stamp>.dump uploads_<stamp>.tar.gz <new-host>:novelrealm/db/backups/`, and delete the copies of `old.env` on your machine and in the home folder of the new server.
7. Deploy the release that ran on the old server: run the Deploy workflow with its tag, or `bash ~/novelrealm/tools/server/deploy.sh <tag>` on the new server. You should see `Deployed <tag>.`
8. Restore the database and the uploads of the backup on the new server, as [Restore a backup](restore-a-backup.md) describes.

When the new server has another address on the local network, set `FRONTEND_URL` in its `~/novelrealm/.env` and deploy again, so that the links of the emails and of the alerts point to it. The tunnel needs nothing: it follows its token to whichever server runs it.

## Check the move

On GitHub, Settings, Actions, Runners lists the runner of the new server alone. The app reaches the API through the tunnel, and an account of the backup finds its library and its images. Once you have checked, the old server holds nothing that the new one lacks, apart from its older backups, which you can copy as [Restore a backup](restore-a-backup.md#copy-the-backups-off-the-server) shows.
