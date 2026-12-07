package com.mjolnir.tijori.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Material glyphs that live in the extended icon set, which the app does not depend on.

private fun glyph(name: String, pathData: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(pathData = PathParser().parsePathString(pathData).toNodes(), fill = SolidColor(Color.Black))
        .build()

/** "Picture as PDF". */
val PdfIcon: ImageVector by lazy {
    glyph(
        "Filled.PictureAsPdf",
        "M20,2L8,2c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2L22,4c0,-1.1 -0.9,-2 -2,-2zM9.5,11.5c0,0.83 " +
            "-0.67,1.5 -1.5,1.5L7,13v2L5.5,15L5.5,9L8,9c0.83,0 1.5,0.67 1.5,1.5v1zM14.5,13.5c0,0.83 -0.67,1.5 -1.5,1.5h-2.5" +
            "L10.5,9L13,9c0.83,0 1.5,0.67 1.5,1.5v3zM18.5,10.5L17,10.5v1h1.5L18.5,13L17,13v2h-1.5L15.5,9h3v1.5zM12,13.5h1v-3h-1" +
            "v3zM7,10.5h1v1L7,11.5v-1zM4,6L2,6v14c0,1.1 0.9,2 2,2h14v-2L4,20L4,6z",
    )
}

/** "Archive" (box with a down arrow). */
val ArchiveIcon: ImageVector by lazy {
    glyph(
        "Filled.Archive",
        "M20.54,5.23l-1.39,-1.68C18.88,3.21 18.47,3 18,3L6,3c-0.47,0 -0.88,0.21 -1.16,0.55L3.46,5.23C3.17,5.57 3,6.02 3,6.5" +
            "L3,19c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2L21,6.5c0,-0.48 -0.17,-0.93 -0.46,-1.27zM12,17.5L6.5,12L10,12v-2h4v2h3.5" +
            "L12,17.5zM5.12,5l0.81,-1h12l0.94,1L5.12,5z",
    )
}

/** "Unarchive" (box with an up arrow). */
val UnarchiveIcon: ImageVector by lazy {
    glyph(
        "Filled.Unarchive",
        "M20.55,5.22l-1.39,-1.68C18.88,3.21 18.47,3 18,3L6,3c-0.47,0 -0.88,0.21 -1.15,0.55L3.46,5.22C3.17,5.57 3,6.01 3,6.5" +
            "L3,19c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2L21,6.5c0,-0.49 -0.17,-0.93 -0.45,-1.28zM12,9.5l5.5,5.5L14,15v2h-4v-2" +
            "L6.5,15L12,9.5zM5.12,5l0.81,-1h12l0.94,1L5.12,5z",
    )
}

/** "Content copy". */
val CopyIcon: ImageVector by lazy {
    glyph(
        "Filled.ContentCopy",
        "M16,1L4,1c-1.1,0 -2,0.9 -2,2v14h2L4,3h12L16,1zM19,5L8,5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2" +
            "L21,7c0,-1.1 -0.9,-2 -2,-2zM19,21L8,21L8,7h11v14z",
    )
}

/** "Download" (arrow into a tray). */
val DownloadIcon: ImageVector by lazy {
    glyph("Filled.Download", "M5,20h14v-2H5V20zM19,9h-4V3H9v6H5l7,7L19,9z")
}
