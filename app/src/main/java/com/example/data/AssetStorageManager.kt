package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.ZipInputStream

private const val TAG = "AssetStorageManager"

data class ImportedModelInspection(
    val asset: AvatarAssetEntity,
    val summary: String
)

data class ImportedVoiceInspection(
    val pack: VoicePackEntity,
    val summary: String
)

data class ImportedLlmResult(
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long
)

/**
 * Zero-permission Storage Access Framework (SAF) importer for custom rigged 3D models
 * (.glb / .gltf / .vrm), custom voice packs (.zip / .json / .wav / .mp3 / .ogg),
 * and on-device local LLM model files (.task / .litertlm / .bin).
 */
class AssetStorageManager(private val context: Context) {

    private val modelsDir: File get() = File(context.filesDir, "avatars").apply { mkdirs() }
    private val voicesDir: File get() = File(context.filesDir, "voice_packs").apply { mkdirs() }
    private val llmsDir: File get() = File(context.filesDir, "local_llms").apply { mkdirs() }

    private fun queryDisplayName(uri: Uri, fallback: String): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }

    suspend fun importRigged3DModel(uri: Uri): Result<ImportedModelInspection> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(uri, "custom_avatar.glb")
            val ext = rawName.substringAfterLast('.', "glb").lowercase()
            if (ext !in setOf("glb", "gltf", "vrm")) {
                error("Unsupported 3D format '.$ext'. Please choose a .glb, .gltf, or .vrm rigged model.")
            }

            val id = "model_${UUID.randomUUID().toString().take(8)}"
            val destFile = File(modelsDir, "${id}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Unable to read selected 3D file.")

            if (destFile.length() < 20L) {
                destFile.delete()
                error("Selected 3D model file is empty or corrupted.")
            }

            // Parse glTF 2.0 / GLB / VRM JSON chunk to inspect real bones, animations & morph targets
            val jsonText = extractGltfJson(destFile, ext)
            val morphTargets = linkedSetOf<String>()
            var boneCount = 0
            var animCount = 0

            if (jsonText != null) {
                runCatching {
                    val root = JSONObject(jsonText)
                    val meshes = root.optJSONArray("meshes")
                    if (meshes != null) {
                        for (i in 0 until meshes.length()) {
                            val mesh = meshes.optJSONObject(i) ?: continue
                            val extras = mesh.optJSONObject("extras")
                            val targetNames = extras?.optJSONArray("targetNames")
                            if (targetNames != null) {
                                for (t in 0 until targetNames.length()) {
                                    val name = targetNames.optString(t)
                                    if (name.isNotBlank()) morphTargets.add(name)
                                }
                            }
                        }
                    }
                    // Also inspect VRM blendShapeMaster / VRMC_vrm expressions
                    val extensions = root.optJSONObject("extensions")
                    val vrm0 = extensions?.optJSONObject("VRM")
                    val blendGroups = vrm0?.optJSONObject("blendShapeMaster")?.optJSONArray("blendShapeGroups")
                    if (blendGroups != null) {
                        for (i in 0 until blendGroups.length()) {
                            val preset = blendGroups.optJSONObject(i)?.optString("presetName")
                                ?: blendGroups.optJSONObject(i)?.optString("name")
                            if (!preset.isNullOrBlank()) morphTargets.add(preset)
                        }
                    }
                    val vrm1Expr = extensions?.optJSONObject("VRMC_vrm")
                        ?.optJSONObject("expressions")
                        ?.optJSONObject("preset")
                    vrm1Expr?.keys()?.forEach { key -> morphTargets.add(key) }

                    val skins = root.optJSONArray("skins")
                    if (skins != null) {
                        for (i in 0 until skins.length()) {
                            boneCount += skins.optJSONObject(i)?.optJSONArray("joints")?.length() ?: 0
                        }
                    }
                    animCount = root.optJSONArray("animations")?.length() ?: 0
                }.onFailure {
                    Log.w(TAG, "Partial glTF JSON parse warning", it)
                }
            }

            val displayName = rawName.substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifEmpty { "Imported 3D Rig" }

            val asset = AvatarAssetEntity(
                id = id,
                name = displayName,
                format = ext.uppercase(),
                filePath = destFile.absolutePath,
                fileSizeBytes = destFile.length(),
                morphTargetNamesCsv = morphTargets.joinToString(","),
                boneCount = boneCount,
                animationCount = animCount,
                styleKey = "custom_filament"
            )
            val summary = "Imported ${asset.format} (${formatFileSize(asset.fileSizeBytes)}) • " +
                "${morphTargets.size} blendshapes • $boneCount bones • $animCount animations"
            ImportedModelInspection(asset, summary)
        }
    }

    private fun extractGltfJson(file: File, ext: String): String? {
        if (ext == "gltf") {
            return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        }
        return runCatching {
            file.inputStream().use { stream ->
                val header = ByteArray(20)
                if (stream.read(header) < 20) return null
                val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val magic = bb.int
                // 0x46546C67 == "glTF"
                if (magic != 0x46546C67) return null
                bb.int // version
                bb.int // total length
                val chunkLength = bb.int
                val chunkType = bb.int
                // 0x4E4F534A == "JSON"
                if (chunkType != 0x4E4F534A || chunkLength <= 0 || chunkLength > 20_000_000) return null
                val jsonBytes = ByteArray(chunkLength)
                var offset = 0
                while (offset < chunkLength) {
                    val n = stream.read(jsonBytes, offset, chunkLength - offset)
                    if (n <= 0) break
                    offset += n
                }
                String(jsonBytes, 0, offset, Charsets.UTF_8)
            }
        }.getOrNull()
    }

    suspend fun importVoicePack(uri: Uri): Result<ImportedVoiceInspection> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(uri, "custom_voice_pack")
            val ext = rawName.substringAfterLast('.', "").lowercase()
            val id = "voice_${UUID.randomUUID().toString().take(8)}"
            val packDir = File(voicesDir, id).apply { mkdirs() }

            var packName = rawName.substringBeforeLast('.').replace('_', ' ').ifBlank { "Custom Voice Pack" }
            var localeTag = "en-US"
            var pitch = 1.0f
            var rate = 1.0f
            var endpointUrl = ""
            var modelName = "kokoro"
            var voiceId = "af_sky"
            var sourceType = "IMPORTED_AUDIO_PACK"
            var sampleAudioPath = ""

            when (ext) {
                "zip" -> {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        ZipInputStream(input).use { zis ->
                            var entry = zis.nextEntry
                            while (entry != null) {
                                if (!entry.isDirectory && !entry.name.contains("..")) {
                                    val cleanName = File(entry.name).name
                                    val outFile = File(packDir, cleanName)
                                    outFile.outputStream().use { out -> zis.copyTo(out) }
                                    when (cleanName.substringAfterLast('.', "").lowercase()) {
                                        "json" -> parseVoiceManifest(outFile.readText()) { n, loc, p, r, ep, m, v ->
                                            if (n.isNotBlank()) packName = n
                                            if (loc.isNotBlank()) localeTag = loc
                                            pitch = p
                                            rate = r
                                            if (ep.isNotBlank()) {
                                                endpointUrl = ep
                                                sourceType = "SELF_HOSTED_TTS_API"
                                            }
                                            if (m.isNotBlank()) modelName = m
                                            if (v.isNotBlank()) voiceId = v
                                        }
                                        "wav", "mp3", "ogg", "m4a" -> {
                                            if (sampleAudioPath.isEmpty()) sampleAudioPath = outFile.absolutePath
                                        }
                                    }
                                }
                                zis.closeEntry()
                                entry = zis.nextEntry
                            }
                        }
                    } ?: error("Unable to read voice pack archive.")
                }
                "json" -> {
                    val outFile = File(packDir, "voice_manifest.json")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        outFile.outputStream().use { out -> input.copyTo(out) }
                    } ?: error("Unable to read voice manifest JSON.")
                    parseVoiceManifest(outFile.readText()) { n, loc, p, r, ep, m, v ->
                        if (n.isNotBlank()) packName = n
                        if (loc.isNotBlank()) localeTag = loc
                        pitch = p
                        rate = r
                        if (ep.isNotBlank()) {
                            endpointUrl = ep
                            sourceType = "SELF_HOSTED_TTS_API"
                        }
                        if (m.isNotBlank()) modelName = m
                        if (v.isNotBlank()) voiceId = v
                    }
                }
                "wav", "mp3", "ogg", "m4a" -> {
                    val outFile = File(packDir, "sample.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        outFile.outputStream().use { out -> input.copyTo(out) }
                    } ?: error("Unable to read audio voice sample.")
                    sampleAudioPath = outFile.absolutePath
                }
                else -> error("Unsupported voice pack format '.$ext'. Import a .zip pack, .json manifest, or .wav/.mp3/.ogg clip.")
            }

            val pack = VoicePackEntity(
                id = id,
                name = packName,
                sourceType = sourceType,
                localeTag = localeTag,
                pitch = pitch.coerceIn(0.5f, 1.8f),
                speechRate = rate.coerceIn(0.5f, 1.8f),
                ttsEndpointUrl = endpointUrl,
                ttsModelName = modelName,
                ttsVoiceId = voiceId,
                localPackPath = packDir.absolutePath,
                sampleAudioPath = sampleAudioPath
            )
            val detail = when {
                endpointUrl.isNotBlank() -> "Configured self-hosted TTS voice '$packName' ($voiceId)"
                sampleAudioPath.isNotBlank() -> "Imported voice pack '$packName' with audio sample"
                else -> "Imported voice profile '$packName' ($localeTag)"
            }
            ImportedVoiceInspection(pack, detail)
        }
    }

    private fun parseVoiceManifest(
        rawJson: String,
        onParsed: (String, String, Float, Float, String, String, String) -> Unit
    ) {
        runCatching {
            val obj = JSONObject(rawJson)
            onParsed(
                obj.optString("name", ""),
                obj.optString("locale", "en-US"),
                obj.optDouble("pitch", 1.0).toFloat(),
                obj.optDouble("rate", 1.0).toFloat(),
                obj.optString("endpoint", obj.optString("ttsEndpointUrl", "")),
                obj.optString("model", "kokoro"),
                obj.optString("voice", "af_sky")
            )
        }
    }

    suspend fun importLocalLlmFile(uri: Uri): Result<ImportedLlmResult> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(uri, "local_model.task")
            val ext = rawName.substringAfterLast('.', "").lowercase()
            if (ext !in setOf("task", "litertlm", "bin", "gguf")) {
                error("Please select a MediaPipe/LiteRT (.task, .litertlm, .bin) local LLM file.")
            }
            val destFile = File(llmsDir, rawName.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Unable to read local LLM file.")
            ImportedLlmResult(
                filePath = destFile.absolutePath,
                fileName = rawName,
                sizeBytes = destFile.length()
            )
        }
    }

    fun deleteLocalFile(path: String) {
        if (path.isBlank()) return
        runCatching {
            val file = File(path)
            if (file.isDirectory) file.deleteRecursively() else file.delete()
        }
    }

    companion object {
        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "Built-in"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> String.format("%.1f MB", mb)
                kb >= 1.0 -> String.format("%.0f KB", kb)
                else -> "$bytes B"
            }
        }
    }
}
