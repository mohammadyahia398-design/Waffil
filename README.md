# Waffil

Waffil is a personal Android reader for manga, manhwa, and other comic formats.

## Current repository state

The repository is being prepared around the Mihon reading engine, while Waffil will use
its own Kotlin and Jetpack Compose application interface. The engine import is performed
only by the manually triggered GitHub Actions workflow:

- `.github/workflows/waffil-core-import.yml`

The workflow verifies the selected engine modules before updating `main`. It does not
automatically run on ordinary pushes.

## Planned foundation

- Manga and manhwa library and discovery
- Source API and local-library support
- Chapter reading and downloads
- A separate Waffil user interface

## Upstream notices

The planned engine foundation is derived from
[Mihon](https://github.com/mihonapp/mihon). Mihon's original license and notices will
be retained with the imported source. See the upstream repository for its license terms.
