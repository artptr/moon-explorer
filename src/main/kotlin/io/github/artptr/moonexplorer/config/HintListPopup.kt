package io.github.artptr.moonexplorer.config

import com.intellij.openapi.editor.Editor
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.ui.popup.ListPopupStepEx
import com.intellij.openapi.ui.popup.ListSeparator
import com.intellij.openapi.ui.popup.PopupStep
import com.intellij.openapi.ui.popup.util.BaseListPopupStep
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.ui.StatusText
import io.github.artptr.moonexplorer.model.SourceFile
import java.awt.event.MouseEvent
import java.util.Collections
import java.util.IdentityHashMap

/**
 * The list of a hint or of a gutter icon with the title [title] and the items [items].
 * The IDE calls [choose] with the [SourceFile] of the item that the user selects.
 */
internal class HintListStep(title: String, items: List<HintItem>, private val choose: (SourceFile) -> Unit) :
    BaseListPopupStep<HintItem>(title, items), ListPopupStepEx<HintItem> {

    /** The first item of each group. The set compares the items by identity, because two items can be equal. */
    private val groupStarts: MutableSet<HintItem> = Collections.newSetFromMap(IdentityHashMap())

    init {
        items.forEachIndexed { i, item -> if (item.group != null && (i == 0 || items[i - 1].group != item.group)) groupStarts += item }
    }

    override fun getTextFor(value: HintItem): String = value.text

    override fun isSelectable(value: HintItem): Boolean = value.target != null

    override fun getSecondaryTextFor(value: HintItem): String? = value.secondary

    override fun getTooltipTextFor(value: HintItem): String? = null

    override fun setEmptyText(emptyText: StatusText) = Unit

    /** The first item of each group has a separator with the text of the group. */
    override fun getSeparatorAbove(value: HintItem): ListSeparator? {
        val group = value.group ?: return null
        return if (value in groupStarts) ListSeparator(group) else null
    }

    override fun onChosen(selectedValue: HintItem, finalChoice: Boolean): PopupStep<*>? {
        selectedValue.target?.let { target -> return doFinalStep { choose(target) } }
        return FINAL_CHOICE
    }
}

/**
 * Shows a list with [title] and [items] at the position of [mouse]. If [mouse] is null, the function shows the list at the caret of [editor].
 * Call this function on the EDT.
 */
internal fun showHintList(editor: Editor, title: String, items: List<HintItem>, mouse: MouseEvent?) {
    val project = editor.project ?: return
    val popup = JBPopupFactory.getInstance().createListPopup(HintListStep(title, items) { openConfigTarget(project, it) })
    if (mouse != null) popup.show(RelativePoint(mouse)) else popup.showInBestPositionFor(editor)
}
