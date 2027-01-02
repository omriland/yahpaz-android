package com.yahpz.responder

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val ICON_GRID = 24f
private const val ICON_STROKE = 1.8f

/** One line icon on a 24 grid. Drawn for right-to-left reading, so it is never mirrored. */
private fun lineIcon(name: String, vararg paths: String, filled: Boolean = false): ImageVector {
    val builder = ImageVector.Builder(name, ICON_GRID.dp, ICON_GRID.dp, ICON_GRID, ICON_GRID)
    paths.forEach { path ->
        builder.addPath(
            pathData = addPathNodes(path),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = ICON_STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return builder.build()
}

/** The app's icon set, from the redesign. */
object YzIcons {
    val Document: ImageVector by lazy { lineIcon("Document", "M6 3h8l5 5v13H6z", "M14 3v5h5M9 13h7M9 17h5") }
    val Home: ImageVector by lazy {
        lineIcon(
            "Home",
            "M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z",
        )
    }
    val Events: ImageVector by lazy {
        lineIcon(
            "Events",
            "M7 4h10a2 2 0 0 1 2 2v13a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-13a2 2 0 0 1 2 -2z",
            "M9 4V3h6v1M9 10h6M9 14h6M9 18h3",
        )
    }
    val Shifts: ImageVector by lazy {
        lineIcon(
            "Shifts",
            "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2z",
            "M3 10h18M8 3v4M16 3v4",
        )
    }
    val People: ImageVector by lazy {
        lineIcon(
            "People",
            "M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z",
            "M2.5 20c.6-3.4 3.2-5.5 6.5-5.5s5.9 2.1 6.5 5.5M16 4.6a3.5 3.5 0 0 1 0 6.8M18.5 14.9c1.6.8 2.7 2.5 3 5.1",
        )
    }
    val More: ImageVector by lazy {
        lineIcon(
            "More",
            "M3.8 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z",
            "M10.8 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z",
            "M17.8 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z",
        )
    }
    val Dots: ImageVector by lazy {
        lineIcon(
            "Dots",
            "M10.8 5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z",
            "M10.8 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z",
            "M10.8 19a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z",
        )
    }
    val Search: ImageVector by lazy {
        lineIcon(
            "Search",
            "M4 11a7 7 0 1 0 14 0a7 7 0 1 0 -14 0z",
            "m20 20-3.5-3.5",
        )
    }
    val Back: ImageVector by lazy {
        lineIcon(
            "Back",
            "M5 12h14M13 6l6 6-6 6",
        )
    }
    val Chevron: ImageVector by lazy {
        lineIcon(
            "Chevron",
            "m14 6-6 6 6 6",
        )
    }
    val Up: ImageVector by lazy {
        lineIcon(
            "Up",
            "m6 15 6-6 6 6",
        )
    }
    val Down: ImageVector by lazy {
        lineIcon(
            "Down",
            "m6 9 6 6 6-6",
        )
    }
    val Plus: ImageVector by lazy {
        lineIcon(
            "Plus",
            "M12 5v14M5 12h14",
        )
    }
    val Close: ImageVector by lazy {
        lineIcon(
            "Close",
            "M6 6l12 12M18 6 6 18",
        )
    }
    val Check: ImageVector by lazy {
        lineIcon(
            "Check",
            "m5 12.5 4.5 4.5L19 7.5",
        )
    }
    val Camera: ImageVector by lazy {
        lineIcon(
            "Camera",
            "M4 8h3l1.5-2.5h7L17 8h3a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z",
            "M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z",
        )
    }
    val Image: ImageVector by lazy {
        lineIcon(
            "Image",
            "M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2z",
            "M7.5 9.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z",
            "m4 18 5.5-5 4 3.5 3-2.5L21 17",
        )
    }
    val Pin: ImageVector by lazy {
        lineIcon(
            "Pin",
            "M12 21s7-6.2 7-11.5a7 7 0 1 0-14 0C5 14.8 12 21 12 21z",
            "M9.5 9.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z",
        )
    }
    val Navigate: ImageVector by lazy {
        lineIcon(
            "Navigate",
            "M20.5 3.5 3.5 10.3l7 2.7 2.7 7z",
        )
    }
    val Phone: ImageVector by lazy {
        lineIcon(
            "Phone",
            "M6 3h3l1.5 4.5L8.3 9a12 12 0 0 0 6.7 6.7l1.5-2.2L21 15v3a3 3 0 0 1-3 3C10.3 21 3 13.7 3 6a3 3 0 0 1 3-3z",
        )
    }
    val Chat: ImageVector by lazy {
        lineIcon(
            "Chat",
            "M12 20a8.5 8.5 0 1 0-7.6-4.7L3.5 20.5l5.2-.9A8.5 8.5 0 0 0 12 20z",
        )
    }
    val Star: ImageVector by lazy {
        lineIcon(
            "Star",
            "m12 3 2.7 5.8 6.3.8-4.6 4.3 1.2 6.2L12 17l-5.6 3.1 1.2-6.2L3 9.6l6.3-.8z",
        )
    }
    val Filter: ImageVector by lazy {
        lineIcon(
            "Filter",
            "M4 7h10M18 7h2M4 17h2M10 17h10",
            "M14 7a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z",
            "M6 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z",
        )
    }
    val Edit: ImageVector by lazy {
        lineIcon(
            "Edit",
            "M4 20h4L19.5 8.5a2.1 2.1 0 0 0-3-3L5 17z",
            "m14.5 7.5 3 3",
        )
    }
    val Archive: ImageVector by lazy {
        lineIcon(
            "Archive",
            "M4 4.5h16v4H4zM5.5 8.5V19h13V8.5M10 12.5h4",
        )
    }
    val Mail: ImageVector by lazy {
        lineIcon(
            "Mail",
            "M3.5 6.5h17v11h-17z",
            "m4 7 8 6.5L20 7",
        )
    }
    val Gear: ImageVector by lazy {
        lineIcon(
            "Gear",
            "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z",
            "M12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6l1.8 1.8M16.6 16.6l1.8 1.8M5.6 18.4l1.8-1.8M16.6 7.4l1.8-1.8",
        )
    }
    val Device: ImageVector by lazy {
        lineIcon(
            "Device",
            "M9 3h6a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2z",
            "M11 18h2",
        )
    }
    val Torch: ImageVector by lazy {
        lineIcon(
            "Torch",
            "M8 3h8v3.5l-2 3V20h-4V9.5l-2-3zM8 6.5h8M12 12v2.5",
        )
    }
    val Assign: ImageVector by lazy {
        lineIcon(
            "Assign",
            "M6.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z",
            "M3.5 19.5c.8-3.4 3.3-5 6.5-5 1.4 0 2.7.3 3.7.9M18 13.5v6M15 16.5h6",
        )
    }
    val WhatsApp: ImageVector by lazy {
        lineIcon(
            "WhatsApp",
            "M3 21l1.65-3.8a9 9 0 1 1 3.4 2.9z",
            "M9 10a.5.5 0 0 0 1 0v-1a.5.5 0 0 0-1 0v1a5 5 0 0 0 5 5h1a.5.5 0 0 0 0-1h-1a.5.5 0 0 0 0 1",
        )
    }
    val Cone: ImageVector by lazy {
        lineIcon(
            "Cone",
            "M9.5 4h5l4 14h-13zM7.8 10.5h8.4M6.6 14.5h10.8M4 20h16",
        )
    }
    val Trash: ImageVector by lazy {
        lineIcon(
            "Trash",
            "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3",
        )
    }
    val Clock: ImageVector by lazy {
        lineIcon(
            "Clock",
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z",
            "M12 7v5l3 2",
        )
    }
    val Offline: ImageVector by lazy {
        lineIcon(
            "Offline",
            "M3 3l18 18M8.5 16.5a5 5 0 0 1 7 0M5 13a10 10 0 0 1 4.2-2.6M19 13a10 10 0 0 0-5-2.8M2 9.5a15 15 0 0 1 4.3-2.8M22 9.5A15 15 0 0 0 10.3 5.1",
            "M11.2 20a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0z",
        )
    }
    val Refresh: ImageVector by lazy {
        lineIcon(
            "Refresh",
            "M20 11a8 8 0 0 0-14.5-4.5L4 8M4 4v4h4M4 13a8 8 0 0 0 14.5 4.5L20 16M20 20v-4h-4",
        )
    }
    val Car: ImageVector by lazy {
        lineIcon(
            "Car",
            "M5 16.5V19M19 16.5V19M3.5 12.5l1.8-5A2 2 0 0 1 7.2 6h9.6a2 2 0 0 1 1.9 1.5l1.8 5v4h-17z",
            "M3.5 12.5h17",
            "M6.7 14.5a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0z",
            "M15.7 14.5a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0z",
        )
    }
    val User: ImageVector by lazy {
        lineIcon(
            "User",
            "M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z",
            "M4 21c.7-4 3.9-6.5 8-6.5s7.3 2.5 8 6.5",
        )
    }
    val Shield: ImageVector by lazy {
        lineIcon(
            "Shield",
            "M12 3 4.5 6v6c0 4.5 3 7.8 7.5 9 4.5-1.2 7.5-4.5 7.5-9V6z",
        )
    }
    val Chart: ImageVector by lazy {
        lineIcon(
            "Chart",
            "M4 20V4M4 20h16M8.5 16v-5M13 16V8M17.5 16v-3",
        )
    }
    val Megaphone: ImageVector by lazy {
        lineIcon(
            "Megaphone",
            "M4 10v4h3l8 4.5V5.5L7 10zM18.5 9a4 4 0 0 1 0 6M7.5 14l1 5h3l-1-4.3",
        )
    }
    val Fuel: ImageVector by lazy {
        lineIcon(
            "Fuel",
            "M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M4 20h11M7.5 9h4M14 11h2.5a1.5 1.5 0 0 1 1.5 1.5V16a1.5 1.5 0 0 0 3 0V9l-3-3",
        )
    }
    val Lists: ImageVector by lazy {
        lineIcon(
            "Lists",
            "M9 6h11M9 12h11M9 18h11",
            "M3.5 6a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
            "M3.5 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
            "M3.5 18a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z",
        )
    }
    val Logout: ImageVector by lazy {
        lineIcon(
            "Logout",
            "M14 4h5a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-5M10 8l-4 4 4 4M6 12h9",
        )
    }
    val Lock: ImageVector by lazy {
        lineIcon(
            "Lock",
            "M7 10.5h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2z",
            "M8 10.5V8a4 4 0 0 1 8 0v2.5",
        )
    }
    val Eye: ImageVector by lazy {
        lineIcon(
            "Eye",
            "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z",
            "M9.2 12a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0 -5.6 0z",
        )
    }
    val Mic: ImageVector by lazy {
        lineIcon(
            "Mic",
            "M12 3h0a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3z",
            "M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3",
        )
    }
    val Clip: ImageVector by lazy {
        lineIcon(
            "Clip",
            "m20 11.5-8 8a5 5 0 0 1-7-7l8.5-8.5a3.4 3.4 0 0 1 4.8 4.8L9.8 17.3a1.7 1.7 0 0 1-2.4-2.4L15 7.3",
        )
    }
    val Alert: ImageVector by lazy {
        lineIcon(
            "Alert",
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z",
            "M12 7.5v5.5",
            "M11.3 16.3a0.7 0.7 0 1 0 1.4 0a0.7 0.7 0 1 0 -1.4 0z",
        )
    }
    val Info: ImageVector by lazy {
        lineIcon(
            "Info",
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z",
            "M12 11v5.5",
            "M11.3 7.7a0.7 0.7 0 1 0 1.4 0a0.7 0.7 0 1 0 -1.4 0z",
        )
    }
    val Frozen: ImageVector by lazy {
        lineIcon(
            "Frozen",
            "M12 3v18M4.2 7.5l15.6 9M19.8 7.5l-15.6 9M9.5 4.5 12 7l2.5-2.5M9.5 19.5 12 17l2.5 2.5",
        )
    }
    val Scan: ImageVector by lazy {
        lineIcon(
            "Scan",
            "M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3M7 12h10",
        )
    }
    val Layers: ImageVector by lazy {
        lineIcon(
            "Layers",
            "m12 4 9 4.5-9 4.5-9-4.5zM3.5 13 12 17.5 20.5 13",
        )
    }
    val Upload: ImageVector by lazy {
        lineIcon(
            "Upload",
            "M7 18.5a4.5 4.5 0 0 1-.6-9A6 6 0 0 1 18 10.5a4 4 0 0 1-.5 8M12 12v8M9 15l3-3 3 3",
        )
    }
    val Gauge: ImageVector by lazy {
        lineIcon(
            "Gauge",
            "M4.5 17a8.5 8.5 0 1 1 15 0",
            "m12 14 3.5-5",
            "M10.7 14a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z",
        )
    }
    val Route: ImageVector by lazy {
        lineIcon(
            "Route",
            "M3.5 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z",
            "M15.5 6a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z",
            "M8.5 18H15a3 3 0 0 0 0-6H9a3 3 0 0 1 0-6h6.5",
        )
    }
    val Send: ImageVector by lazy {
        lineIcon(
            "Send",
            "M20.5 3.5 3.5 10.5l6.5 2.5 2.5 6.5z",
            "m10 13 4-4",
        )
    }
    val Bug: ImageVector by lazy {
        lineIcon(
            "Bug",
            "M12 8h0a4 4 0 0 1 4 4v3a4 4 0 0 1 -4 4h-0a4 4 0 0 1 -4 -4v-3a4 4 0 0 1 4 -4z",
            "M9.5 8a2.5 2.5 0 0 1 5 0M4 13h4M16 13h4M5 7l3 2.5M19 7l-3 2.5M5 20l3-2.5M19 20l-3-2.5",
        )
    }
    val Bulb: ImageVector by lazy {
        lineIcon(
            "Bulb",
            "M9 17.5h6M10 20.5h4M8.5 14.5a6 6 0 1 1 7 0c-.6.5-.8 1-.8 1.8H9.3c0-.8-.2-1.3-.8-1.8z",
        )
    }
    val Key: ImageVector by lazy {
        lineIcon(
            "Key",
            "M4 15a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z",
            "m11 12 8.5-8.5M16 7l3 3M14 9l2 2",
        )
    }
    val Moon: ImageVector by lazy {
        lineIcon(
            "Moon",
            "M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5z",
        )
    }
    val Map: ImageVector by lazy {
        lineIcon(
            "Map",
            "m3.5 6.5 5.5-2 6 2 5.5-2v13l-5.5 2-6-2-5.5 2z",
            "M9 4.5v13M15 6.5v13",
        )
    }
    val Flag: ImageVector by lazy {
        lineIcon(
            "Flag",
            "M5 21V4M5 5h11l-2 4 2 4H5",
        )
    }
    val Swap: ImageVector by lazy {
        lineIcon(
            "Swap",
            "M4 8h14l-3-3M20 16H6l3 3",
        )
    }
    val Help: ImageVector by lazy {
        lineIcon(
            "Help",
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z",
            "M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.3-1 .8-1 1.7",
            "M11.3 16.8a0.7 0.7 0 1 0 1.4 0a0.7 0.7 0 1 0 -1.4 0z",
        )
    }
    val Calendar: ImageVector by lazy {
        lineIcon(
            "Calendar",
            "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2z",
            "M3 10h18M8 3v4M16 3v4M8 14h3",
        )
    }
    val Cockpit: ImageVector by lazy {
        lineIcon(
            "Cockpit",
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z",
            "M9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z",
            "M12 3v6.5M3.5 14.5l6.3-1.7M20.5 14.5l-6.3-1.7",
        )
    }
    val Copy: ImageVector by lazy {
        lineIcon(
            "Copy",
            "M10 8h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2z",
            "M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2",
        )
    }
    val Sms: ImageVector by lazy {
        lineIcon(
            "Sms",
            "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z",
            "m4 7 8 6 8-6",
        )
    }
    val Telegram: ImageVector by lazy {
        lineIcon(
            "Telegram",
            "M21 4 3 11l6 2.3L11 19l3.2-3.7L18.5 18z",
            "m9 13.3 8-6",
        )
    }
    val Sun: ImageVector by lazy {
        lineIcon(
            "Sun",
            "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z",
            "M12 2.5v2.5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8",
        )
    }
    val Tow: ImageVector by lazy {
        lineIcon(
            "Tow",
            "M3 16.5h11V8H3zM14 11h3.5l3 3v2.5H14",
            "M5.2 17.5a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0z",
            "M15.2 17.5a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0z",
            "M3 8 9 4",
        )
    }
    val Award: ImageVector by lazy {
        lineIcon(
            "Award",
            "M6.5 9.5a5.5 5.5 0 1 0 11 0a5.5 5.5 0 1 0 -11 0z",
            "m8.5 14-1.5 6.5 5-2.5 5 2.5-1.5-6.5",
        )
    }
    val StarFilled: ImageVector by lazy { lineIcon("StarFilled", "m12 3 2.7 5.8 6.3.8-4.6 4.3 1.2 6.2L12 17l-5.6 3.1 1.2-6.2L3 9.6l6.3-.8z", filled = true) }
    val Minus: ImageVector by lazy { lineIcon("Minus", "M5 12h14") }
    val Play: ImageVector by lazy { lineIcon("Play", "M8 5.5v13l10.5-6.500z", filled = true) }
    val Stop: ImageVector by lazy { lineIcon("Stop", "M7 7h10v10H7z", filled = true) }
}
