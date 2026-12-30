#!/usr/bin/env bash
set -euo pipefail
set +x
umask 077
bucket=$1 digest=$2 region=$3
[[ $digest =~ ^[a-f0-9]{64}$ && $bucket =~ ^msp-demo-releases-[a-z0-9]+$ ]]
for i in {1..60}; do [[ -f /run/msp-ready ]] && break; sleep 5; done
[[ -f /run/msp-ready ]]
install -d -m 700 /opt/msp-demo
cd /opt/msp-demo
exec 9>lock
flock -n 9
dir=$(mktemp -d "$PWD/release.XXXXXXXX")
aws s3 cp "s3://$bucket/releases/$digest.tar.gz" "$dir/bundle" --region "$region" --only-show-errors
echo "$digest  $dir/bundle" | sha256sum -c -
python3 - "$dir" <<'PY'
import pathlib, tarfile, shutil, sys
root=pathlib.Path(sys.argv[1])
expected={'compose.yaml','compose.t3-small.yaml','images.tar','init.sh'}
with tarfile.open(root/'bundle','r|gz') as stream:
    for member in stream:
        if member.name not in expected or not member.isfile() or member.size>4*1024**3:
            raise ValueError("Unexpected release entry")
        expected.remove(member.name)
        with (root/member.name).open("xb") as out:
            shutil.copyfileobj(stream.extractfile(member),out)
if expected: raise ValueError("Incomplete release")
PY
docker load -i "$dir/images.tar"
if [[ ! -e .env ]]; then bash "$dir/init.sh"; mv "$dir/.env" .env; fi
dc(){ local -a files=(-f "$1/compose.yaml"); if [[ -f "$1/compose.t3-small.yaml" ]]; then files+=(-f "$1/compose.t3-small.yaml"); fi; docker compose --env-file "$PWD/.env" -p msp-demo "${files[@]}" "${@:2}"; }
if [[ -L current ]]; then
  dc current exec -T db pg_dump -Fc -U msp_demo msp_demo > "$dir/before.dump"
  dc current stop api
fi
if dc "$dir" up --wait --wait-timeout 540 -d && curl -fsS http://127.0.0.1:8080/pos/shift >/dev/null; then
  ln -sfn "$dir" current
else
  dc "$dir" stop api frontend
  if [[ -L current ]]; then
    # Both releases must use the same validated V17 schema.
    version=$(dc "$dir" exec -T db psql -U msp_demo -Atc "select version from flyway_schema_history order by installed_rank desc limit 1")
    [[ $version == 17 ]] && dc current up -d --wait
  fi
  exit 1
fi
