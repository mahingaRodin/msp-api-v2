# POSify private demonstration evidence

29 December 2026 · private screen share. Fictional data, online only, simulated payment entries, no fiscal submission. Keep POSify branding per owner. No approval to publish the author page.

## Start here

On the demonstration workstation open [local sign-in](http://127.0.0.1:8080/login). Use two different browser profiles, one for cashier and one for manager. Open the ignored file deploy/msp-demo/.env privately before sharing the browser. Never share that file, print it in a terminal or include it in a release. Substitute the generated DEMO_ID for ID below.

| Shop | Cashier and password field | Branch manager and password field |
| --- | --- | --- |
| 1 | cashier1-ID@example.invalid · LOGIN_1 | branch1-ID@example.invalid · LOGIN_3 |
| 2 | cashier2-ID@example.invalid · LOGIN_2 | branch2-ID@example.invalid · LOGIN_4 |

### Five minutes

1. **0–1 minute** Sign in as shop 1 cashier. Open Start shift, enter 0 RWF and start. Point out the guest-only simulation and zero manual cash movements.
2. **1–2 minutes** Select Demo pack 85000, tender 85000 cash, charge and choose New sale. Sell Demo pack 40000 using Mobile (simulated). UPI is the existing API code for this simulated tender.
3. **2–3 minutes** Open Close shift. Check RWF 125,000 gross and 85,000 expected cash. Enter 82000. Explain the −3,000 variance with a fictional note and confirm. Refresh Shift Report.
4. **3–4 minutes** In the second profile open shop 1 manager → Branch shifts. Review the note and amount before recording the independent review. Select the Kigali business day and print the daily report. The queue covers all unreviewed shortages and overages. The daily report covers shifts closed on the selected day.
5. **4–5 minutes** Show the second shop and separate inventory. In a separate run open with 10000, sell 15000 and 5000 cash separately. Copy the full 5000 order ID from its demo receipt. Open Refunds → Process Refund, search that ID and confirm the return. The pack returns to stock once. Expected cash remains 30000 until Confirm cash paid. Confirm only after the simulated handover. Count 25000 and close at zero variance.

### Local operation

Use Docker Desktop Linux containers, Java 21, Node 22 with npm and Git Bash with OpenSSL. Run from msp-api alongside ../msp-fe. No root .env, shared database or host port 5000 is needed. Keep localhost 8080 free. The example env contains names only. Avoid setting shell variables matching the generated values. Run the disposable verification in its own PowerShell process.

```powershell
pwsh -NoProfile -File scripts/verify-demo.ps1
```

```bash
(cd ../msp-fe && npm ci && npm run lint)
(cd ../msp-fe && npx tsc --noEmit && VITE_API_BASE_URL='' VITE_REGISTER_DEMO=true npm run build)
bash scripts/build-demo.sh
bash scripts/release-demo.sh
cd deploy/msp-demo
docker compose ps
node acceptance.mjs --inspect
```

For a warm start on this workstation use `docker compose -f deploy/msp-demo/compose.yaml up -d --wait` from msp-api. Only nginx publishes a port. API, PostgreSQL, Redis and Nitro run on the internal network. Redis is included for application dependencies. The demo bypasses application caches to avoid stale inventory and authorization results. Java uses UTC. All demo database secrets are isolated from generic DB_PASSWORD and JWT_SECRET shell overrides.

Run the checks from deploy/msp-demo on disposable fixtures. Stop before reset if any export is needed. Browser tests require Playwright with a Chromium installation. On this workstation set NODE_PATH to the temporary msp-browser/node_modules and CHROME to the installed headless shell executable, or install the matching browser in an isolated test environment. Never use real data.

```bash
node acceptance.mjs --race
docker compose restart
docker compose up -d --wait
node acceptance.mjs --restart
node browser.cjs
node browser.cjs --story
node browser.cjs --return
bash db.sh backup
bash db.sh drill
bash db.sh reset-fixtures msp_demo
node acceptance.mjs --inspect
docker compose stop
```

Reset clears only the test ledger, shifts, orders and returns and restores 20 units per pack. It requires local Docker, the demo-labelled volume, exact database, six matching synthetic users and an explicit database argument. It retains logins. The drill restores a fresh dump to a random isolated database, compares totals for ledger, inventory and counts, then drops only that copy. The backup file is ignored. Keep it private. To retire this local run stop the project with `docker compose down` in deploy/msp-demo. This preserves the named volume. Remove the volume and ignored credentials together only after confirming exports and disposal. For local rollback restore known compatible image tags and use Compose health waits. Never automatically downgrade the database. For an incompatible migration restore into an isolated database first and reconcile before any cutover.

## Baseline and scope

The feature branches target staging for review. Releases use the [manual AWS workflow](aws-actions.md) after review and cost clearance.

| Repository | HEAD | origin/main at inspection |
| --- | --- | --- |
| msp-api-v2 | 9223375b05c17927cbc9698601c2da62b948731d | 41a1d54 |
| multi-tenant-pos-fe.v2 | b67d3f6556e8dff0c1cf278899bd4b133478e930 | 743f80e |

Use `git status --short --untracked-files=all` in each repo for the full working diff including new files. Keep all new source files when transferring the branches. No unrelated deployment remote was used.

## What changed and how it was checked

Java paths are relative to src/main/java/com/msp. Frontend paths are relative to msp-fe/src. Tests below ran on local fixtures unless marked otherwise.

| Claim | Source and observed baseline | Test and result | Limit |
| --- | --- | --- | --- |
| Deployment | Root docker-compose.yml only starts LocalStack. deploy/docker/docker-compose.yml and load-test/docker-compose.ci.yml are separate. deploy/msp-demo/compose.yaml adds pinned dependencies, limits, health, bounded logs and restart policies | Five healthy services. API health internal. Release uses named data volume | Local private use only |
| Migration | Base application.properties used update. Prod used validation with automatic baseline and public diagnostics. V1 schema then V4–16, no V2/3 files. Demo overlay uses Flyway validation, no automatic baseline, Swagger disabled, health only | Fresh empty Compose DB and FlywayMigrationIntegrationTest through V16 → V17. Prod context passed. CI creates msp_flyway_test. No fixed database drop | No upgrade of untracked or real data. Historical counts stay null |
| Authentication | configs/JwtConstant, DataInitializer, DemoAccess, DemoInventoryScope, RegisterFixtures, SecurityConfig and RedisConfig. Removed embedded signing key. Demo excludes normal admin seeding and limits APIs by user, tenant, branch, store and role | Login and isolation checks, no synthetic login addresses found in sampled API logs | Demo is a restricted guest checkout. Other portals and customer creation are outside it. Key replacement invalidates old tokens |
| Checkout | routes/pos.index.tsx → OrderController → impls/OrderServiceImpl → orders, order_items, inventories, register_entries. Previously pending and required customer. Demo settles validated tender, serializes branch writes and deduplicates request IDs. OrderItemMapper avoids lazy entity serialization | Duplicate concurrent POSTs returned one sale. Browser reloaded stock after each charge | Existing order and DTO amounts use Double. Demo validates whole safe integers, uses decimal multiplication and bigint ledger. No processor |
| Returns | routes/pos.refunds.tsx → RefundController → RefundServiceImpl → refunds, orders and inventories. Existing return decision restocked and marked COMPLETED. Separate explicit payout through ShiftReportController → impls/Register records the shift and ledger entry. UI fetches again | Duplicate requests and payout retries, before/after balance and stock, Chromium return flow passed | Full cash order returns only in the walkthrough. Approval alone never subtracts cash |
| Stock | routes/branch.inventory.tsx → InventoryController → InventoryServiceImpl → InventoryRepository. Existing create/update reload the page of stock. Cashiers originally lacked branch list access | Stock 20 → 19 → 20 across the RWF 5000 return. Demo read access constrained to assigned branch | Direct inventory edits restricted in hosted demo |
| Reconciliation | No counted cash, opening float or review fields found. Old end handler passed a null time and transient summaries were lost. ShiftService, ShiftReportController, Register, V17__register.sql, ShiftReport and DTO add persisted counts, notes, reviewer and timestamps. Single branch row lock for each writer, append-only events in service code, stale snapshot guard | Both stories, required note, negative and fractional rejection, replay, conflicting close, concurrent sale versus close, cross-shop and self-review rejection passed | New ledger enabled in demo profile only. No manual pay-ins or pay-outs. Cash is opening plus cash sale entries less confirmed cash payout entries. Voids and pending orders have no entries |
| UI | components/Register.tsx, lib/register.ts, lib/format.ts, routes/pos.shift.tsx, branch.shifts.tsx, stores/authStore.ts and styles.css. Hide mock sales chart in demo. Report excludes customer information | Chromium mobile 390px and desktop reloads, cashier checkout, branch review, print media and return passed | Kinyarwanda draft needs native-speaker review. Physical printer untested |
| Routing | vite.config.ts, Dockerfile, nginx.conf, vercel.json, .env.example and lib/api.ts. Static-only image lacked usable index. Nitro node-server serves nested paths behind nginx. Demo sends /api to api:5000 | Docker Node 22.22.0 amd64 build and nested refresh passed. API secrets absent from Vite | Vercel preset retained. Legacy HTTP rewrite removed without contacting it. Configure an approved HTTPS backend or same-origin rewrite before any future Vercel deployment. Standalone image target untested |
| Release and recovery | scripts/build-demo.sh, release-demo.sh, package-demo.sh and deploy/msp-demo/db.sh | Checksum verified three-file archive with five local image tags. Restore drill and restart passed | API outage returned 502 and recovered. All 15 persistence assertions passed before and after the outage. Final reset left zero ledger entries and 160 units across eight inventory rows. No AWS installation or live rollback. See [AWS hold](private-aws.md) |
| Fiscal boundary | [RRA checklist](rra-gaps.md) | Private simulation only | Review before public release |

## Measurements and failures

- Maven wrapper verify on Java 21 with disposable PostgreSQL passed 198 tests, zero failures, errors or skips. First run had 88 setup errors from missing MVC filter dependencies and a fixed test datasource. Mocked the filter only on tests already configured with filters off. Corrected the datasource and repeated. Maven warned about a cached commons-codec 1.19.0 POM. No global cache was deleted.
- npm ci installed 489 packages, npm run build, Docker builds, tsc --noEmit and focused ESLint passed. Full npm run lint remains red with 5174 errors and 21 warnings. 5170 errors were auto-fixable, largely line endings and formatting. Four other errors were in branch.inventory.tsx and branch.orders.tsx. Avoided whole-project formatting churn.
- acceptance.mjs passed 50 HTTP assertions in the original two-shop run and 53 with a concurrent sale and close. First browser run exposed a hydration redirect and first order response a lazy entity. Both were corrected. After verification, inherited test DB_PASSWORD initially caused a failed API boot. Dedicated MSP_DEMO_DB_PASSWORD and MSP_DEMO_JWT_SECRET variables fixed this without changing the database or logins. The restart check now selects the retailer note separately from the extra race shift.
- Existing load-test/k6/ci-smoke.js on the isolated network stopped in setup. Exit 107, one failed request of two, p95 38.87 ms. Its seeded logins and public catalog differ from this restricted profile. That p95 is not a load result. Separate register-smoke.js with k6 1.2.3, four users for 20 seconds, 402/402 checks, 403 requests, zero failed requests and p95 199.96 ms. No heavy test or AWS load claim.
- Sample after restart from docker stats --no-stream in MiB was API 432.3, Nitro 24.04, PostgreSQL 41.93, Redis 4.094 and nginx 11.4. PostgreSQL data directory 63.9 MiB after restore. These are snapshots, not peak requirements. Demo API, web and proxy image sizes were about 513, 259 and 74 MB. The final compressed offline bundle was 395384818 bytes. Archive and checksum live under ignored dist/.
- Other executed operations included git status, branch inspection, git switch -c, Docker Desktop start, docker build, docker compose up --wait, docker compose restart, docker exec, pg_dump/pg_restore, AWS CLI version, profile listing and the subsequent [Stockholm read-only preflight](private-aws.md), cfn-lint, bash -n, docker save and sha256sum -c. Commands are grouped above by purpose. Bootstrap, remote scripts and cloud cost coverage remain unverified. The run used Windows PowerShell, Git Bash, Docker Desktop and temporary Playwright tooling.

### Reproduce the load checks

Use PowerShell from msp-api. The first test is the original CI gate and is expected to stop at authentication with these fixtures. The second uses the restricted manager. Avoid sharing credentials or running either against a remote machine.

```powershell
$tests=(Resolve-Path load-test/k6).Path
$demo=(Resolve-Path deploy/msp-demo).Path
docker run --rm --network msp-demo_private -v "${tests}:/k6:ro" grafana/k6:1.2.3 run -q -e BASE_URL=http://api:5000 -e CI_STACK=true /k6/ci-smoke.js
docker run --rm --network msp-demo_private -v "${demo}/register-smoke.js:/smoke.js:ro" -v "${demo}/.env:/config:ro" grafana/k6:1.2.3 run -q /smoke.js
```

## Credential changes

Set ADMIN_EMAIL and ADMIN_PASSWORD explicitly for initial super-admin provisioning. Existing accounts require a separate password reset. Set MAIL_USERNAME and MAIL_PASSWORD externally. Legacy DEMO_SEED=true requires DEMO_SEED_PASSWORD. For manual CI smoke runs supply the same generated value as PASSWORD and ADMIN_PASSWORD to k6. The private register uses its own generated credentials.
