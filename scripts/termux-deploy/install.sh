#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail
umask 077
# Use the owner account saved by gh, rather than stale supervisor credentials.
unset GH_TOKEN GITHUB_TOKEN GH_ENTERPRISE_TOKEN GITHUB_ENTERPRISE_TOKEN GH_HOST
: "${PREFIX:?Run this installer inside Termux}"
: "${HOME:?Missing Termux home}"
# The caller pins this script and worker to the SAME reviewed Git commit.
revision=${1:?A pinned installer commit is required}
[[ "$revision" =~ ^[0-9a-f]{40}$ ]] || { echo 'Invalid commit'; exit 1; }
repo=J3R0M3FXM/TenseiGram-Plugins
if ! command -v python >/dev/null || ! command -v git >/dev/null || ! command -v gh >/dev/null || ! command -v sv >/dev/null; then
  pkg install -y python git gh termux-services
fi
command -v npm >/dev/null || { echo 'Install nodejs-lts in Termux first.'; exit 1; }
gh auth status --hostname github.com >/dev/null 2>&1 || gh auth login --hostname github.com
for project in Prime-TGCloud-Sandbox Prime-TGCloud-Checkout; do
  [[ -d "$HOME/$project" ]] || { echo "Missing project: $HOME/$project"; exit 1; }
done
agent_dir="$HOME/.local/share/prime-tgcloud-deploy"
mkdir -p "$agent_dir" "$HOME/.local/state/prime-tgcloud-deploy"
chmod 700 "$agent_dir" "$HOME/.local/state/prime-tgcloud-deploy"
agent_file=$(mktemp "$agent_dir/agent.XXXXXX")
trap 'rm -f "$agent_file"' EXIT
gh api --hostname github.com \
  "repos/$repo/contents/scripts/termux-deploy/agent.py?ref=$revision" \
  --jq .content | base64 --decode > "$agent_file"
python -m py_compile "$agent_file"
service="$PREFIX/var/service/prime-tgcloud-deploy"
mkdir -p "$service"
# Keep the supervised service stopped while installing the pinned worker.
touch "$service/down"
sv down "$service" >/dev/null 2>&1 || true
if [[ -f "$agent_dir/agent.py" ]]; then cp -p "$agent_dir/agent.py" "$agent_dir/agent.previous.py"; fi
mv "$agent_file" "$agent_dir/agent.py"
chmod 600 "$agent_dir/agent.py"
python - "$service/run" "$PREFIX" "$agent_dir/agent.py" "$HOME" <<'PY'
import shlex,sys
from pathlib import Path
p,prefix,agent,home=sys.argv[1:]
q=shlex.quote
Path(p).write_text('#!'+prefix+'/bin/sh\n'+'export PATH='+q(prefix+'/bin')+':"$PATH"\nexport HOME='+q(home)+'\nunset GH_TOKEN GITHUB_TOKEN GH_ENTERPRISE_TOKEN GITHUB_ENTERPRISE_TOKEN GH_HOST\nexec '+q(prefix+'/bin/python')+' '+q(agent)+' >>'+q(home+'/.local/state/prime-tgcloud-deploy/service.log')+' 2>&1\n')
PY
chmod 700 "$service/run"
printf '%s\n' "$revision" > "$agent_dir/installer-commit"
# termux-services starts runsvdir from this package profile script.
if [[ -f "$PREFIX/etc/profile.d/start-services.sh" ]]; then
  source "$PREFIX/etc/profile.d/start-services.sh"
fi
rm -f "$service/down"
for attempt in {1..15}; do
  [[ -p "$service/supervise/ok" ]] && break
  sleep 1
done
sv -w 15 up "$service"
sv status "$service"
echo 'Termux deployment service started. Live deployment is not proven until a release succeeds.'
echo 'Status: ~/.local/state/prime-tgcloud-deploy/status.json'
echo 'Phone must remain online with Termux allowed to run in the background.'
