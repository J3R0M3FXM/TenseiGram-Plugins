# PRIME TGCloud Termux release service

One-time installation on the owner's phone enables a supervised worker. It polls the private
`J3R0M3FXM/TenseiGram-Plugins` repository every 60 seconds for an explicitly published release
on `deploy/tgcloud-validated`. No inbound SSH port or arbitrary remote shell is opened.
TGCloud credentials stay in the existing Checkout project and are read only by its CLI.
GitHub CLI uses the phone's existing GitHub login.

Expected worktrees:

- `$HOME/Prime-TGCloud-Sandbox`
- `$HOME/Prime-TGCloud-Checkout`

Both must be clean and share their Git repository. Identical tracked file trees with different
commit histories are aligned automatically without changing files or dropping either history.
Different source contents remain blocked and their filenames are reported for review.
An installer receipt alone does not prove TGCloud access or a live deployment. The agent publishes
`PRIME_TERMUX_DEPLOY_STATUS` as a private repository Actions variable. It includes operational
state, worktree commit/tree IDs and clean status, differing filenames, release ID and sanitized errors; never credentials,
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

## Worker maintenance

After this worker version is installed, its code can be updated without another Termux copy/paste.
The controller sets the private repository variable `PRIME_TERMUX_AGENT_UPDATE` to a reviewed
manifest: `{"version":1,"commit":"<40-hex pinned commit>","sha256":"<64-hex worker file hash>"}`.
The worker accepts only its fixed repository and worker path, verifies the complete downloaded
file hash and Python syntax, saves the prior code locally, atomically replaces itself, and restarts.
No update occurs when the variable is absent or the file is already current. A bad manifest/hash
blocks replacement. The manifest and commit must be reviewed by the repository owner/controller;
this uses the same private repository trust boundary as publishing an approved application release.
The original bootstrap worker did not have this maintenance hook and needs one installer refresh.

## Owner-requested equalizer removal (2026-12-13)

The owner explicitly requested removing the abandoned equalizer files. One preflight maintenance
step removes only `equalizer-android/` and `.github/workflows/build-equalizer-apk.yml` from the two
active worktrees, commits tracked removals, and preserves both histories. It moves the exact
paths (including ignored equalizer build files) into the agent's external local recovery directory.
A receipt prevents repeating this operation. Other app files, workflows, credentials and live
TGCloud assets are untouched. The usual identical-tree history alignment runs afterward.

The first successful preflight also runs one authenticated `tgcloud fetch` in Checkout to verify
actual TGCloud API access. This reads cloud state and refreshes the CLI's private snapshot; it does
not deploy code or migrate data. A local receipt avoids repeating this setup-time fetch on every
release/poll. The status variable distinguishes this verified read from a merely saved login.

## Scoped review and failed-validation recovery

Source review exports only explicitly allowed tracked application files to private Git blobs. A frontend inventory contains hashes and sizes of tracked build inputs, excluding API routes and hidden state. The controller uses these hashes to reconstruct the current normal frontend rather than deploying an older repository snapshot or native APK asset base.

A failed validation never promotes or pushes the candidate. The owner/controller can request recovery through `PRIME_TERMUX_RECOVERY_REQUEST` with version 1, the exact failed release ID and its base commit. Recovery accepts only the validation phase, unchanged base commits, a clean Checkout, no staged or unrelated edits, and exact hashes for every failed candidate file. It archives the failed source/build, restores only those known files and the previous build, and retains a recovery receipt. Unknown edits remain blocked and preserved. After recovery the worker reviews the current release branch again and reruns the full existing gate.

## Module-cap-safe price deployment

The validated source keeps the price writer as a reusable library. To stay within the app's remote module cap, deployment creates a private temporary backend workspace, inlines that exact function into the existing Products endpoint, and omits only the new helper module from the target list. It syntax-checks the bundled endpoint and reruns the real SQLite price regression through the endpoint's Admin gate. Static asset hashes remain identical. The temporary workspace links to the existing CLI state without copying or reading credentials, and its cleanup leaves the validated Checkout source unchanged. This packaging step neither deletes remote modules nor changes schemas or schedules.

## Private backend releases with divergent Sandbox work

The owner-approved private backend repository is `J3R0M3FXM/PRIME-TGCloud-Backend`.
Source review may explicitly target that repository; the worker verifies `private: true`
before writing any source blob. Public-repository review remains hash-only.

`PRIME_TERMUX_BACKEND_RELEASE` pins a version-1 request containing that repository and
an immutable release commit. Its manifest must explicitly set `isolatedValidation: true`
and `preservedSandboxCommit` as well as the exact Checkout `baseCommit`. Source before
hashes must match both worktrees. The complete existing validation runs in a detached
Checkout-based local worktree. Only validated release source paths are committed to
Sandbox; unrelated Sandbox work stays there. Checkout fast-forwards only to the isolated
validated commit and receives its exact assets. Push retries retain both expected commits
and cannot rebuild or publish another source version. Interrupted preparation is retained
for inspection; it does not silently reset files or merge unrelated work.
