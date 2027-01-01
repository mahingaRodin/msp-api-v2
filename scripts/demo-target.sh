#!/usr/bin/env bash
# Source only from the deploy and cleanup entry points.
set -euo pipefail
set +x
export AWS_PAGER=""
: "${AWS_PROFILE:?}" "${AWS_REGION:?}" "${EXPECTED_ACCOUNT_ID:?}" "${MSP_STACK_ARN:?review exact stack ARN}"
[[ $AWS_PROFILE != default && $EXPECTED_ACCOUNT_ID =~ ^[0-9]{12}$ && $AWS_REGION =~ ^[a-z]{2}-[a-z]+-[0-9]$ ]]
[[ $stack == msp-demo && $instance =~ ^i-[0-9a-f]{17}$ && $bucket =~ ^msp-demo-releases-[a-z0-9]+$ && $digest =~ ^[0-9a-f]{64}$ ]]
[[ $(aws sts get-caller-identity --query Account --output text) == "$EXPECTED_ACCOUNT_ID" ]]
[[ $MSP_STACK_ARN == "arn:aws:cloudformation:$AWS_REGION:$EXPECTED_ACCOUNT_ID:stack/msp-demo/"* ]]
readstack(){ aws cloudformation describe-stacks --stack-name "$MSP_STACK_ARN" --query "Stacks[0].$1" --output text; }
[[ $(readstack StackStatus) == CREATE_COMPLETE && $(readstack "Tags[?Key=='Project'].Value|[0]") == msp-demo ]]
for key in Host Releases; do
  resource=$(aws cloudformation describe-stack-resource --stack-name "$MSP_STACK_ARN" --logical-resource-id "$key" --query StackResourceDetail.PhysicalResourceId --output text)
  if [[ $key == Host ]]; then [[ $resource == "$instance" ]]; else [[ $resource == "$bucket" ]]; fi
done
[[ $(aws ec2 describe-instances --instance-ids "$instance" --filters Name=tag:Project,Values=msp-demo --query 'Reservations[0].Instances[0].InstanceId' --output text) == "$instance" ]]
[[ $(aws s3api get-bucket-tagging --bucket "$bucket" --expected-bucket-owner "$EXPECTED_ACCOUNT_ID" --query "TagSet[?Key=='Project'].Value|[0]" --output text) == msp-demo ]]
key="releases/$digest.tar.gz"
