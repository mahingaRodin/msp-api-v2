#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
stack=$1 instance=$2 bucket=$3 digest=$4
source scripts/demo-target.sh
[[ ${MSP_EXPORTS_CONFIRMED:-} == "$MSP_STACK_ARN" ]]
resources=$(aws cloudformation list-stack-resources --stack-name "$MSP_STACK_ARN" --query 'StackResourceSummaries[].LogicalResourceId' --output text | tr '\t' '\n' | LC_ALL=C sort | paste -sd, -)
[[ $resources == Agent,Association,Attachment,Gateway,Host,Launch,Network,NoIngress,Profile,Releases,Route,Routes,Subnet,TLS ]]
keys=$(aws s3api list-objects-v2 --bucket "$bucket" --expected-bucket-owner "$EXPECTED_ACCOUNT_ID" --query 'Contents[].Key' --output text)
[[ $keys == "$key" ]] || exit 3
aws s3api delete-object --bucket "$bucket" --key "$key" --expected-bucket-owner "$EXPECTED_ACCOUNT_ID"
aws cloudformation delete-stack --stack-name "$MSP_STACK_ARN"
aws cloudformation wait stack-delete-complete --stack-name "$MSP_STACK_ARN"
aws ec2 describe-volumes --filters Name=tag:Project,Values=msp-demo --query 'Volumes[].VolumeId'
aws ec2 describe-snapshots --owner-ids self --filters Name=tag:Project,Values=msp-demo --query 'Snapshots[].SnapshotId'
aws ec2 describe-addresses --filters Name=tag:Project,Values=msp-demo --query 'Addresses[].AllocationId'
aws logs describe-log-groups --log-group-name-prefix /msp-demo --query 'logGroups[].logGroupName'
