#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
out=${1:-dist/msp-demo.tar.gz}
[[ $out == dist/msp-demo.tar.gz ]]
mkdir -p dist
tmp=$(mktemp -d)
trap 'rm -f "$tmp"/{images.tar,compose.yaml,compose.t3-small.yaml,init.sh}; rmdir "$tmp"' EXIT
cp deploy/msp-demo/{compose.yaml,compose.t3-small.yaml,init.sh} "$tmp/"
tag=$(openssl rand -hex 12)
images=()
for service in api web proxy db redis; do
  case $service in
    db|redis)
      src=$(awk -v s="$service:" '$1==s {matchService=1} matchService && $1=="image:" {print $2;exit}' "$tmp/compose.yaml")
      [[ $src =~ @sha256:[0-9a-f]{64}$ ]]
      sed -i "s|$src|msp-$service:$tag|" "$tmp/compose.yaml";;
    *) src=msp-$service:demo;;
  esac
  [[ $(docker image inspect --format '{{.Architecture}}' "$src") == amd64 ]]
  docker tag "$src" "msp-$service:$tag"
  images+=("msp-$service:$tag")
done
sed -i 's/${RELEASE:-demo}/'"$tag"'/g' "$tmp/compose.yaml"
docker save -o "$tmp/images.tar" "${images[@]}"
tar -C "$tmp" -czf "$out" images.tar compose.yaml compose.t3-small.yaml init.sh
sha256sum "$out" > "$out.sha256"
sha256sum -c "$out.sha256"
