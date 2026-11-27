package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight Material-style 24dp vector icons replacing the ~25MB material-icons-extended artifact
 * to keep CarePulse APK size compact and cold startup fast.
 */
object CareIcons {

    private fun icon(name: String, block: androidx.compose.ui.graphics.vector.ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()

    private val black = SolidColor(Color.Black)

    val Alarm: ImageVector by lazy {
        icon("Alarm") {
            path(fill = black) {
                moveTo(22f, 5.72f)
                lineTo(17.4f, 1.86f)
                lineTo(16.11f, 3.39f)
                lineTo(20.71f, 7.25f)
                lineTo(22f, 5.72f)
                close()
                moveTo(7.88f, 3.39f)
                lineTo(6.6f, 1.86f)
                lineTo(2f, 5.71f)
                lineTo(3.29f, 7.24f)
                lineTo(7.88f, 3.39f)
                close()
                moveTo(12.5f, 8f)
                horizontalLineTo(11f)
                verticalLineTo(14f)
                lineTo(15.75f, 16.85f)
                lineTo(16.5f, 15.62f)
                lineTo(12.5f, 13.25f)
                verticalLineTo(8f)
                close()
                moveTo(12f, 4f)
                curveTo(7.03f, 4f, 3f, 8.03f, 3f, 13f)
                curveTo(3f, 17.97f, 7.02f, 22f, 12f, 22f)
                curveTo(16.97f, 22f, 21f, 17.97f, 21f, 13f)
                curveTo(21f, 8.03f, 16.97f, 4f, 12f, 4f)
                close()
                moveTo(12f, 20f)
                curveTo(8.13f, 20f, 5f, 16.87f, 5f, 13f)
                curveTo(5f, 9.13f, 8.13f, 6f, 12f, 6f)
                curveTo(15.87f, 6f, 19f, 9.13f, 19f, 13f)
                curveTo(19f, 16.87f, 15.87f, 20f, 12f, 20f)
                close()
            }
        }
    }

    val Snooze: ImageVector by lazy {
        icon("Snooze") {
            path(fill = black) {
                moveTo(7.88f, 3.39f)
                lineTo(6.6f, 1.86f)
                lineTo(2f, 5.71f)
                lineTo(3.29f, 7.24f)
                lineTo(7.88f, 3.39f)
                close()
                moveTo(22f, 5.72f)
                lineTo(17.4f, 1.86f)
                lineTo(16.11f, 3.39f)
                lineTo(20.71f, 7.25f)
                lineTo(22f, 5.72f)
                close()
                moveTo(12f, 4f)
                curveTo(7.03f, 4f, 3f, 8.03f, 3f, 13f)
                curveTo(3f, 17.97f, 7.02f, 22f, 12f, 22f)
                curveTo(16.97f, 22f, 21f, 17.97f, 21f, 13f)
                curveTo(21f, 8.03f, 16.97f, 4f, 12f, 4f)
                close()
                moveTo(12f, 20f)
                curveTo(8.13f, 20f, 5f, 16.87f, 5f, 13f)
                curveTo(5f, 9.13f, 8.13f, 6f, 12f, 6f)
                curveTo(15.87f, 6f, 19f, 9.13f, 19f, 13f)
                curveTo(19f, 16.87f, 15.87f, 20f, 12f, 20f)
                close()
                moveTo(9f, 11f)
                horizontalLineTo(12.63f)
                lineTo(9f, 15.2f)
                verticalLineTo(17f)
                horizontalLineTo(15f)
                verticalLineTo(15f)
                horizontalLineTo(11.37f)
                lineTo(15f, 10.8f)
                verticalLineTo(9f)
                horizontalLineTo(9f)
                verticalLineTo(11f)
                close()
            }
        }
    }

    val History: ImageVector by lazy {
        icon("History") {
            path(fill = black) {
                moveTo(13f, 3f)
                curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f)
                horizontalLineTo(1f)
                lineTo(4.89f, 15.89f)
                lineTo(4.96f, 16.03f)
                lineTo(9f, 12f)
                horizontalLineTo(6f)
                curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f)
                curveTo(16.87f, 5f, 20f, 8.13f, 20f, 12f)
                curveTo(20f, 15.87f, 16.87f, 19f, 13f, 19f)
                curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f)
                lineTo(6.64f, 18.36f)
                curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
                curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f)
                curveTo(22f, 7.03f, 17.97f, 3f, 13f, 3f)
                close()
                moveTo(12f, 8f)
                verticalLineTo(13f)
                lineTo(16.28f, 15.54f)
                lineTo(17f, 14.33f)
                lineTo(13.5f, 12.25f)
                verticalLineTo(8f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val Medication: ImageVector by lazy {
        icon("Medication") {
            path(fill = black) {
                moveTo(6f, 3f)
                horizontalLineTo(18f)
                verticalLineTo(5f)
                horizontalLineTo(6f)
                verticalLineTo(3f)
                close()
                moveTo(17f, 6f)
                horizontalLineTo(7f)
                curveTo(5.9f, 6f, 5f, 6.9f, 5f, 8f)
                verticalLineTo(19f)
                curveTo(5f, 20.1f, 5.9f, 21f, 7f, 21f)
                horizontalLineTo(17f)
                curveTo(18.1f, 21f, 19f, 20.1f, 19f, 19f)
                verticalLineTo(8f)
                curveTo(19f, 6.9f, 18.1f, 6f, 17f, 6f)
                close()
                moveTo(16f, 15f)
                horizontalLineTo(13.5f)
                verticalLineTo(17.5f)
                horizontalLineTo(10.5f)
                verticalLineTo(15f)
                horizontalLineTo(8f)
                verticalLineTo(12f)
                horizontalLineTo(10.5f)
                verticalLineTo(9.5f)
                horizontalLineTo(13.5f)
                verticalLineTo(12f)
                horizontalLineTo(16f)
                verticalLineTo(15f)
                close()
            }
        }
    }

    val MedicalNotes: ImageVector by lazy {
        icon("MedicalNotes") {
            path(fill = black) {
                moveTo(19f, 3f)
                horizontalLineTo(14.82f)
                curveTo(14.4f, 1.84f, 13.3f, 1f, 12f, 1f)
                curveTo(10.7f, 1f, 9.6f, 1.84f, 9.18f, 3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                close()
                moveTo(12f, 3f)
                curveTo(12.55f, 3f, 13f, 3.45f, 13f, 4f)
                curveTo(13f, 4.55f, 12.55f, 5f, 12f, 5f)
                curveTo(11.45f, 5f, 11f, 4.55f, 11f, 4f)
                curveTo(11f, 3.45f, 11.45f, 3f, 12f, 3f)
                close()
                moveTo(16f, 14f)
                horizontalLineTo(13.5f)
                verticalLineTo(16.5f)
                horizontalLineTo(10.5f)
                verticalLineTo(14f)
                horizontalLineTo(8f)
                verticalLineTo(11f)
                horizontalLineTo(10.5f)
                verticalLineTo(8.5f)
                horizontalLineTo(13.5f)
                verticalLineTo(11f)
                horizontalLineTo(16f)
                verticalLineTo(14f)
                close()
            }
        }
    }

    val SosEmergency: ImageVector by lazy {
        icon("SosEmergency") {
            path(fill = black) {
                moveTo(12f, 2f)
                lineTo(4f, 5f)
                verticalLineTo(11.09f)
                curveTo(4f, 16.14f, 7.41f, 20.85f, 12f, 22f)
                curveTo(16.59f, 20.85f, 20f, 16.14f, 20f, 11.09f)
                verticalLineTo(5f)
                lineTo(12f, 2f)
                close()
                moveTo(13f, 16f)
                horizontalLineTo(11f)
                verticalLineTo(14f)
                horizontalLineTo(13f)
                verticalLineTo(16f)
                close()
                moveTo(13f, 12f)
                horizontalLineTo(11f)
                verticalLineTo(7f)
                horizontalLineTo(13f)
                verticalLineTo(12f)
                close()
            }
        }
    }

    val Science: ImageVector by lazy {
        icon("Science") {
            path(fill = black) {
                moveTo(19.8f, 18.4f)
                lineTo(14f, 10.67f)
                verticalLineTo(6.5f)
                lineTo(15.35f, 4.81f)
                curveTo(15.61f, 4.48f, 15.38f, 4f, 14.96f, 4f)
                horizontalLineTo(9.04f)
                curveTo(8.62f, 4f, 8.39f, 4.48f, 8.65f, 4.81f)
                lineTo(10f, 6.5f)
                verticalLineTo(10.67f)
                lineTo(4.2f, 18.4f)
                curveTo(3.71f, 19.06f, 4.18f, 20f, 5f, 20f)
                horizontalLineTo(19f)
                curveTo(19.82f, 20f, 20.29f, 19.06f, 19.8f, 18.4f)
                close()
            }
        }
    }

    val Description: ImageVector by lazy {
        icon("Description") {
            path(fill = black) {
                moveTo(14f, 2f)
                horizontalLineTo(6f)
                curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
                verticalLineTo(20f)
                curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f)
                horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                verticalLineTo(8f)
                lineTo(14f, 2f)
                close()
                moveTo(16f, 18f)
                horizontalLineTo(8f)
                verticalLineTo(16f)
                horizontalLineTo(16f)
                verticalLineTo(18f)
                close()
                moveTo(16f, 14f)
                horizontalLineTo(8f)
                verticalLineTo(12f)
                horizontalLineTo(16f)
                verticalLineTo(14f)
                close()
                moveTo(13f, 9f)
                verticalLineTo(3.5f)
                lineTo(18.5f, 9f)
                horizontalLineTo(13f)
                close()
            }
        }
    }

    val PhotoLibrary: ImageVector by lazy {
        icon("PhotoLibrary") {
            path(fill = black) {
                moveTo(22f, 16f)
                verticalLineTo(4f)
                curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f)
                horizontalLineTo(8f)
                curveTo(6.9f, 2f, 6f, 2.9f, 6f, 4f)
                verticalLineTo(16f)
                curveTo(6f, 17.1f, 6.9f, 18f, 8f, 18f)
                horizontalLineTo(20f)
                curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f)
                close()
                moveTo(11f, 12f)
                lineTo(13.03f, 14.71f)
                lineTo(16f, 11f)
                lineTo(20f, 16f)
                horizontalLineTo(8f)
                lineTo(11f, 12f)
                close()
                moveTo(2f, 6f)
                verticalLineTo(20f)
                curveTo(2f, 21.1f, 2.9f, 22f, 4f, 22f)
                horizontalLineTo(18f)
                verticalLineTo(20f)
                horizontalLineTo(4f)
                verticalLineTo(6f)
                horizontalLineTo(2f)
                close()
            }
        }
    }

    val UploadFile: ImageVector by lazy {
        icon("UploadFile") {
            path(fill = black) {
                moveTo(14f, 2f)
                horizontalLineTo(6f)
                curveTo(4.9f, 2f, 4.01f, 2.9f, 4.01f, 4f)
                lineTo(4f, 20f)
                curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f)
                horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                verticalLineTo(8f)
                lineTo(14f, 2f)
                close()
                moveTo(13f, 15f)
                verticalLineTo(19f)
                horizontalLineTo(11f)
                verticalLineTo(15f)
                horizontalLineTo(8f)
                lineTo(12.01f, 11f)
                lineTo(16f, 15f)
                horizontalLineTo(13f)
                close()
                moveTo(13f, 9f)
                verticalLineTo(3.5f)
                lineTo(18.5f, 9f)
                horizontalLineTo(13f)
                close()
            }
        }
    }

    val EventAvailable: ImageVector by lazy {
        icon("EventAvailable") {
            path(fill = black) {
                moveTo(16.53f, 11.06f)
                lineTo(15.47f, 10f)
                lineTo(10.59f, 14.88f)
                lineTo(8.47f, 12.76f)
                lineTo(7.41f, 13.82f)
                lineTo(10.59f, 17f)
                lineTo(16.53f, 11.06f)
                close()
                moveTo(19f, 3f)
                horizontalLineTo(18f)
                verticalLineTo(1f)
                horizontalLineTo(16f)
                verticalLineTo(3f)
                horizontalLineTo(8f)
                verticalLineTo(1f)
                horizontalLineTo(6f)
                verticalLineTo(3f)
                horizontalLineTo(5f)
                curveTo(3.89f, 3f, 3.01f, 3.9f, 3.01f, 5f)
                lineTo(3f, 19f)
                curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                close()
                moveTo(19f, 19f)
                horizontalLineTo(5f)
                verticalLineTo(8f)
                horizontalLineTo(19f)
                verticalLineTo(19f)
                close()
            }
        }
    }

    val NotificationsActive: ImageVector by lazy {
        icon("NotificationsActive") {
            path(fill = black) {
                moveTo(7.58f, 4.08f)
                lineTo(6.15f, 2.65f)
                curveTo(3.75f, 4.48f, 2.17f, 7.3f, 2.03f, 10.5f)
                horizontalLineTo(4.03f)
                curveTo(4.18f, 7.85f, 5.54f, 5.53f, 7.58f, 4.08f)
                close()
                moveTo(19.97f, 10.5f)
                horizontalLineTo(21.97f)
                curveTo(21.82f, 7.3f, 20.24f, 4.48f, 17.85f, 2.65f)
                lineTo(16.43f, 4.08f)
                curveTo(18.45f, 5.53f, 19.82f, 7.85f, 19.97f, 10.5f)
                close()
                moveTo(18f, 11f)
                curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f)
                verticalLineTo(4f)
                curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
                curveTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4f)
                verticalLineTo(4.68f)
                curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f)
                verticalLineTo(16f)
                lineTo(4f, 18f)
                verticalLineTo(19f)
                horizontalLineTo(20f)
                verticalLineTo(18f)
                lineTo(18f, 16f)
                verticalLineTo(11f)
                close()
                moveTo(12f, 22f)
                curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f)
                horizontalLineTo(10f)
                curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f)
                close()
            }
        }
    }

    val MyLocation: ImageVector by lazy {
        icon("MyLocation") {
            path(fill = black) {
                moveTo(12f, 8f)
                curveTo(9.79f, 8f, 8f, 9.79f, 8f, 12f)
                curveTo(8f, 14.21f, 9.79f, 16f, 12f, 16f)
                curveTo(14.21f, 16f, 16f, 14.21f, 16f, 12f)
                curveTo(16f, 9.79f, 14.21f, 8f, 12f, 8f)
                close()
                moveTo(20.94f, 11f)
                curveTo(20.48f, 6.83f, 17.17f, 3.52f, 13f, 3.06f)
                verticalLineTo(1f)
                horizontalLineTo(11f)
                verticalLineTo(3.06f)
                curveTo(6.83f, 3.52f, 3.52f, 6.83f, 3.06f, 11f)
                horizontalLineTo(1f)
                verticalLineTo(13f)
                horizontalLineTo(3.06f)
                curveTo(3.52f, 17.17f, 6.83f, 20.48f, 11f, 20.94f)
                verticalLineTo(23f)
                horizontalLineTo(13f)
                verticalLineTo(20.94f)
                curveTo(17.17f, 20.48f, 20.48f, 17.17f, 20.94f, 13f)
                horizontalLineTo(23f)
                verticalLineTo(11f)
                horizontalLineTo(20.94f)
                close()
                moveTo(12f, 19f)
                curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
                curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
                curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
                curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
                close()
            }
        }
    }

    val Sms: ImageVector by lazy {
        icon("Sms") {
            path(fill = black) {
                moveTo(20f, 2f)
                horizontalLineTo(4f)
                curveTo(2.9f, 2f, 2f, 2.9f, 2f, 4f)
                verticalLineTo(22f)
                lineTo(6f, 18f)
                horizontalLineTo(20f)
                curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f)
                verticalLineTo(4f)
                curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f)
                close()
                moveTo(9f, 11f)
                horizontalLineTo(7f)
                verticalLineTo(9f)
                horizontalLineTo(9f)
                verticalLineTo(11f)
                close()
                moveTo(13f, 11f)
                horizontalLineTo(11f)
                verticalLineTo(9f)
                horizontalLineTo(13f)
                verticalLineTo(11f)
                close()
                moveTo(17f, 11f)
                horizontalLineTo(15f)
                verticalLineTo(9f)
                horizontalLineTo(17f)
                verticalLineTo(11f)
                close()
            }
        }
    }

    val Diversity: ImageVector by lazy {
        icon("Diversity") {
            path(fill = black) {
                moveTo(16f, 11f)
                curveTo(17.66f, 11f, 18.99f, 9.66f, 18.99f, 8f)
                curveTo(18.99f, 6.34f, 17.66f, 5f, 16f, 5f)
                curveTo(14.34f, 5f, 13f, 6.34f, 13f, 8f)
                curveTo(13f, 9.66f, 14.34f, 11f, 16f, 11f)
                close()
                moveTo(8f, 11f)
                curveTo(9.66f, 11f, 10.99f, 9.66f, 10.99f, 8f)
                curveTo(10.99f, 6.34f, 9.66f, 5f, 8f, 5f)
                curveTo(6.34f, 5f, 5f, 6.34f, 5f, 8f)
                curveTo(5f, 9.66f, 6.34f, 11f, 8f, 11f)
                close()
                moveTo(8f, 13f)
                curveTo(5.67f, 13f, 1f, 14.17f, 1f, 16.5f)
                verticalLineTo(19f)
                horizontalLineTo(15f)
                verticalLineTo(16.5f)
                curveTo(15f, 14.17f, 10.33f, 13f, 8f, 13f)
                close()
                moveTo(16f, 13f)
                curveTo(15.71f, 13f, 15.38f, 13.02f, 15.03f, 13.05f)
                curveTo(16.19f, 13.89f, 17f, 15.02f, 17f, 16.5f)
                verticalLineTo(19f)
                horizontalLineTo(23f)
                verticalLineTo(16.5f)
                curveTo(23f, 14.17f, 18.33f, 13f, 16f, 13f)
                close()
            }
        }
    }

    val Fingerprint: ImageVector by lazy {
        icon("Fingerprint") {
            path(
                fill = null,
                stroke = black,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 11f)
                verticalLineTo(15f)
                moveTo(8f, 15f)
                curveTo(8f, 11f, 9.5f, 8f, 12f, 8f)
                curveTo(14.5f, 8f, 16f, 11f, 16f, 16f)
                moveTo(5f, 13f)
                curveTo(5f, 8.5f, 8f, 5f, 12f, 5f)
                curveTo(16f, 5f, 19f, 8.5f, 19f, 14f)
                moveTo(10f, 19f)
                curveTo(11.5f, 19f, 12f, 17.5f, 12f, 16f)
            }
        }
    }

    val VerifiedUser: ImageVector by lazy {
        icon("VerifiedUser") {
            path(fill = black) {
                moveTo(12f, 1f)
                lineTo(3f, 5f)
                verticalLineTo(11f)
                curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
                curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f)
                verticalLineTo(5f)
                lineTo(12f, 1f)
                close()
                moveTo(10f, 17f)
                lineTo(6f, 13f)
                lineTo(7.41f, 11.59f)
                lineTo(10f, 14.17f)
                lineTo(16.59f, 7.58f)
                lineTo(18f, 9f)
                lineTo(10f, 17f)
                close()
            }
        }
    }

    val Key: ImageVector by lazy {
        icon("Key") {
            path(fill = black) {
                moveTo(12.65f, 10f)
                curveTo(11.83f, 7.67f, 9.61f, 6f, 7f, 6f)
                curveTo(3.69f, 6f, 1f, 8.69f, 1f, 12f)
                curveTo(1f, 15.31f, 3.69f, 18f, 7f, 18f)
                curveTo(9.61f, 18f, 11.83f, 16.33f, 12.65f, 14f)
                horizontalLineTo(17f)
                verticalLineTo(18f)
                horizontalLineTo(21f)
                verticalLineTo(14f)
                horizontalLineTo(23f)
                verticalLineTo(10f)
                horizontalLineTo(12.65f)
                close()
                moveTo(7f, 14f)
                curveTo(5.9f, 14f, 5f, 13.1f, 5f, 12f)
                curveTo(5f, 10.9f, 5.9f, 10f, 7f, 10f)
                curveTo(8.1f, 10f, 9f, 10.9f, 9f, 12f)
                curveTo(9f, 13.1f, 8.1f, 14f, 7f, 14f)
                close()
            }
        }
    }

    val Login: ImageVector by lazy {
        icon("Login") {
            path(fill = black) {
                moveTo(11f, 7f)
                lineTo(9.6f, 8.4f)
                lineTo(12.2f, 11f)
                horizontalLineTo(2f)
                verticalLineTo(13f)
                horizontalLineTo(12.2f)
                lineTo(9.6f, 15.6f)
                lineTo(11f, 17f)
                lineTo(16f, 12f)
                lineTo(11f, 7f)
                close()
                moveTo(20f, 19f)
                horizontalLineTo(12f)
                verticalLineTo(21f)
                horizontalLineTo(20f)
                curveTo(21.1f, 21f, 22f, 20.1f, 22f, 19f)
                verticalLineTo(5f)
                curveTo(22f, 3.9f, 21.1f, 3f, 20f, 3f)
                horizontalLineTo(12f)
                verticalLineTo(5f)
                horizontalLineTo(20f)
                verticalLineTo(19f)
                close()
            }
        }
    }

    val FormatSize: ImageVector by lazy {
        icon("FormatSize") {
            path(fill = black) {
                moveTo(9f, 4f)
                verticalLineTo(7f)
                horizontalLineTo(14f)
                verticalLineTo(19f)
                horizontalLineTo(17f)
                verticalLineTo(7f)
                horizontalLineTo(22f)
                verticalLineTo(4f)
                horizontalLineTo(9f)
                close()
                moveTo(3f, 12f)
                horizontalLineTo(6f)
                verticalLineTo(19f)
                horizontalLineTo(9f)
                verticalLineTo(12f)
                horizontalLineTo(12f)
                verticalLineTo(9f)
                horizontalLineTo(3f)
                verticalLineTo(12f)
                close()
            }
        }
    }

    val SupportAgent: ImageVector by lazy {
        icon("SupportAgent") {
            path(fill = black) {
                moveTo(21f, 12.22f)
                curveTo(21f, 6.73f, 16.74f, 3f, 12f, 3f)
                curveTo(7.31f, 3f, 3f, 6.65f, 3f, 12.28f)
                curveTo(2.4f, 12.62f, 2f, 13.26f, 2f, 14f)
                verticalLineTo(16f)
                curveTo(2f, 17.1f, 2.9f, 18f, 4f, 18f)
                horizontalLineTo(5f)
                verticalLineTo(11.9f)
                curveTo(5f, 8.03f, 8.13f, 4.9f, 12f, 4.9f)
                curveTo(15.87f, 4.9f, 19f, 8.03f, 19f, 11.9f)
                verticalLineTo(19f)
                horizontalLineTo(11f)
                verticalLineTo(21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(17.78f)
                curveTo(21.59f, 17.47f, 22f, 16.86f, 22f, 16.14f)
                verticalLineTo(13.84f)
                curveTo(22f, 13.14f, 21.59f, 12.53f, 21f, 12.22f)
                close()
            }
        }
    }

    val CloudDone: ImageVector by lazy {
        icon("CloudDone") {
            path(fill = black) {
                moveTo(19.35f, 10.04f)
                curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
                curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
                curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
                curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f)
                horizontalLineTo(19f)
                curveTo(21.76f, 20f, 24f, 17.76f, 24f, 15f)
                curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f)
                close()
                moveTo(10f, 17f)
                lineTo(6.5f, 13.5f)
                lineTo(7.91f, 12.09f)
                lineTo(10f, 14.17f)
                lineTo(15.18f, 9f)
                lineTo(16.59f, 10.41f)
                lineTo(10f, 17f)
                close()
            }
        }
    }

    val CloudSync: ImageVector by lazy {
        icon("CloudSync") {
            path(fill = black) {
                moveTo(19.35f, 10.04f)
                curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
                curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
                curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
                curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f)
                horizontalLineTo(19f)
                curveTo(21.76f, 20f, 24f, 17.76f, 24f, 15f)
                curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f)
                close()
                moveTo(17f, 13f)
                lineTo(13f, 17f)
                verticalLineTo(14f)
                horizontalLineTo(9f)
                verticalLineTo(12f)
                horizontalLineTo(13f)
                verticalLineTo(9f)
                lineTo(17f, 13f)
                close()
            }
        }
    }

    val LocalFire: ImageVector by lazy {
        icon("LocalFire") {
            path(fill = black) {
                moveTo(13.5f, 0.67f)
                curveTo(13.5f, 0.67f, 14.24f, 3.32f, 14.24f, 5.47f)
                curveTo(14.24f, 7.53f, 12.89f, 9.2f, 10.83f, 9.2f)
                curveTo(8.76f, 9.2f, 7.2f, 7.53f, 7.2f, 5.47f)
                lineTo(7.23f, 5.11f)
                curveTo(5.21f, 7.51f, 4f, 10.62f, 4f, 14f)
                curveTo(4f, 18.42f, 7.58f, 22f, 12f, 22f)
                curveTo(16.42f, 22f, 20f, 18.42f, 20f, 14f)
                curveTo(20f, 8.6f, 17.41f, 3.8f, 13.5f, 0.67f)
                close()
            }
        }
    }

    val Sparkle: ImageVector by lazy {
        icon("Sparkle") {
            path(fill = black) {
                moveTo(19f, 9f)
                lineTo(20.25f, 6.25f)
                lineTo(23f, 5f)
                lineTo(20.25f, 3.75f)
                lineTo(19f, 1f)
                lineTo(17.75f, 3.75f)
                lineTo(15f, 5f)
                lineTo(17.75f, 6.25f)
                lineTo(19f, 9f)
                close()
                moveTo(11.5f, 9.5f)
                lineTo(9f, 4f)
                lineTo(6.5f, 9.5f)
                lineTo(1f, 12f)
                lineTo(6.5f, 14.5f)
                lineTo(9f, 20f)
                lineTo(11.5f, 14.5f)
                lineTo(17f, 12f)
                lineTo(11.5f, 9.5f)
                close()
            }
        }
    }

    val CancelCircle: ImageVector by lazy {
        icon("CancelCircle") {
            path(fill = black, pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2f)
                curveTo(6.47f, 2f, 2f, 6.47f, 2f, 12f)
                curveTo(2f, 17.53f, 6.47f, 22f, 12f, 22f)
                curveTo(17.53f, 22f, 22f, 17.53f, 22f, 12f)
                curveTo(22f, 6.47f, 17.53f, 2f, 12f, 2f)
                close()
                moveTo(17f, 15.59f)
                lineTo(15.59f, 17f)
                lineTo(12f, 13.41f)
                lineTo(8.41f, 17f)
                lineTo(7f, 15.59f)
                lineTo(10.59f, 12f)
                lineTo(7f, 8.41f)
                lineTo(8.41f, 7f)
                lineTo(12f, 10.59f)
                lineTo(15.59f, 7f)
                lineTo(17f, 8.41f)
                lineTo(13.41f, 12f)
                lineTo(17f, 15.59f)
                close()
            }
        }
    }

    val RemoveCircle: ImageVector by lazy {
        icon("RemoveCircle") {
            path(fill = black, pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
                curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
                curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
                close()
                moveTo(7f, 11f)
                verticalLineTo(13f)
                horizontalLineTo(17f)
                verticalLineTo(11f)
                horizontalLineTo(7f)
                close()
            }
        }
    }

    val Inventory: ImageVector by lazy {
        icon("Inventory") {
            path(fill = black) {
                moveTo(20f, 2f)
                horizontalLineTo(4f)
                curveTo(3f, 2f, 2f, 2.9f, 2f, 4f)
                verticalLineTo(7.01f)
                curveTo(2f, 7.73f, 2.43f, 8.35f, 3f, 8.7f)
                verticalLineTo(20f)
                curveTo(3f, 21.1f, 4.1f, 22f, 5f, 22f)
                horizontalLineTo(19f)
                curveTo(19.9f, 22f, 21f, 21.1f, 21f, 20f)
                verticalLineTo(8.7f)
                curveTo(21.57f, 8.35f, 22f, 7.73f, 22f, 7.01f)
                verticalLineTo(4f)
                curveTo(22f, 2.9f, 21f, 2f, 20f, 2f)
                close()
                moveTo(15f, 14f)
                horizontalLineTo(9f)
                verticalLineTo(12f)
                horizontalLineTo(15f)
                verticalLineTo(14f)
                close()
                moveTo(20f, 7f)
                horizontalLineTo(4f)
                verticalLineTo(4f)
                horizontalLineTo(20f)
                verticalLineTo(7f)
                close()
            }
        }
    }
}
