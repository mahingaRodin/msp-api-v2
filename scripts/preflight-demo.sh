#!/usr/bin/env bash
set -euo pipefail
export AWS_PAGER=""
: "${AWS_PROFILE:?named profile}" "${EXPECTED_ACCOUNT_ID:?confirm account}" "${AWS_REGION:?confirm region}"
[[ $EXPECTED_ACCOUNT_ID =~ ^[0-9]{12}$ ]]
# The default profile is approved only for this read-only Stockholm preflight.
if [[ $AWS_PROFILE == default ]]; then
  [[ $EXPECTED_ACCOUNT_ID == "${MSP_APPROVED_ACCOUNT_ID:?confirm approved account}" && $AWS_REGION == eu-north-1 ]] || exit 2
fi
export AWS_PROFILE AWS_REGION
aws() { command aws --profile "$AWS_PROFILE" "$@"; }
command aws --version | grep 'aws-cli/2'
account=$(aws sts get-caller-identity --query Account --output text)
[[ $account == "$EXPECTED_ACCOUNT_ID" ]] || exit 2
aws freetier get-account-plan-state --region us-east-1
aws freetier get-free-tier-usage --region us-east-1 --output table
aws budgets describe-budgets --account-id "$account" --region us-east-1 --query 'Budgets[].BudgetName'
aws ec2 describe-instance-types --filters Name=free-tier-eligible,Values=true --query 'InstanceTypes[].[InstanceType,MemoryInfo.SizeInMiB,ProcessorInfo.SupportedArchitectures]' --output table
regions=$(aws ec2 describe-regions --query 'Regions[].RegionName' --output text)
incomplete=0
for region in $regions; do
  echo "$region"
  aws ec2 describe-instances --region "$region" --query 'Reservations[].Instances[].[InstanceType,State.Name]' --output table || incomplete=1
  aws ec2 describe-volumes --region "$region" --query 'Volumes[].[Size,VolumeType,State]' --output table || incomplete=1
  aws ec2 describe-addresses --region "$region" --query 'length(Addresses)' || incomplete=1
  aws cloudformation list-stacks --region "$region" --query "StackSummaries[?StackName=='msp-demo' && StackStatus!='DELETE_COMPLETE'].StackStatus" || incomplete=1
done
if (( incomplete )); then
  echo "Inventory incomplete. Do not deploy." >&2
  exit 3
fi
