package com.example.bleexplorer.ui

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot

/**
 * The nodes screen readers can reach, by id and in reading order. This is the tree that Compose
 * builds for Android, which can differ from the semantics that tests normally look at.
 */
internal fun ComposeTestRule.accessibilityNodes(): Map<Int, AccessibilityNodeInfo> {
    val view = (onRoot().fetchSemanticsNode().root as ViewRootForTest).view
    val provider = view.accessibilityNodeProvider
    fun visit(id: Int): List<Pair<Int, AccessibilityNodeInfo>> {
        val node = provider.createAccessibilityNodeInfo(id) ?: return emptyList()
        return listOf(id to node) + (0 until node.childCount).flatMap { visit(node.childId(it)) }
    }
    return visit(View.NO_ID).filter { (_, node) -> node.isVisibleToUser && node.isImportantForAccessibility }.toMap()
}

/** Everything screen readers can read out, in reading order. */
internal fun ComposeTestRule.spokenTexts(): List<String> =
    accessibilityNodes().values.mapNotNull { (it.contentDescription ?: it.text)?.toString() }

/** Android hides the ids of virtual children, which it packs into the upper half of a long. */
private fun AccessibilityNodeInfo.childId(index: Int): Int {
    val packed = AccessibilityNodeInfo::class.java.getMethod("getChildId", Int::class.java).invoke(this, index) as Long
    return (packed shr Int.SIZE_BITS).toInt()
}
