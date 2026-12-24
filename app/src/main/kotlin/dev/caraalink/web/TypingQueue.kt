package dev.caraalink.web

/** Collects key presses while the page is busy, so the keyboard never waits for the page. */
class TypingQueue {
    private var deletes = 0
    private val text = StringBuilder()

    val isEmpty get() = deletes == 0 && text.isEmpty()

    fun type(s: String) { text.append(s) }

    fun backspace() {
        if (text.isEmpty()) deletes++ else text.setLength(text.offsetByCodePoints(text.length, -1))
    }

    /** The script for everything waiting; empties the queue. */
    fun take(): String = PageScripts.edit(deletes, text.toString()).also { clear() }

    fun clear() { deletes = 0; text.setLength(0) }
}
