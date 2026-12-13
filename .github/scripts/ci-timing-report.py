#!/usr/bin/env python3
"""Summarize CI queue waits and run times from the GitHub Actions API.

Usage: ci-timing-report.py [--days N] [--json PATH]

Reads GITHUB_REPOSITORY (owner/name) and GITHUB_TOKEN (or GH_TOKEN) from the
environment. Prints a Markdown report: per workflow job and event, how many
jobs ran, how long they waited for a runner, how long they ran, and the
slowest steps; plus busy minutes per runner label. Runners are grouped by
their labels, never by name, so the report carries no machine names.

Only completed jobs that got a runner count. Waits are created -> started,
run times started -> completed.
"""

import argparse
import datetime as dt
import json
import os
import statistics
import sys
import urllib.parse
import urllib.request
from collections import defaultdict

API = os.environ.get("GITHUB_API_URL", "https://api.github.com")


def get(path, params=None):
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    url = f"{API}{path}"
    if params:
        url += "?" + urllib.parse.urlencode(params)
    request = urllib.request.Request(url, headers={"Accept": "application/vnd.github+json"})
    if token:
        request.add_header("Authorization", f"Bearer {token}")
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.load(response)


def paged(path, key, params):
    page = 1
    while True:
        body = get(path, {**params, "per_page": 100, "page": page})
        items = body.get(key, [])
        yield from items
        if len(items) < 100:
            return
        page += 1


def when(value):
    return dt.datetime.fromisoformat(value.replace("Z", "+00:00")) if value else None


def minutes(start, end):
    return (end - start).total_seconds() / 60


def pct(values, q):
    ordered = sorted(values)
    return ordered[min(len(ordered) - 1, int(q * len(ordered)))]


def runner_pool(job):
    labels = [label for label in job.get("labels", []) if label != "self-hosted"]
    if "self-hosted" in job.get("labels", []):
        return "self-hosted: " + ",".join(sorted(labels))
    return "hosted: " + ",".join(sorted(labels))


def collect(repo, days):
    since = (dt.datetime.now(dt.timezone.utc) - dt.timedelta(days=days)).strftime("%Y-%m-%dT%H:%M:%SZ")
    jobs = []
    for run in paged(f"/repos/{repo}/actions/runs", "workflow_runs", {"created": f">={since}", "status": "completed"}):
        for attempt in range(1, run.get("run_attempt", 1) + 1):
            for job in paged(f"/repos/{repo}/actions/runs/{run['id']}/attempts/{attempt}/jobs", "jobs", {}):
                started, completed = when(job.get("started_at")), when(job.get("completed_at"))
                created = when(job.get("created_at"))
                if not (started and completed and created) or not job.get("runner_name"):
                    continue
                jobs.append({
                    "workflow": run["name"],
                    "event": run["event"],
                    "job": job["name"],
                    "conclusion": job.get("conclusion"),
                    "pool": runner_pool(job),
                    "wait": max(0.0, minutes(created, started)),
                    "run": max(0.0, minutes(started, completed)),
                    "steps": {
                        step["name"]: minutes(when(step["started_at"]), when(step["completed_at"]))
                        for step in job.get("steps", [])
                        if step.get("started_at") and step.get("completed_at") and step.get("conclusion") == "success"
                    },
                })
    return jobs


def report(jobs, days):
    lines = [f"# CI timing, last {days} days", "", f"{len(jobs)} completed jobs that got a runner.", ""]

    busy = defaultdict(float)
    for job in jobs:
        busy[job["pool"]] += job["run"]
    lines += ["## Busy time per runner pool", "", "| Pool | Busy hours | Per week |", "|---|---:|---:|"]
    for pool, total in sorted(busy.items(), key=lambda kv: -kv[1]):
        lines.append(f"| {pool} | {total / 60:.1f} | {total / 60 * 7 / days:.1f} |")

    groups = defaultdict(list)
    for job in jobs:
        groups[(job["workflow"], job["job"], job["event"])].append(job)
    lines += [
        "",
        "## Jobs (minutes)",
        "",
        "| Workflow / job | Event | Jobs | Failed | Wait p50 | Wait p90 | Run p50 | Run p90 | Runner min / week |",
        "|---|---|---:|---:|---:|---:|---:|---:|---:|",
    ]
    for (workflow, name, event), items in sorted(groups.items(), key=lambda kv: -sum(j["run"] for j in kv[1])):
        waits = [j["wait"] for j in items]
        runs = [j["run"] for j in items]
        failed = sum(1 for j in items if j["conclusion"] not in ("success", "skipped"))
        lines.append(
            f"| {workflow} / {name} | {event} | {len(items)} | {failed} | {statistics.median(waits):.1f} | "
            f"{pct(waits, 0.9):.1f} | {statistics.median(runs):.1f} | {pct(runs, 0.9):.1f} | "
            f"{sum(runs) * 7 / days:.0f} |"
        )

    lines += ["", "## Slowest steps of successful jobs (median minutes, steps over 0.5)", ""]
    for (workflow, name, event), items in sorted(groups.items(), key=lambda kv: -sum(j["run"] for j in kv[1]))[:8]:
        steps = defaultdict(list)
        for job in items:
            if job["conclusion"] == "success":
                for step, value in job["steps"].items():
                    steps[step].append(value)
        slow = [(statistics.median(v), s) for s, v in steps.items() if statistics.median(v) >= 0.5]
        if slow:
            lines.append(f"**{workflow} / {name} ({event})**: " + "; ".join(f"{s} {m:.1f}" for m, s in sorted(slow, reverse=True)))
            lines.append("")
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--days", type=int, default=7)
    parser.add_argument("--json", help="also write the raw job list here")
    args = parser.parse_args()
    repo = os.environ.get("GITHUB_REPOSITORY")
    if not repo:
        sys.exit("GITHUB_REPOSITORY is not set")
    jobs = collect(repo, args.days)
    if args.json:
        with open(args.json, "w") as handle:
            json.dump(jobs, handle)
    sys.stdout.write(report(jobs, args.days))


if __name__ == "__main__":
    main()
