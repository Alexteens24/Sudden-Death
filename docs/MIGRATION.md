# Migration guide: 2.3.2 -> 3.0.0-alpha

## Automatic migration

On first start with the new jar:

1. If `config.yml` has no `config-version` key it is treated as version 1.
2. The whole `config.yml`, `language/` and `modifiers/` trees are copied to
   `plugins/SuddenDeath/backup/v1-<yyyyMMdd-HHmmss>/`.
3. `config-version: 2` is written to `config.yml` via a temp file +
   `ATOMIC_MOVE`.
4. Only the newest 3 backups are kept.

If the migration fails, the backed-up `config.yml` is restored and the server
continues with the old file; migration is retried on the next start.

Fresh installs ship `config-version: 2` in the bundled `config.yml`, so no
migration runs.

## What does not change

- On-disk layout: `config.yml`, `language/*.yml`, `modifiers/*.yml`,
  `customMobs/*.yml`, `userdata/<uuid>.yml` keep their formats.
- Gameplay math: damage percentages, chances, event roll cadence (80 ticks),
  blood-screen fade coefficient, custom-mob weighted selection including the
  `DEFAULT_KEY` entry.
- Command and permission names.

## Compatibility

- **Upgrade**: existing servers are backed up automatically before any write.
- **Downgrade**: the 2.3.2 jar ignores the unknown `config-version` key and
  reads the same files.
- **Reload**: `/sds reload` rebuilds the settings snapshot, message cache and
  custom-mob spawn tables; player data is saved, not re-loaded, so online
  players keep their state.

## Manual rollback

Stop the server, replace `plugins/SuddenDeath/config.yml` with
`plugins/SuddenDeath/backup/v1-<stamp>/config.yml` (and the `language/` /
`modifiers/` folders if needed), then install the 2.3.2 jar.
