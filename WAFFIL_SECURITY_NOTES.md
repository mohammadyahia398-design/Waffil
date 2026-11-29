# Waffil Core Security Notes

- Mihon source is pinned to commit `f8e30a86086020aaee1e89a9d015373b1a4ff026`; do not use a moving branch.
- The build/test job has `contents: read` only and checkout uses `persist-credentials: false`.
- Upstream Gradle code runs only in the read-only job.
- The publish job runs no Gradle or upstream scripts; its write token is scoped to the final push step.
- The local source is patched read-only: it does not create cover images, `.nomedia`, `.noxml`, migrate metadata, or delete legacy files.
- HTTP network logging is disabled because secrets can occur in headers and URL query strings.
- Archive limits: 256 MiB compressed input, 20,000 entries, 128 MiB decompressed per entry, 512 MiB total bytes read.
- All nine engine modules are assembled; unit tests are run for `core:common` and `domain`; Spotless is checked.
- Dependabot updates Gradle and GitHub Actions weekly. GitHub dependency graph/alerts must also be enabled in repository settings.
- Modified Kotlin and Gradle source files receive prominent Waffil change notices; the original Mihon LICENSE is retained.
- Branch protection still requires repository administration access and must be enabled for `main` with PR review, required checks, and force-push blocking.
