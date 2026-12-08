#!/usr/bin/env python3
"""Read-only per-run runner time; does not start workflows or query billing."""
import datetime as dt
import json
import subprocess

REPO = 'J3R0M3FXM/TenseiGram-Plugins'


def api(path):
    return json.loads(subprocess.check_output(['gh', 'api', path]))


def pages(path, key):
    page = 1
    while True:
        data = api(f'{path}{"&" if "?" in path else "?"}per_page=100&page={page}')
        yield from data[key]
        if len(data[key]) < 100:
            break
        page += 1


def main():
    total = 0.0
    now = dt.datetime.now(dt.timezone.utc)
    for run in pages(f'repos/{REPO}/actions/runs', 'workflow_runs'):
        seconds = 0.0
        for job in pages(f'repos/{REPO}/actions/runs/{run["id"]}/jobs?filter=all', 'jobs'):
            if not job.get('started_at'):
                continue
            start = dt.datetime.fromisoformat(job['started_at'].replace('Z', '+00:00'))
            end = dt.datetime.fromisoformat(job['completed_at'].replace('Z', '+00:00')) if job.get('completed_at') else now
            seconds += max(0, (end - start).total_seconds())
        total += seconds
        state = run['conclusion'] or run['status']
        print(f'{run["id"]}: {seconds / 3600:.4f} hours ({state})')
    print(f'Total observed runner time: {total / 3600:.4f} hours')
    print('Running durations are provisional. This is project runner time, not account-wide billable usage.')


if __name__ == '__main__':
    main()
