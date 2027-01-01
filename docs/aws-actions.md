# Private MSP release to Stockholm

Azure deployment is retired. Pushes and pull requests do not release the application. The manual GitHub workflow is available after the recovery PR lands on main. Never rerun the old Azure job or build the unremediated revisions.

## Before enabling a release

1. Resolve the credential incidents, review repository access, merge the recovery fixes and verify the staged API and frontend changes. The API staging revision must include the private demo scripts, migration V17 and the reviewed Dockerfiles. Confirm both staging checks are green. Verify neither revision includes unexpected build hooks. Review every workflow with access to the deployment environment.
2. Require documented billing confirmation for the entire four-hour window, including storage, IPv4, S3 and data transfer. Check the account and inventory using the read-only preflight. An eligibility flag or account balance alone is insufficient. Assign a cleanup owner and deadline. Stop on any denial or uncertainty.
3. Only after clearance, follow the staged private AWS runbook in docs/private-aws.md for the CREATE-only msp-demo stack in eu-north-1. Do not run its manual upload when using GitHub. Verify the isolation tags, no inbound access, t3.small with Standard CPU credits, SSM readiness and shutdown timer. Capture the exact stack ARN, InstanceId and ReleaseBucket. No other host can be used.
4. An IAM administrator must verify or register the GitHub OIDC provider token.actions.githubusercontent.com with audience sts.amazonaws.com in the workload account. Never edit an existing shared provider for this demo. Confirm the repository subject prefix via the GitHub OIDC settings. The role template expects the current name-based subject and the msp-private-aws environment. Do not use wildcards if that subject changes.
5. Review a separate CREATE-only change set for infra/msp-github-role.yaml named msp-demo-release-role in the same account and region. Supply DemoStack, DemoInstance and DemoBucket from step 3, with CAPABILITY_NAMED_IAM. Reject any replacement or existing role. This temporary role can send shell commands only to the designated tagged instance, upload only to its release prefix and read deployment metadata. It cannot create or start servers.
6. In GitHub Settings → Environments → msp-private-aws, keep only main as a deployment branch and require owner review. Verify MSP_WORKLOAD_ACCOUNT. Set MSP_STACK_ARN and the exact reviewed 40-character staging commit IDs in MSP_API_SHA and MSP_FE_SHA. Set MSP_COST_APPROVED_UNTIL only after documented coverage is confirmed, as UTC Unix seconds no later than four hours after launch. Clear approvals after the run. The timestamp records an external decision. It cannot verify credits by itself.

## Release and cleanup

Run Deploy private MSP demo to AWS from main, enter DEPLOY-MSP and review the deployment request. Verify the current main SHA, both staging heads and the cleanup deadline before approving. Allow enough time for the build and at least 30 minutes for installation. GitHub builds both services, obtains short-lived credentials, verifies the stack and uploads one encrypted bundle. Keep the logged SHA256 for cleanup. The SSM installer checks health locally. Use the runbook's private SSM port forward for the walkthrough.

If a job fails, check the SSM command and bucket inventory before retrying. An interrupted upload or multiple releases require manual review. The workflow never deletes resources. Clear the release variables, retire the temporary role stack, then follow the reviewed demo cleanup and billing checks before the deadline. A stopped host still has storage. Leave shared identity providers and other stacks alone.

[GitHub OIDC for AWS](https://docs.github.com/en/actions/how-tos/secure-your-work/security-harden-deployments/oidc-in-aws)
