#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
guard=$PWD/scripts/aws-release.sh
export GITHUB_REF=refs/heads/main AWS_REGION=eu-north-1 EXPECTED_ACCOUNT_ID=000000000000
export MSP_STACK_ARN=arn:aws:cloudformation:eu-north-1:000000000000:stack/msp-demo/11111111-1111-1111-1111-111111111111
export API_SHA=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa FE_SHA=bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb
export MSP_COST_APPROVED_UNTIL=$(($(date +%s)+7200))
bash "$guard" preflight
reject(){
  if env "$1" bash "$guard" preflight 2>/dev/null; then echo "Expected rejection: $1"; exit 1; fi
}
reject GITHUB_REF=refs/heads/staging
reject AWS_REGION=us-east-1
reject EXPECTED_ACCOUNT_ID=111111111111
reject MSP_STACK_ARN=other
reject MSP_COST_APPROVED_UNTIL=
reject MSP_COST_APPROVED_UNTIL=1000000000
reject MSP_COST_APPROVED_UNTIL=$(($(date +%s)+15000))
reject API_SHA=staging
reject FE_SHA=main
tmp=$(mktemp -d)
trap 'rm -f "$tmp/msp-api/pom.xml" "$tmp/msp-api/scripts/deploy-ssm.sh"; rmdir "$tmp/msp-api/scripts" "$tmp/msp-api" "$tmp"' EXIT
cd "$tmp"
mkdir -p msp-api/scripts
touch msp-api/scripts/deploy-ssm.sh msp-api/pom.xml
git(){ if [[ $2 == msp-api ]]; then echo aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa; else echo bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb; fi; }
export -f git
bash "$guard" revisions
if API_SHA=$FE_SHA bash "$guard" revisions 2>/dev/null; then exit 1; fi
echo gitAllInOneStartApi >msp-api/pom.xml
if bash "$guard" revisions 2>/dev/null; then exit 1; fi
echo "AWS release checks passed offline"
