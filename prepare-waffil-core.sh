#!/usr/bin/env bash
set -euo pipefail
SRC="${1:?Usage: prepare-waffil-core.sh <mihon-checkout>}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
test -d "$SRC/.git"
test -f "$SRC/LICENSE"

# Refuse to rewrite any repository other than the exact pinned Mihon source.
EXPECTED_UPSTREAM="https://github.com/mihonapp/mihon.git"
EXPECTED_COMMIT="f8e30a86086020aaee1e89a9d015373b1a4ff026"
actual_upstream="$(git -C "$SRC" remote get-url origin)"
actual_commit="$(git -C "$SRC" rev-parse HEAD)"
if [[ "$actual_upstream" != "$EXPECTED_UPSTREAM" || "$actual_commit" != "$EXPECTED_COMMIT" ]]; then
    echo "::error::Refusing to prepare an unexpected upstream repository or revision."
    exit 1
fi
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cp "$ROOT/.github/workflows/waffil-core-import.yml" "$tmp/workflow.yml"
cp "$ROOT/prepare-waffil-core.sh" "$tmp/prepare-waffil-core.sh"
cp "$ROOT/WAFFIL_SECURITY_NOTES.md" "$tmp/WAFFIL_SECURITY_NOTES.md"
cp "$ROOT/.github/dependabot.yml" "$tmp/dependabot.yml"
git -C "$SRC" rm -r --ignore-unmatch app baseline-profile presentation-core presentation-widget icons core/navigation telemetry fastlane .github core/archive/src/main/kotlin/mihon/core/archive/ZipWriter.kt

python3 - "$SRC" <<'PY'
from pathlib import Path
import re, sys
root = Path(sys.argv[1])
nl = chr(10)

settings = root / "settings.gradle.kts"
s = settings.read_text()
s = re.sub(r'^include\(":((?:app|baseline-profile|core:navigation|presentation-core|presentation-widget|telemetry)|icons:[^"]+)"\)\s*' + nl, '', s, flags=re.M)
s = s.replace('rootProject.name = "Mihon"', 'rootProject.name = "Waffil-Core"')
if 'rootProject.name = "Waffil-Core"' not in s:
    raise SystemExit("Could not safely rename upstream Gradle root project")
settings.write_text('// Modified by Waffil: app/presentation modules excluded; engine module graph retained.' + nl + s)

(root / "build.gradle.kts").write_text("""// Modified by Waffil: retained engine plugin declarations; application plugins excluded.
buildscript { dependencies { classpath(libs.kotlin.gradle) } }
plugins {
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.metro) apply false
    alias(libs.plugins.moko.resources) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(mihonx.plugins.spotless)
}
// Lock this project here; configure each retained subproject in its own build script.
dependencyLocking {
    lockAllConfigurations()
}
val buildLogic: IncludedBuild = gradle.includedBuild("build-logic")
tasks {
    listOf("clean", "spotlessApply", "spotlessCheck").forEach { task ->
        named(task) { dependsOn(buildLogic.task(":$task")) }
    }
}
""")

required = ["core-metadata", "core:archive", "core:common", "core:metro", "data", "domain", "i18n", "source-api", "source-local"]
for module in required:
    if f'include(":{module}")' not in s:
        raise SystemExit(f"Required module missing from settings.gradle.kts: {module}")
    if not (root / module.replace(":", "/") / "build.gradle.kts").is_file():
        raise SystemExit(f"Required build file missing: {module}")

# Configure dependency locking in each project itself. Cross-project mutation via
# allprojects{} is rejected by the pinned Gradle configuration-isolation mode.
lock_marker = "// Modified by Waffil for dependency locking; upstream Mihon code remains under Apache-2.0."
for module in required:
    module_build = root / module.replace(":", "/") / "build.gradle.kts"
    content = module_build.read_text()
    if lock_marker not in content:
        module_build.write_text(
            content.rstrip() + nl + nl + lock_marker + nl
            + "dependencyLocking {" + nl
            + "    lockAllConfigurations()" + nl
            + "}" + nl
        )

build_logic = root / "gradle/build-logic/build.gradle.kts"
if not build_logic.is_file():
    raise SystemExit("Included build-logic build file is missing")
content = build_logic.read_text()
if lock_marker not in content:
    build_logic.write_text(
        content.rstrip() + nl + nl + lock_marker + nl
        + "dependencyLocking {" + nl
        + "    lockAllConfigurations()" + nl
        + "}" + nl
    )
if re.search(r'^include\(":(?:app|baseline-profile|core:navigation|presentation-core|presentation-widget|telemetry|icons:)', s, re.M):
    raise SystemExit("An excluded application/presentation module remains included")

def replace_once(path, old, new):
    p = root / path
    content = p.read_text()
    count = content.count(old)
    if count != 1:
        raise SystemExit(f"Expected exactly one patch target in {path}, found {count}")
    p.write_text(content.replace(old, new, 1))

# No HTTP logs: credentials can be present in headers and URL query parameters.
replace_once(
    "core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkHelper.kt",
    """        if (preferences.verboseLogging.get()) {
            val httpLoggingInterceptor = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.HEADERS
                if (preferences.redactSensitiveHeaders.get()) {
                    redactHeader("Authorization")
                    redactHeader("Auth")
                }
            }
            builder.addNetworkInterceptor(httpLoggingInterceptor)
        }
""",
    """        // Waffil privacy hardening: HTTP logging is disabled because secrets can occur in URLs too.
"""
)
replace_once(
    "core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkPreferences.kt",
    '        "verbose_logging",' + nl + '        isDebugBuild,',
    '        "verbose_logging",' + nl + '        false,'
)
# Remove the now-unused logging preferences and their debug-build injection.
replace_once(
    "core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkPreferences.kt",
    """    val redactSensitiveHeaders: Preference<Boolean> = preferenceStore.getBoolean(
        "redact_sensitive_headers",
        true,
    )

    val verboseLogging: Preference<Boolean> = preferenceStore.getBoolean(
        "verbose_logging",
        isDebugBuild,
    )

""",
    ""
)
# Remove the unused OkHttp logging interceptor dependency as well as its code path.
replace_once(
    "core/common/build.gradle.kts",
    "    api(libs.okhttp.logging)" + nl,
    ""
)

# Remove imports and injected parameters made obsolete by the no-logging policy.
p = root / "core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkHelper.kt"
c = p.read_text().replace("import okhttp3.logging.HttpLoggingInterceptor" + nl, "")
p.write_text(c)
p = root / "core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkPreferences.kt"
c = p.read_text().replace("import mihon.core.metro.IsDebugBuild" + nl, "")
c = c.replace("    @IsDebugBuild isDebugBuild: Boolean," + nl, "")
p.write_text(c)

# Local source is read-only: no generated cover, .nomedia, metadata migration, marker, or deletion.
p = root / "source-local/src/main/kotlin/tachiyomi/source/local/image/LocalCoverManager.kt"
c = p.read_text()
c = c.replace("import android.content.Context" + nl, "")
c = c.replace("import eu.kanade.tachiyomi.util.storage.DiskUtil" + nl, "")
c = c.replace('private const val DEFAULT_COVER_NAME = "cover.jpg"' + nl + nl, "")
c = c.replace("    private val context: Context," + nl, "")
start = c.index("    fun update(")
end = c.index(nl + "    }" + nl + "}", start) + len(nl + "    }" + nl)
c = c[:start] + """    // Waffil local-source policy: never write generated files into a user-selected manga folder.
    fun update(manga: SManga, inputStream: InputStream): UniFile? {
        inputStream.close()
        return null
    }
""" + c[end:]
p.write_text(c)

local = "source-local/src/main/kotlin/tachiyomi/source/local/LocalSource.kt"
p = root / local
c = p.read_text()
c = c.replace("                    noXmlFile?.delete()" + nl, "")
c = c.replace("import tachiyomi.core.metadata.comicinfo.getComicInfo" + nl, "")
legacy_start = c.index("                    // Replace with ComicInfo.xml file")
legacy_end = c.index(nl + "                }", legacy_start)
c = c[:legacy_start] + "                    // Waffil keeps legacy metadata read-only; no migration or deletion is performed." + c[legacy_end:]
copy_start = c.index("                // Copy ComicInfo.xml from chapter archive to top level if found")
copy_end = c.index(nl + "                }", copy_start) + len(nl + "                }")
c = c[:copy_start] + """                // Waffil does not copy metadata or create scan-marker files in user folders.
                noXmlFile == null -> Unit""" + c[copy_end:]
# The now-unreachable private migration helpers are removed; chapter metadata reading remains.
helper_start = c.index("    private fun copyComicInfoFileFromChapters(")
helper_end = c.index("    private fun parseComicInfo(", helper_start)
c = c[:helper_start] + c[helper_end:]
p.write_text(c)

# Bound compressed input, entry count, and decompressed bytes read.
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt",
    """class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    private val size = pfd.statSize
""",
    """class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    private val size = pfd.statSize.also {
        require(it in 1L..MAX_ARCHIVE_INPUT_BYTES) { "Archive size is invalid or exceeds Waffil 256 MiB input limit" }
    }
"""
)
p = root / "core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt"
p.write_text(p.read_text() + nl + "private const val MAX_ARCHIVE_INPUT_BYTES = 256L * 1024 * 1024" + nl)

# Share the decompressed-byte budget across all entry streams created by one ArchiveReader.
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt",
    "class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {" + nl,
    "class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {" + nl +
    "    private val readBudget = ArchiveReadBudget()" + nl
)
p = root / "core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt"
c = p.read_text()
old_call = "ArchiveInputStream(address, size)"
if c.count(old_call) != 2:
    raise SystemExit("Expected two ArchiveInputStream construction sites")
p.write_text(c.replace(old_call, "ArchiveInputStream(address, size, readBudget)"))
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt",
    "private const val MAX_ARCHIVE_INPUT_BYTES = 256L * 1024 * 1024" + nl,
    """private const val MAX_ARCHIVE_INPUT_BYTES = 256L * 1024 * 1024
internal const val MAX_ARCHIVE_TOTAL_BYTES = 512L * 1024 * 1024

internal class ArchiveReadBudget {
    private var totalBytesRead = 0L

    @Synchronized
    fun consume(bytes: Long) {
        totalBytesRead += bytes
        if (totalBytesRead > MAX_ARCHIVE_TOTAL_BYTES) {
            throw java.io.IOException("Archive exceeds Waffil 512 MiB total decompressed read limit")
        }
    }
}
"""
)
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
    "internal class ArchiveInputStream(buffer: Long, size: Long) : InputStream() {",
    "internal class ArchiveInputStream(buffer: Long, size: Long, private val readBudget: ArchiveReadBudget) : InputStream() {"
)
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
    "import java.io.InputStream" + nl,
    "import java.io.InputStream" + nl + "import java.io.IOException" + nl
)
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
    "    private val oneByteBuffer = ByteBuffer.allocateDirect(1)" + nl,
    "    private val oneByteBuffer = ByteBuffer.allocateDirect(1)" + nl +
    "    private var entryCount = 0" + nl +
    "    private var entryBytesRead = 0L" + nl
)
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
    "        Archive.readData(archive, buffer)" + nl + "        buffer.flip()" + nl,
    """        Archive.readData(archive, buffer)
        buffer.flip()
        val count = buffer.remaining().toLong()
        entryBytesRead += count
        readBudget.consume(count)
        if (entryBytesRead > MAX_ARCHIVE_ENTRY_BYTES) {
            throw IOException("Archive exceeds Waffil decompressed data limits")
        }
"""
)
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
    """    fun getNextEntry(): MihonArchiveEntry? {
        return Archive.readNextHeader(archive).takeUnless { it == 0L }?.let { entry ->
""",
    """    fun getNextEntry(): MihonArchiveEntry? {
        return Archive.readNextHeader(archive).takeUnless { it == 0L }?.let { entry ->
            entryCount++
            if (entryCount > MAX_ARCHIVE_ENTRIES) throw IOException("Archive exceeds Waffil 20,000-entry limit")
            entryBytesRead = 0L
"""
)
p = root / "core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt"
p.write_text(p.read_text() + nl + """private const val MAX_ARCHIVE_ENTRIES = 20_000
private const val MAX_ARCHIVE_ENTRY_BYTES = 128L * 1024 * 1024
""")

# Fix InputStream contract and respect caller-provided offset/length in archive reads.
replace_once(
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
    """    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val buffer = ByteBuffer.wrap(b, off, len)
        read(buffer)
        return if (buffer.hasRemaining()) buffer.remaining() else -1
    }
""",
    """    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (off < 0 || len < 0 || len > b.size - off) throw IndexOutOfBoundsException()
        if (len == 0) return 0
        val buffer = ByteBuffer.wrap(b, off, len).slice()
        val requested = buffer.remaining()
        read(buffer)
        val count = requested - buffer.remaining()
        return if (count > 0) count else -1
    }
"""
)

# Apache-2.0 section 4(b): clearly mark each modified upstream source file.
modified = [
    "core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkHelper.kt",
    "core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkPreferences.kt",
    "source-local/src/main/kotlin/tachiyomi/source/local/image/LocalCoverManager.kt",
    local,
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt",
    "core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
]
for rel in modified:
    p = root / rel
    lines = p.read_text().splitlines(True)
    if not any("Modified by Waffil for privacy/safety hardening" in line for line in lines):
        i = next((i for i, line in enumerate(lines) if line.startswith("package ")), None)
        if i is None:
            raise SystemExit("Missing package declaration: " + rel)
        lines.insert(i + 1, "// Modified by Waffil for privacy/safety hardening; upstream Mihon code remains under Apache-2.0." + nl)
        p.write_text("".join(lines))

(root / "README.md").write_text("""# Waffil Core

Waffil is a personal manga/manhwa reader. This repository contains selected non-UI
engine modules derived from Mihon. Waffil's application shell and Compose interface
are developed separately.

## Included modules
- core-metadata, core/archive, core/common, core/metro
- data, domain, i18n
- source-api, source-local

Mihon's application, presentation, telemetry, and navigation modules are excluded.

## Source and license
Upstream: https://github.com/mihonapp/mihon
The original Mihon LICENSE is retained. Modified upstream files carry a Waffil
change notice as required by Apache License 2.0 section 4(b). See LICENSE.
""")
PY

mkdir -p "$SRC/.github/workflows"
cp "$tmp/workflow.yml" "$SRC/.github/workflows/waffil-core-import.yml"
cp "$tmp/prepare-waffil-core.sh" "$SRC/prepare-waffil-core.sh"
cp "$tmp/WAFFIL_SECURITY_NOTES.md" "$SRC/WAFFIL_SECURITY_NOTES.md"
mkdir -p "$SRC/.github"
cp "$tmp/dependabot.yml" "$SRC/.github/dependabot.yml"
chmod +x "$SRC/gradlew" "$SRC/prepare-waffil-core.sh"
