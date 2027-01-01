#!/usr/bin/env bash
set -euo pipefail
# Run from the runner workspace. No stack creation, updates or instance starts.
die(){ echo "MSP release blocked: $*" >&2; exit 1; }
[[ ${GITHUB_REF:-} == refs/heads/main && ${AWS_REGION:-} == eu-north-1 ]] || die "wrong ref or region"
[[ ${EXPECTED_ACCOUNT_ID:-} =~ ^[0-9]{12}$ ]] || die "missing workload account"
[[ ${MSP_STACK_ARN:-} =~ ^arn:aws:cloudformation:eu-north-1:${EXPECTED_ACCOUNT_ID}:stack/msp-demo/[a-f0-9-]{36}$ ]] || die "unapproved stack"
[[ ${API_SHA:-} =~ ^[a-f0-9]{40}$ && ${FE_SHA:-} =~ ^[a-f0-9]{40}$ ]] || die "missing reviewed commits"
[[ ${MSP_COST_APPROVED_UNTIL:-} =~ ^[0-9]{10}$ ]] || die "no billing clearance"
now=$(date +%s)
(( MSP_COST_APPROVED_UNTIL > now + 1800 && MSP_COST_APPROVED_UNTIL <= now + 14400 )) || die "outside approved window"
case ${1:-} in
  preflight) exit 0 ;;
  revisions|deploy) ;;
  *) die "unknown mode" ;;
esac
[[ $(git -C msp-api rev-parse HEAD) == "$API_SHA" && $(git -C msp-fe rev-parse HEAD) == "$FE_SHA" ]] || die "staging changed"
[[ -f msp-api/scripts/deploy-ssm.sh && -f msp-api/pom.xml ]] || die "private deployment code missing"
if grep -Eq 'gitAllInOneStartApi|exec-maven-plugin' msp-api/pom.xml; then die "unexpected Maven execution"; fi
[[ $1 == deploy ]] || exit 0
cd msp-api
: "${AWS_ACCESS_KEY_ID:?}" "${AWS_SESSION_TOKEN:?}" "${AWS_SECRET_ACCESS_KEY:?}"
# The AWS action provides ephemeral credentials through the environment.
export AWS_PROFILE=msp-ci
aws configure set region eu-north-1 --profile msp-ci
[[ $(aws sts get-caller-identity --query Account --output text) == "$EXPECTED_ACCOUNT_ID" ]] || die "unexpected account"
output(){ aws cloudformation describe-stacks --stack-name "$MSP_STACK_ARN" --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue|[0]" --output text; }
instance=$(output InstanceId)
bucket=$(output ReleaseBucket)
[[ $instance =~ ^i-[0-9a-f]{17}$ && $bucket =~ ^msp-demo-releases-[a-z0-9]+$ ]] || die "invalid outputs"
host=$(aws ec2 describe-instances --instance-ids "$instance" --query 'Reservations[0].Instances[0].[InstanceType,State.Name,LaunchTime]' --output text)
read -r size state launch <<<"$host"
[[ $size == t3.small && $state == running && -n $launch ]] || die "unexpected host"
started=$(date -d "$launch" +%s)
(( MSP_COST_APPROVED_UNTIL <= started + 14400 )) || die "approval exceeds four hours from launch"
digest=$(sha256sum dist/msp-demo.tar.gz | cut -d' ' -f1)
export MSP_REVIEWED_DEPLOY="$MSP_STACK_ARN"
echo "Release SHA256 for cleanup: $digest"
bash scripts/deploy-ssm.sh msp-demo "$instance" "$bucket" "$digest"
