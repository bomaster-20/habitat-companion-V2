# Security Policy

## Scope & Security Model

Habitat Companion is a local-first, BYOK Android app with no developer-operated backend. Sensitive local files excluded from Android Auto Backup and device-to-device transfer (`app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml`) are:

- `habitat_gemini_prefs.xml` (AES-256-GCM Keystore-encrypted Gemini API key & model cache)
- `habitat_google_tasks_prefs.xml` (Google Tasks OAuth state & access token cache)
- `habitat_drive_auth_prefs.xml` (Google Drive `appDataFolder` OAuth state & token cache)
- `habitat_sync_prefs.xml` (device UUID, sync metadata, local Curbox group map, SAF URI)

See [docs/SYNC_AND_SECURITY.md](docs/SYNC_AND_SECURITY.md) for the complete storage table and anti-cheat boundary notes (including the fail-closed `CurboxUnlockConditionActivity` contract).

## Reporting a Vulnerability

Please do **not** open public GitHub issues for security vulnerabilities, credential leaks, or anti-cheat bypasses that expose private data.

Instead:
1. Report privately via GitHub **Private Vulnerability Reporting** (if enabled on the repository) or contact the maintainer at `<your-email@example.com>`.
2. Include the app version, Android version/OEM, minimal reproduction steps, and expected vs. actual behavior.
3. Never attach real API keys, keystores, OAuth tokens, or personal proof photos to a report.

## Contributor Hygiene

Never commit:
- `.jks`, `.keystore`, `debug.keystore`, or `debug.keystore.base64`
- `local.properties`, `.backups/`, `.habitat_backup_*/`, `*.zip`, `*.apk`, `*.aab`, or `*.log`
- Real Gemini API keys (`AIza...`), OAuth client IDs, personal emails, or local workstation paths
