# Security Policy

## Supported versions

HyBrick is currently under active development and has not reached a stable release. Security
fixes are applied to the `main` branch and to the most recent tagged release.

| Version | Supported |
| --- | --- |
| `main` | Yes |
| Latest tag | Yes |
| Older tags | No |

## Reporting a vulnerability

Please report security issues privately rather than in the public issue tracker.

- Open a **private security advisory** on the project's GitHub repository
  (`Security` &rarr; `Report a vulnerability`), or
- Contact the maintainers directly if advisories are unavailable on the repository.

Include as much of the following as you can:

- A description of the issue and the impact you believe it has.
- The steps, configuration, or API calls required to reproduce it.
- Any proof-of-concept code, logs, or screenshots.
- The version, commit hash, or container image digest you tested against.

You should receive an acknowledgement within a few days. Please allow up to 90 days for a fix to
be prepared and released before public disclosure. We are happy to credit you in the release notes
if you would like to be named.

## Threat model

HyBrick is a local developer platform. It is designed to run on a machine or host you control,
not as a multi-tenant public cloud service. Understanding the trust boundaries is important.

### The Docker socket is a full host takeover

The control plane needs the Docker Engine to build images and run containers, so
`/var/run/docker.sock` is mounted into the control plane container. **Anyone who can reach the
control plane API can run arbitrary containers on the host with host-level privileges.** This is
not a bug that can be fixed; it is inherent to how Docker works.

Consequences you must accept before exposing HyBrick:

- Do not expose the control plane API to an untrusted network.
- Do not run HyBrick on a host where other tenants' workloads must be isolated from it.
- On a shared machine, bind the API to loopback or restrict it with a firewall.
- On a multi-user host, prefer running each project under a dedicated non-root user.

### Secrets

- Secret environment variables are encrypted at rest with AES-256-GCM using the key in
  `HYBRICK_MASTER_KEY`. The key never leaves the control plane process and is never returned by
  the API.
- The API returns a mask (`********`) for secret values. The ciphertext is never exposed.
- Changing or losing `HYBRICK_MASTER_KEY` makes every stored secret permanently unreadable.
  There is no recovery path. Back the key up somewhere safe and never commit it.
- `HYBRICK_MASTER_KEY` must decode to exactly 32 bytes of base64. Generate one with
  `openssl rand -base64 32`.

### Public tunnels

The tunnel feature publishes a deployment to the open internet. A tunnel has:

- **No authentication by default.** Anyone with the URL can reach the application.
- **A time-to-live.** Tunnels close automatically (60 minutes by default).
- **A concurrency cap.** A small number of tunnels can be open at once (3 by default).

Use tunnels for demonstrations only. Put authentication in front of the application, or use a
private tunnel provider, for anything that matters.

### The reverse proxy

HyBrick writes nginx configuration files and reloads nginx. The configuration is validated with
`nginx -t` before the live file is replaced, and the previous file is restored if the reload
fails. The control plane runs these commands as the user that owns the nginx process, so it must
not be able to write to other locations.

### Command execution

HyBrick runs external commands: `docker`, `nginx`, and `cloudflared`. These are invoked with
fixed argument vectors and no shell interpolation, except for the proxy commands, which are
operator-configured strings. Do not set `HYBRICK_PROXY_RELOAD_CMD` or
`HYBRICK_PROXY_VALIDATE_CMD` to untrusted input.

## Hardening checklist

Before putting HyBrick anywhere but your own machine:

- [ ] Set a strong, randomly generated `HYBRICK_MASTER_KEY`.
- [ ] Restrict network access to the control plane API.
- [ ] Keep `HYBRICK_TUNNEL_ENABLED=false` unless you need it.
- [ ] Set `HYBRICK_TUNNEL_MAX_ACTIVE` and `HYBRICK_TUNNEL_TTL_MINUTES` to the smallest values
      that work for you.
- [ ] Use PostgreSQL instead of the default file-backed H2 database.
- [ ] Set `HYBRICK_DOCKER_NETWORK` to a dedicated network instead of `bridge`.
- [ ] Apply resource limits to every project.
- [ ] Keep the control plane image and the Docker Engine up to date.
- [ ] Back up the database and the master key together; they are useless apart.

## Reporting a vulnerability in a dependency

Please report suspected vulnerabilities in third-party components to the relevant upstream
project first. If a dependency issue materially affects HyBrick, open a public issue or
discussion describing the impact so that other users are aware.
