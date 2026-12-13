# PRIME TGCloud Termux release service

One-time installation on the owner's phone enables a supervised worker. It polls the private
`J3R0M3FXM/TenseiGram-Plugins` repository every 60 seconds for an explicitly published release
on `deploy/tgcloud-validated`. No inbound SSH port or arbitrary remote shell is opened.
TGCloud credentials stay in the existing Checkout project and are read only by its CLI.
GitHub CLI uses the phone's existing GitHub login.

Expected worktrees:

- `$HOME/Prime-TGCloud-Sandbox`
- `$HOME/Prime-TGCloud-Checkout`

Both must be clean, share their Git repository, and start at the same reviewed commit.
An installer receipt alone does not prove TGCloud access or a live deployment. The agent publishes
`PRIME_TERMUX_DEPLOY_STATUS` as a private repository Actions variable. It includes operational
state, worktree commit IDs/clean status, release ID and sanitized errors; never credentials,
raw CLI output, customer records, or the owner's shell history.

## Installation

Fetch `install.sh` from a pinned commit with `gh api` and execute it with that same commit as
its first argument. It downloads the corresponding worker, installs Python/runit if necessary,
and starts `prime-tgcloud-deploy` through `termux-services`. It does not publish an app release.
GitHub login may be needed once. The installed TGCloud CLI must be available through the offline
npm command already used in the owner's Termux history. Existing local work, divergent branches,
wrong bot identity and missing CLI credentials block deployment and are reported.

Termux must remain online and allowed to run in the background. Services restart when Termux's
service supervisor starts; reboot startup also requires the separately installed Termux:Boot app.
No boot app, battery exemption, wake lock or Android permission is silently installed/enabled.

Local status: `~/.local/state/prime-tgcloud-deploy/status.json`.
Local log: `~/.local/state/prime-tgcloud-deploy/service.log`.
Stop: `sv down "$PREFIX/var/service/prime-tgcloud-deploy"`.
Disable: create `$PREFIX/var/service/prime-tgcloud-deploy/down`, then stop it.

## Release contract

The release branch must have an independent, minimal tree (no Android source tree or workflows):

```
manifest.json
source/app/...                 # reviewed source changes only
source/tgcloud/lib/...          # explicit backend changes, if required
source/tgcloud/endpoints/...
source/tgcloud/tasks/...
dist/index.html
dist/assets/...
```

The controller authors and publishes this branch only after review/validation. Its commit is an
immutable job ID. The agent validates the complete archive, source baseline hashes, asset hashes
and expected app before mutating worktrees. The manifest has this form:

```json
{
  "version": 1,
  "appId": "app8830494959",
  "baseCommit": "<40-character current worktree Git commit>",
  "sources": {
    "app/example.tsx": {
      "before": "<SHA-256 of the current file; null for a new file>",
      "sha256": "<SHA-256 of source/app/example.tsx>"
    }
  },
  "assets": {
    "index.html": "<SHA-256 of dist/index.html>",
    "assets/example.js": "<SHA-256 of dist/assets/example.js>"
  }
}
```

The phone applies only reviewed source files in Sandbox, runs its existing
`npm run validate:miniapp`, and requires the resulting dist bytes to exactly match the reviewed
asset manifest. It commits only those source paths, fast-forwards Checkout to that same commit,
and copies the exact independent dist. It then runs targeted `tgcloud push dist/` plus explicitly
changed backend files in one batch. It never runs `migrate`, uses `--force`, deploys schema/handlers,
or mirrors/deletes the whole backend. Schema, schedule, deletion, dependency-install and handler
changes need a separately designed release scope rather than being silently inferred.

Successful job IDs are recorded, preventing redeployment/rebuild of an unchanged job. An interrupted
push retries the exact already-validated release, rechecking app identity, commit and assets first.
Preparation/validation failures preserve work and recovery files instead of discarding local edits.
Those failures block later jobs until reconciled; they do not claim deployment success.

After deployment, the next release must use the current worktree commit from the status variable.
That commit may exist only on the phone; source `before` hashes are also mandatory. Never substitute
an old public Prime-Commercial main branch for the owner's current worktrees.

Tests use temporary local Git worktrees and a fake CLI, never the live bot or customer data.
Run `python3 -m unittest discover -s tests -p test_termux_deploy.py -v` and
`bash -n scripts/termux-deploy/install.sh`.
