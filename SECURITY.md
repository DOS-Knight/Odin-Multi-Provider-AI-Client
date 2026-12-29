# Security policy

## Reporting a vulnerability
Please **do not open a public issue** for security problems. Use GitHub's private reporting: repository → **Security** → **Report a vulnerability** (enable *Private vulnerability reporting* in Settings → Code security if it is off). Include steps to reproduce and the affected version. You will get a reply as soon as the maintainer can.

## Scope notes
- API keys are encrypted with an Android Keystore AES-256-GCM key and are never logged. A key entered in any client app cannot be guaranteed inaccessible to someone with enough access to the device.
- Exports and backups never contain API keys.
- Plain HTTP is accepted only for localhost and private-network hosts.
- The project is a release candidate and has not had an independent security review.

## If you find a secret in the repository
Report it privately and rotate the credential at once; removing it from the latest commit does not remove it from history.
