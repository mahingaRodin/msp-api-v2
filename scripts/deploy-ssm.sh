#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
stack=$1 instance=$2 bucket=$3 digest=$4
source scripts/demo-target.sh
[[ ${MSP_REVIEWED_DEPLOY:-} == "$MSP_STACK_ARN" ]]
for i in {1..30}; do
  status=$(aws ssm describe-instance-information --filters "Key=InstanceIds,Values=$instance" --query 'InstanceInformationList[0].PingStatus' --output text)
  [[ $status == Online ]] && break
  sleep 10
done
[[ $status == Online ]]
bundle=dist/msp-demo.tar.gz
echo "$digest  $bundle" | sha256sum -c -
aws s3 cp "$bundle" "s3://$bucket/$key" --sse AES256 --only-show-errors
payload=$(base64 < scripts/install-demo.sh | tr -d '\r\n')
params=$(printf '{"commands":["echo %s | base64 -d | bash -s -- %s %s %s"],"executionTimeout":["1200"]}' "$payload" "$bucket" "$digest" "$AWS_REGION")
id=$(aws ssm send-command --instance-ids "$instance" --document-name AWS-RunShellScript --parameters "$params" --query Command.CommandId --output text)
for i in {1..130}; do
  sleep 10
  result=$(aws ssm get-command-invocation --command-id "$id" --instance-id "$instance" --query '[Status,ResponseCode]' --output text)
  read -r state code <<<"$result"
  case $state in
    Success) [[ $code == 0 ]] && exit 0; exit 1;;
    Pending|InProgress|Delayed) ;;
    *) echo "SSM $state $code"; exit 1;;
  esac
done
exit 1
