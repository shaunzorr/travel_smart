package dev.waypoint.core.ui.documents

import androidx.core.content.FileProvider

/** Own subclass so it can't clash with other FileProviders in the merged manifest. */
class DocumentFileProvider : FileProvider()
