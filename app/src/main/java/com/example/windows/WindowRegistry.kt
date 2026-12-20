package com.example.windows

import com.example.data.WindowKind

/**
 * Central registry for all floating window plugins.
 * Registering a new [WindowType] here automatically makes it available in the Add Window sheet
 * and AR spatial renderer.
 */
object WindowRegistry {
    private val types: List<WindowType> = listOf(
        YouTubeWindowType(),
        BrowserWindowType(),
        ClockWindowType(),
        NotesWindowType(),
    )

    private val byKind: Map<WindowKind, WindowType> = types.associateBy { it.kind }

    fun all(): List<WindowType> = types

    fun get(kind: WindowKind): WindowType = byKind[kind] ?: byKind.getValue(WindowKind.BROWSER)
}
