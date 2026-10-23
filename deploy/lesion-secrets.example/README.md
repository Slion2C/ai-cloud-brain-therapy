# Remote GPU SSH material

For the `remote-gpu` Compose profile, place these local-only files here:

- `id_ed25519`: an SSH private key for the configured GPU instance.
- `known_hosts`: the pinned host key for the configured SSH host and port.

Do not put a password, API token, private key, or unverified host key in Git. The existing
interactive SSH helper may be used for one-off inspection with a password; the Compose
tunnel requires key authentication and `BatchMode=yes`.
