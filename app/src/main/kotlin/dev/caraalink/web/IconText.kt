package dev.caraalink.web

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ImageSpan
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.caraalink.settings.Lang

/** A small icon and its word, in the app's language; the icon leads, whichever way the language runs. */
fun TextView.setIconText(context: Context, @DrawableRes icon: Int, @StringRes words: Int) {
    val drawable = context.getDrawable(icon)!!.mutate()
    val size = (textSize * 1.05f).toInt()
    drawable.setBounds(0, 0, size, size)
    text = SpannableString("i  " + Lang.text(context, words)).apply {
        setSpan(ImageSpan(drawable, ImageSpan.ALIGN_CENTER), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    contentDescription = Lang.text(context, words)
    // Without this the leading placeholder letter would turn Arabic left to right.
    textDirection = if (android.text.TextUtils.getLayoutDirectionFromLocale(Lang.wrap(context).resources.configuration.locales[0]) ==
        android.view.View.LAYOUT_DIRECTION_RTL) android.view.View.TEXT_DIRECTION_RTL else android.view.View.TEXT_DIRECTION_LTR
}
