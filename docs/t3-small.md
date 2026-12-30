# Local t3.small sizing trial · 30 December 2026

A separate Stockholm t3.small is a candidate for a private, lightly used walkthrough. Keep the demo local under the zero-spend constraint. The AWS account listed this type as eligible on 29 December. Coverage of all costs remains unverified. The previous [regional estimate](private-aws.md) was USD 0.2058 gross for four hours with its stated traffic and storage assumptions. No AWS calls, resource changes or template changes were made during the sizing test.

## Scope and limits

Docker Desktop on Linux amd64 with cgroup v2. The test used locally cached images, its own Compose project, two fresh synthetic shops, a new database volume, isolated private network, generated logins and 127.0.0.1:18080. The normal demo stayed separate on 8080. Chromium and k6 ran outside the service budgets. No real payments or external load targets.

The test pinned all five services to the same two logical CPUs. The [AWS T3 credit table](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/burstable-credits-baseline-concepts.html) specifies 24 credits per hour at 20% per vCPU. Baseline mode split 0.40 CPU across the services using fixed quotas. Burst mode removed those small quotas while retaining the shared pair of CPUs. A real host can redistribute CPU between services and consumes credits over time. This test models neither that scheduler nor network, EBS, host memory pressure or CPU credit depletion. Treat baseline as a conservative stress case and burst as a short best case.

| Service | CPU quota at baseline | Hard memory limit MiB | Peak MiB |
| --- | ---: | ---: | ---: |
| API | 0.26 | 832 | 415.6 |
| PostgreSQL | 0.06 | 256 | 249.3 |
| Nitro | 0.04 | 192 | 43.0 |
| Redis | 0.02 | 64 | 11.9 |
| nginx | 0.02 | 32 | 9.9 |

The service limits total 1,376 MiB, leaving 672 MiB of the 2 GiB target for OS, Docker and SSM. The sum of individual cgroup memory.peak readings before restart was 729.7 MiB. Peaks need not coincide and include cache. No swap, OOM events, memory limit hits or unexpected restarts were observed at the checkpoints. PostgreSQL was close to its cap. Retest on a larger dataset before expanding scope.

## Observed results

- Untuned initial cold start reached health in 371.3 seconds. The first runner then stopped on fractional CPU rounding. The corrected check tolerates less than 1,000 nanocpus. The tuned fresh start took 285.3 seconds with Serial GC, tiered compilation level 1 and two active processors. Different runs can vary.
- At baseline, 55 HTTP assertions passed in 129.8 seconds, covering both cash scenarios, a racing sale and close, retries and shop isolation. Chromium completed sale, manager review and print in 87.9 seconds, return and payout in 77.6 seconds, and mobile and nested reload checks in 62 seconds. These are suite durations including navigation.
- Four k6 users repeatedly read inventory and reports for 20 seconds with setup and graceful completion. Baseline returned 15 requests, zero HTTP failures, p95 22.59 seconds. This **failed** the 800 ms threshold. PostgreSQL was throttled in 4,055 of 4,554 periods since startup. Static quotas can strand idle CPU. The small sample cannot predict real EC2 latency.
- With both CPUs available the same test returned 419 requests, zero failures and p95 178.95 ms. Burst-mode restart reached health in 46.2 seconds. All 15 restart checks passed. The harness correctly exited 1 for the baseline latency miss and removed its test volume and stack.
- The private installer allows 540 seconds for startup and the template selects t3.small. Use Standard CPU credits, verify host startup, credit balance and cleanup deadline before relying on a live demonstration.

## Reproduction

From msp-api/deploy/msp-demo use Node with Playwright and Chromium available, Docker Desktop Linux containers with cgroup v2, at least two CPUs, locally built demo images, the PostgreSQL and Redis images pinned by compose.yaml and grafana/k6:1.2.3. Set NODE_PATH to the Playwright node_modules directory and CHROME to the headless executable if needed. Keep 18080 free. Run `node sizing.mjs`. The script uses a fresh project and deletes only its temporary project and files on normal exit. It returns nonzero for failed assertions or latency thresholds.

The release bundle includes compose.t3-small.yaml, which carries the tuned service limits and Java settings without synthetic CPU quotas. Validate it locally using `docker compose -f compose.yaml -f compose.t3-small.yaml config -q`. The regular project does not load it automatically.
