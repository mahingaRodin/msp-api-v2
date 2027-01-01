# Private AWS demonstration

For a GitHub release, follow [AWS Actions](aws-actions.md) after the account and stack gates below. Choose one upload path per demo.

Deployment remains blocked until billing coverage and account isolation are verified. Use a dedicated Stockholm t3.small for up to four hours. Include storage, public IPv4, artifact storage and transfer in the cost review. Keep all account details local.

## Gates before deployment

1. Resolve local release issues, confirm owner and cleanup time. Set AWS_PROFILE, AWS_REGION and EXPECTED_ACCOUNT_ID (also set MSP_APPROVED_ACCOUNT_ID for default read-only checks) in a trusted shell with a named profile. Run `bash scripts/preflight-demo.sh` from msp-api. Stop on any mismatch or denial. Check Billing Credits, Free Tier, Bills, plan expiry, remaining allowances, other regions and existing usage. Record redacted evidence and obtain approval for every uncovered cost.
2. Review the isolated network and role in infra/msp-demo.yaml. One dedicated VPC, subnet, gateway, HTTPS egress, no ingress, no key pair, IMDSv2 and encrypted root volume. An Amazon Linux 2023 x86_64 SSM parameter resolves at deployment. Verify the resolved AMI, launch type, agent compatibility, Compose checksum, connectivity, IAM boundaries and shutdown before use. No timer has been tested on EC2. Bootstrap schedules shutdown after 220 minutes from cloud-init. Owner must independently ensure stop and deletion by launch plus four hours. Verify the timer through SSM immediately or terminate the demo.
3. Validate with AWS only after the account gates. Inspect stack name availability including pending stacks. Never issue UPDATE. The ignored parameter file contains the Linux x86_64 hash from [Docker Compose v2.40.3](https://github.com/docker/compose/releases/tag/v2.40.3). On a new workstation recreate it from the published checksum and verify independently.
4. Only after cost clearance prepare a CREATE change set. Inspect every action, role, resource, rollback and deadline. Reject any replacement, unrelated resource or unverified dependency. Execute only by reviewed change set ARN.

```bash
set -euo pipefail
bash scripts/preflight-demo.sh
aws cloudformation validate-template --template-body file://infra/msp-demo.yaml
# Confirm absence explicitly. Access errors are never evidence of absence.
aws cloudformation list-stacks --query "StackSummaries[?StackName=='msp-demo' && StackStatus!='DELETE_COMPLETE']"
# Stop here if any entry exists.
change=msp-$(date -u +%Y%m%d%H%M%S)
aws cloudformation create-change-set --stack-name msp-demo --change-set-name "$change" --change-set-type CREATE --template-body file://infra/msp-demo.yaml --parameters file://infra/demo.parameters.json --capabilities CAPABILITY_IAM --tags Key=Project,Value=msp-demo
aws cloudformation wait change-set-create-complete --stack-name msp-demo --change-set-name "$change"
aws cloudformation describe-change-set --stack-name msp-demo --change-set-name "$change"
```

After separate review, use [execute-change-set](https://docs.aws.amazon.com/cli/latest/reference/cloudformation/execute-change-set.html), wait for stack-create-complete, verify the exact ARN, tags, InstanceId and ReleaseBucket and set MSP_STACK_ARN and MSP_REVIEWED_DEPLOY to that reviewed ARN. Require the SSM plugin and Online status. Package only on the verified build machine.

```bash
bash scripts/package-demo.sh dist/msp-demo.tar.gz
digest=$(cut -d' ' -f1 dist/msp-demo.tar.gz.sha256)
bash scripts/deploy-ssm.sh msp-demo "$instance" "$bucket" "$digest"
aws ssm start-session --target "$instance" --document-name AWS-StartPortForwardingSession --parameters '{"portNumber":["8080"],"localPortNumber":["18080"]}'
```

The [SSM tunnel](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-working-with-sessions-start.html) is local to the operator. Do not publish its address. Repeat the walkthrough privately. Host credentials are generated under /opt/msp-demo with restrictive permissions. Use an approved secure operator channel, never command output or chat, to obtain temporary access. The install script validates the outer archive, loads immutable release tags, backs up before migration and attempts rollback only to another V17 release. Stop and investigate incompatible schemas. No database downgrade.

Mahinga Rodin or a designated operator owns cleanup immediately after the session and before the four-hour deadline. Confirm necessary exports, then set MSP_EXPORTS_CONFIRMED to the exact reviewed stack ARN and run `bash scripts/cleanup-demo.sh msp-demo "$instance" "$bucket" "$digest"`. Multiple or unknown objects trigger a stop for inventory review. Independently recheck all regions for orphaned volumes, snapshots, IPs, log groups, multipart uploads and delayed billing. Never delete anything by tag alone.

## Separate releases

Public access requires an approved domain and TLS, rate limits, privacy and hosting review, consent, monitored backups with restore targets, alerts, staffing and a production security review. A merchant pilot also needs merchant approval, reconciliation controls and [fiscal readiness](rra-gaps.md). Keep this stack private and disposable.
