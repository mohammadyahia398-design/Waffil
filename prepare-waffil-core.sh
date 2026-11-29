#!/usr/bin/env bash
set -euo pipefail
SRC="\${1:?Usage: prepare-waffil-core.sh <mihon-checkout>}"
ROOT="$(cd "$(dirname "\${BASH_SOURCE[0]}")" && pwd)"
test -d "$SRC/.git"
test -f "$SRC/LICENSE"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cp "$ROOT/.github/workflows/waffil-core-import.yml" "$tmp/workflow.yml"
cp "$ROOT/prepare-waffil-core.sh" "$tmp/prepare-waffil-core.sh"
cp "$ROOT/WAFFIL_SECURITY_NOTES.md" "$tmp/WAFFIL_SECURITY_NOTES.md"
cp "$ROOT/.github/dependabot.yml" "$tmp/dependabot.yml"
git -C "$SRC" rm -r --ignore-unmatch app baseline-profile presentation-core presentation-widget icons core/navigation telemetry fastlane .github
python3 - "$SRC" <<'PY'
from pathlib import Path
import re, sys
root=Path(sys.argv[1])
settings=root/"settings.gradle.kts"
s=settings.read_text()
s=re.sub(r'^include\(":((?:app|baseline-profile|core:navigation|presentation-core|presentation-widget|telemetry)|icons:[^"]+)"\)\s*\n','',s,flags=re.M)
s=s.replace('rootProject.name = "Mihon"','rootProject.name = "Waffil-Core"')
if 'rootProject.name = "Waffil-Core"' not in s: raise SystemExit("Could not rename Gradle root project")
settings.write_text('// Modified by Waffil: application/presentation modules excluded; engine module graph retained.\n'+s)
(root/"build.gradle.kts").write_text("""// Modified by Waffil: retained engine plugin declarations; application plugins excluded.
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
val buildLogic: IncludedBuild = gradle.includedBuild("build-logic")
tasks {
    listOf("clean", "spotlessApply", "spotlessCheck").forEach { task ->
        named(task) { dependsOn(buildLogic.task(":$task")) }
    }
}
""")
required=["core-metadata","core:archive","core:common","core:metro","data","domain","i18n","source-api","source-local"]
for m in required:
    if f'include(":{m}")' not in s: raise SystemExit(f"Required module missing: {m}")
    if not (root/m.replace(":","/")/"build.gradle.kts").is_file(): raise SystemExit(f"Missing build file: {m}")
if re.search(r'^include\(":(?:app|baseline-profile|core:navigation|presentation-core|presentation-widget|telemetry|icons:)',s,re.M):
    raise SystemExit("Excluded app/UI module remains included")
def rep(path,old,new):
    p=root/path; c=p.read_text(); n=c.count(old)
    if n!=1: raise SystemExit(f"Patch target count for {path}: {n}")
    p.write_text(c.replace(old,new,1))
rep("core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkHelper.kt",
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
"""        // Waffil privacy hardening: disable HTTP logging; credentials may also occur in URL query strings.
""")
rep("core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkPreferences.kt",
'        "verbose_logging",\n        isDebugBuild,','        "verbose_logging",\n        false,')
rep("source-local/src/main/kotlin/tachiyomi/source/local/image/LocalCoverManager.kt",
"""    fun update(
        manga: SManga,
        inputStream: InputStream,
    ): UniFile? {
        val directory = fileSystem.getMangaDirectory(manga.url)
        if (directory == null) {
            inputStream.close()
            return null
        }
        val targetFile = find(manga.url) ?: directory.createFile(DEFAULT_COVER_NAME)!!
        inputStream.use { input ->
            targetFile.openOutputStream().use { output -> input.copyTo(output) }
        }
        DiskUtil.createNoMediaFile(directory, context)
        manga.thumbnail_url = targetFile.uri.toString()
        return targetFile
    }
""",
"""    // Waffil local-source policy: never write generated files into a user-selected manga folder.
    fun update(manga: SManga, inputStream: InputStream): UniFile? {
        inputStream.close()
        return null
    }
""")
local="source-local/src/main/kotlin/tachiyomi/source/local/LocalSource.kt"
rep(local,"                    noXmlFile?.delete()\n","")
rep(local,
"""                    // Replace with ComicInfo.xml file
                    val comicInfo = manga.getComicInfo()
                    mangaDir
                        .createFile(COMIC_INFO_FILE)
                        ?.openOutputStream()
                        ?.use {
                            val comicInfoString = xml.encodeToString(ComicInfo.serializer(), comicInfo)
                            it.write(comicInfoString.toByteArray())
                            legacyJsonDetailsFile.delete()
                        }
""",
"""                    // Waffil keeps legacy metadata read-only; no migration or deletion is performed.
""")
rep(local,
"""                noXmlFile == null -> {
                    val chapterArchives = mangaDirFiles.filter(Archive::isSupported)
                    val copiedFile = copyComicInfoFileFromChapters(chapterArchives, mangaDir)
                    if (copiedFile != null) {
                        setMangaDetailsFromComicInfoFile(copiedFile.openInputStream(), manga)
                    } else {
                        // Avoid re-scanning
                        mangaDir.createFile(".noxml")
                    }
                }
""",
"""                // Waffil does not copy metadata or create scan-marker files in user folders.
                noXmlFile == null -> Unit
""")
rep("core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt",
"""class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    private val size = pfd.statSize
""",
"""class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    private val size = pfd.statSize.also {
        require(it in 1L..MAX_ARCHIVE_INPUT_BYTES) { "Archive size is invalid or exceeds Waffil 256 MiB input limit" }
    }
""")
p=root/"core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt"
p.write_text(p.read_text()+"\nprivate const val MAX_ARCHIVE_INPUT_BYTES = 256L * 1024 * 1024\n")
rep("core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
"import java.io.InputStream\n","import java.io.InputStream\nimport java.io.IOException\n")
rep("core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
"    private val oneByteBuffer = ByteBuffer.allocateDirect(1)\n",
"    private val oneByteBuffer = ByteBuffer.allocateDirect(1)\n    private var entryCount = 0\n    private var entryBytesRead = 0L\n    private var totalBytesRead = 0L\n")
rep("core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
"        Archive.readData(archive, buffer)\n        buffer.flip()\n",
"""        Archive.readData(archive, buffer)
        buffer.flip()
        val count = buffer.remaining().toLong()
        entryBytesRead += count
        totalBytesRead += count
        if (entryBytesRead > MAX_ARCHIVE_ENTRY_BYTES || totalBytesRead > MAX_ARCHIVE_TOTAL_BYTES) {
            throw IOException("Archive exceeds Waffil decompressed data limits")
        }
""")
rep("core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt",
"""    fun getNextEntry(): MihonArchiveEntry? {
        return Archive.readNextHeader(archive).takeUnless { it == 0L }?.let { entry ->
""",
"""    fun getNextEntry(): MihonArchiveEntry? {
        return Archive.readNextHeader(archive).takeUnless { it == 0L }?.let { entry ->
            entryCount++
            if (entryCount > MAX_ARCHIVE_ENTRIES) throw IOException("Archive exceeds Waffil 20,000-entry limit")
            entryBytesRead = 0L
""")
p=root/"core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt"
p.write_text(p.read_text()+"\nprivate const val MAX_ARCHIVE_ENTRIES = 20_000\nprivate const val MAX_ARCHIVE_ENTRY_BYTES = 128L * 1024 * 1024\nprivate const val MAX_ARCHIVE_TOTAL_BYTES = 512L * 1024 * 1024\n")
modified=[
"core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkHelper.kt",
"core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkPreferences.kt",
"source-local/src/main/kotlin/tachiyomi/source/local/image/LocalCoverManager.kt",
local,
"core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt",
"core/archive/src/main/kotlin/mihon/core/archive/ArchiveInputStream.kt"]
for rel in modified:
    p=root/rel; lines=p.read_text().splitlines(True)
    if not any("Modified by Waffil for privacy/safety hardening" in x for x in lines):
        i=next((i for i,x in enumerate(lines) if x.startswith("package ")),None)
        if i is None: raise SystemExit("Missing package declaration: "+rel)
        lines.insert(i+1,"// Modified by Waffil for privacy/safety hardening; upstream Mihon code remains under Apache-2.0.\n")
        p.write_text("".join(lines))
(root/"README.md").write_text("""# Waffil Core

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
