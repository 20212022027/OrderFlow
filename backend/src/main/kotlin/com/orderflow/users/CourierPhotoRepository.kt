package com.orderflow.users

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.imageio.ImageIO
import javax.sql.DataSource

internal const val MAX_COURIER_PHOTO_BYTES = 2 * 1024 * 1024

// Validate real image data, cap decoded dimensions, strip metadata and normalize to PNG.
internal suspend fun normalizeCourierPhoto(bytes: ByteArray, mime: String): ByteArray? =
    withContext(Dispatchers.Default) {
        if (bytes.isEmpty() || bytes.size > MAX_COURIER_PHOTO_BYTES) return@withContext null
        try {
            val input = ImageIO.createImageInputStream(ByteArrayInputStream(bytes)) ?: return@withContext null
            input.use {
                val readers = ImageIO.getImageReaders(input)
                if (!readers.hasNext()) return@withContext null
                val reader = readers.next()
                try {
                    val format = reader.formatName.lowercase(java.util.Locale.ROOT)
                    if ((mime == "image/png" && format != "png") ||
                        (mime == "image/jpeg" && format !in setOf("jpeg", "jpg"))) return@withContext null
                    reader.setInput(input, true, true)
                    val w = reader.getWidth(0)
                    val h = reader.getHeight(0)
                    if (w !in 1..2048 || h !in 1..2048) return@withContext null
                    val decoded = reader.read(0) ?: return@withContext null
                    val scale = minOf(1.0, 512.0 / maxOf(w, h))
                    val clean = BufferedImage(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()), BufferedImage.TYPE_INT_RGB)
                    val graphics = clean.createGraphics()
                    try {
                        graphics.color = java.awt.Color.WHITE
                        graphics.fillRect(0, 0, clean.width, clean.height)
                        graphics.drawImage(decoded, 0, 0, clean.width, clean.height, null)
                    } finally { graphics.dispose() }
                    val out = ByteArrayOutputStream()
                    if (!ImageIO.write(clean, "png", out)) return@withContext null
                    out.toByteArray().takeIf { it.size <= MAX_COURIER_PHOTO_BYTES }
                } finally { reader.dispose() }
            }
        } catch (e: java.io.IOException) { null }
          catch (e: IllegalArgumentException) { null }
          catch (e: IndexOutOfBoundsException) { null }
    }

class CourierPhotoRepository(private val dataSource: DataSource) {
    suspend fun get(id: UUID): ByteArray? = withContext(Dispatchers.IO) {
        dataSource.connection.use { c ->
            c.prepareStatement("SELECT image_bytes FROM courier_profile_photos WHERE courier_id = ?").use { s ->
                s.setObject(1, id)
                s.executeQuery().use { r -> if (r.next()) r.getBytes(1) else null }
            }
        }
    }

    suspend fun update(id: UUID, managerId: UUID, bytes: ByteArray?): CourierLifecycleResult = withContext(Dispatchers.IO) {
        dataSource.connection.use { c ->
            c.autoCommit = false
            try {
                val current = c.prepareStatement("""
                    SELECT account_status, profile_image_url FROM users WHERE id = ? AND role = 'COURIER' FOR UPDATE
                """.trimIndent()).use { s ->
                    s.setObject(1, id)
                    s.executeQuery().use { r -> if (r.next()) r.getString(1) to r.getString(2) else null }
                }
                val result = when {
                    current == null -> CourierLifecycleResult.NotFound
                    current.first == "ARCHIVED" -> CourierLifecycleResult.Conflict("Archived courier must be restored first")
                    else -> {
                        val changed = if (bytes == null) {
                            val deleted = c.prepareStatement("DELETE FROM courier_profile_photos WHERE courier_id = ?").use { s ->
                                s.setObject(1, id); s.executeUpdate() == 1
                            }
                            deleted || current.second != null
                        } else {
                            c.prepareStatement("""
                                INSERT INTO courier_profile_photos(courier_id, image_bytes) VALUES (?, ?)
                                ON CONFLICT(courier_id) DO UPDATE SET image_bytes = EXCLUDED.image_bytes, updated_at = NOW()
                            """.trimIndent()).use { s -> s.setObject(1, id); s.setBytes(2, bytes); check(s.executeUpdate() == 1) }
                            true
                        }
                        if (changed) {
                            c.prepareStatement("UPDATE users SET profile_image_url = ?, updated_at = NOW() WHERE id = ?").use { s ->
                                s.setString(1, if (bytes == null) null else "/couriers/$id/photo")
                                s.setObject(2, id); check(s.executeUpdate() == 1)
                            }
                            c.recordCourierActivity(id, managerId, if (bytes == null) "PHOTO_REMOVED" else "PHOTO_UPDATED")
                        }
                        CourierLifecycleResult.Success(current.first, changed)
                    }
                }
                c.commit()
                result
            } catch (e: Exception) { c.rollback(); throw e }
        }
    }
}
