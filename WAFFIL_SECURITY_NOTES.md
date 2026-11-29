# Waffil Core Security Notes

- Mihon source is pinned to commit `f8e30a86086020aaee1e89a9d015373b1a4ff026`; do not use a moving branch.
- The build/test job has `contents: read` only and checkout uses `persist-credentials: false`.
- Until this PR replaces the default-branch workflow, do not manually dispatch the old workflow from `main`: it runs upstream Gradle with workflow-level `contents: write` and persisted checkout credentials, and its direct push is incompatible with the active PR-only ruleset.
- Upstream Gradle code runs only in the read-only job.
- The publish job runs no Gradle or upstream scripts; its write token is scoped to the final branch-push and draft-PR step; it never pushes directly to main.
- The local source is patched read-only: it does not create cover images, `.nomedia`, `.noxml`, migrate metadata, or delete legacy files. The unused ZipWriter (only referenced by Mihon's excluded application downloader) is also excluded.
- HTTP network logging is disabled because secrets can occur in headers and URL query strings.
- Archive limits: 256 MiB compressed input, 20,000 entries, 128 MiB decompressed per entry, 512 MiB total bytes read.
- All nine engine modules are assembled; unit tests are run for `core:common` and `domain`; Spotless is checked.
- Gradle dependency locking is enabled and generated lockfiles are carried from the read-only build job into the import PR.
- OSV-Scanner runs on pull requests and weekly when Gradle dependency lockfiles are present; the `Waffil CI Gate` requires source validation/build/tests and, for Gradle projects, a successful dependency scan. Dependabot proposes weekly Gradle and GitHub Actions updates.
- GitHub dependency graph/Dependabot alerts and code-scanning features must be enabled in repository settings for full platform integration.
- Modified Kotlin and Gradle source files receive prominent Waffil change notices; the original Mihon LICENSE is retained.
- The `Protect main` repository ruleset is active and targets only `main`; it blocks deletion and force pushes and requires PRs. Conversation resolution and the `Waffil CI Gate` required status check still need to be enabled in the GitHub ruleset UI; the connected integration can read but cannot edit repository administration settings.
