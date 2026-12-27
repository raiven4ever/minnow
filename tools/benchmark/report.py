"""Paired launch-level analysis. No cross-metric or cross-platform averaging."""
import math
import random
import statistics as stats

import baseline

METRICS = ("startup_ms", "navigation_p95_ms", "board_p95_ms", "library_ms", "rss_mib", "idle_cpu_pct")
MIN_PAIRS = 10
MIN_EVENTS = 20


def percentile(values, fraction):
    return sorted(values)[max(0, math.ceil(len(values) * fraction) - 1)]


def summarize(values):
    mean = stats.fmean(values)
    sd = stats.stdev(values) if len(values) > 1 else None
    return dict(n=len(values), mean=mean, median=stats.median(values), stdev=sd,
                variance=sd**2 if sd is not None else None,
                cv_pct=100 * sd / mean if mean and sd is not None else None)


def assess(pairs, complete, rng):
    if not pairs:
        return {"status": "inconclusive", "reason": "no paired observations"}
    base, current = zip(*pairs)
    differences = [b - a for a, b in pairs]
    delta = stats.fmean(differences)
    draws = [stats.fmean(rng.choices(differences, k=len(pairs))) for _ in range(10000)]
    lo, hi = percentile(draws, .025), percentile(draws, .975)
    row = dict(reference=summarize(base), rewrite=summarize(current), delta=delta,
               delta_pct=100 * delta / stats.fmean(base) if stats.fmean(base) else None,
               paired_delta_ci95=[lo, hi], status="inconclusive")
    if not complete or len(pairs) < MIN_PAIRS:
        row["reason"] = "insufficient or missing paired measurements"
    elif lo > 0:
        row["status"] = "regression"
    elif hi <= 0 and lo < 0:
        row["status"] = "pass"
    else:
        row["reason"] = "interval overlaps zero or no measurable variation from zero"
    return row


def verdict(rows):
    statuses = [row["status"] for row in rows]
    if "regression" in statuses:
        return "regression"
    return "pass" if statuses and all(s == "pass" for s in statuses) else "inconclusive"


def analyze(data):
    rng = random.Random(601)
    results = {}
    for platform in ("windows", "android"):
        runs = data.get(platform, {})
        result = results[platform] = {"metrics": {}}
        if not runs.get("verified"):
            result["unavailable"] = runs.get("error") or data.get("error") or "Missing or unverified run"
        for metric in METRICS:
            pairs = []
            valid = (runs.get("verified") is True and not runs.get("error")
                     and data.get("reference_commit") == baseline.COMMIT
                     and data.get("fixture", {}).get("games") == 1000
                     and len(runs.get("pairs", [])) == data["requested_pairs"])
            for pair in runs.get("pairs", []):
                values = []
                for key in ("reference", "rewrite"):
                    run = pair.get(key, {})
                    valid &= run.get("done") is True and "error" not in run
                    if metric in ("idle_cpu_pct", "rss_mib"):
                        valid &= ("resource_error" not in run and bool(run.get("before"))
                                  and bool(run.get("after")))
                        if platform == "windows" and key == "rewrite":
                            valid &= all(any(p["name"].lower() == "lute.exe" for p in run.get(k, []))
                                         for k in ("before", "after"))
                    sample = run.get(metric)
                    if "_p95_" in metric:
                        events = run.get(metric.replace("_p95", ""), [])
                        sample = None
                        if events and all(type(t) in (int, float) and math.isfinite(t) and t > 0 for t in events):
                            sample = percentile(events, .95)
                        valid &= len(events) == data["events"] and len(events) >= MIN_EVENTS
                    numeric = type(sample) in (int, float) and math.isfinite(sample)
                    if numeric and (sample > 0 or (metric == "idle_cpu_pct" and sample == 0)):
                        values.append(sample)
                        if metric == "idle_cpu_pct" and run.get("idle_seconds", 0) < 10:
                            valid = False
                if len(values) == 2:
                    pairs.append(values)
            valid &= len(pairs) == data["requested_pairs"]
            result["metrics"][metric] = assess(pairs, valid, rng)
        result["status"] = verdict(result["metrics"].values())
        packages = runs.get("packages", {})
        if "reference" in packages and "rewrite" in packages:
            ref, cur = (packages[k]["bytes"] for k in ("reference", "rewrite"))
            result["package_size"] = dict(reference_bytes=ref, rewrite_bytes=cur,
                                          delta_bytes=cur-ref, delta_pct=100*(cur-ref)/ref)
    return {"status": verdict(results.values()), "platforms": results}


def show(summary):
    for platform, result in summary["platforms"].items():
        print(platform, result["status"], result.get("unavailable", ""))
        for metric, r in result["metrics"].items():
            numbers = ""
            if "delta" in r:
                lo, hi = r["paired_delta_ci95"]
                numbers = (f" n={r['reference']['n']} {r['reference']['mean']:.3f} -> "
                           f"{r['rewrite']['mean']:.3f} delta={r['delta']:+.3f} 95% [{lo:+.3f}, {hi:+.3f}]")
            reason = " " + r["reason"] if "reason" in r else ""
            print(f"  {metric:<21} {r['status']}{numbers}{reason}")
        if "package_size" in result:
            print("  package bytes (informational)", result["package_size"])
    print("Overall", summary["status"])
