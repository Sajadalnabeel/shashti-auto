package dev.caraalink.web

import android.app.Presentation
import android.content.Context
import android.os.Bundle
import android.view.Display

/** [WebPanel] over the whole car screen, instead of Android Auto. */
class CarWebPresentation(
    context: Context,
    display: Display,
    private val startUrl: String,
    private val onUrl: (String) -> Unit,
    private val onOpenAa: () -> Unit,
    private val onBeside: () -> Unit = {},
) : Presentation(context, display) {

    private lateinit var panel: WebPanel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        panel = WebPanel(context, startUrl, beside = false, onUrl, onOpenAa, onResize = onBeside)
        setContentView(panel)
    }

    fun load(url: String) = panel.load(url)

    fun type(text: String) = panel.type(text)
}
