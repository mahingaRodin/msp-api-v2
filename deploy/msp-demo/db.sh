#!/usr/bin/env bash
set -euo pipefail
set +x
cd "$(dirname "$0")"
umask 077
unset COMPOSE_FILE COMPOSE_PROJECT_NAME
dc(){ docker compose --project-name msp-demo -f compose.yaml "$@"; }
db(){ dc exec -T db "$@"; }
sql(){ db psql -X -v ON_ERROR_STOP=1 -At -U msp_demo -d msp_demo "$@"; }
[[ "$(docker context show)" =~ ^(desktop-linux|default)$ && -z ${DOCKER_HOST:-} ]] || exit 2
[[ "$(docker context inspect --format '{{.Endpoints.docker.Host}}')" =~ ^(unix:|npipe:) ]] || exit 2
[[ "$(docker volume inspect msp-demo_data --format '{{index .Labels "com.docker.compose.project"}}')" == msp-demo ]] || exit 2
id=$(sed -n 's/^DEMO_ID=//p' .env)
[[ $id =~ ^[a-f0-9]{12}$ ]] || exit 2
[[ "$(sql -c "select current_database() || ':' || count(*) from users where email like '%-$id@example.invalid'")" == msp_demo:6 ]] || exit 2
[[ "$(sql -c 'select count(*) from users')" == 6 ]] || exit 2
case "${1:-}" in
 backup)
    db pg_dump -U msp_demo -Fc msp_demo > "backup-$(date -u +%Y%m%d%H%M%S).dump"
    ;;
 drill)
    name="restore_$(openssl rand -hex 6)"
    db createdb -U msp_demo "$name"
    trap 'db dropdb -U msp_demo "$name"' EXIT
    db pg_dump -U msp_demo -Fc msp_demo | db pg_restore -e -U msp_demo -d "$name"
    query="select count(*),sum(amount) from register_entries union all select count(*),sum(quantity) from inventories union all select count(*),sum(counted_cash) from shift_reports"
    [[ "$(sql -c "$query")" == "$(db psql -XAt -v ON_ERROR_STOP=1 -U msp_demo -d "$name" -c "$query")" ]]
    echo 'Isolated restore verified'
    ;;
 reset-fixtures)
    [[ "${2:-}" == msp_demo ]] || exit 2
    dc stop api
    sql <<'SQL'
BEGIN;
TRUNCATE register_entries, refunds, order_items, orders, shift_reports,
         shift_reports_recent_orders, shift_reports_top_selling_products;
UPDATE inventories SET quantity=20;
COMMIT;
SQL
    dc up -d --wait
    ;;
 *) exit 2;;
esac
