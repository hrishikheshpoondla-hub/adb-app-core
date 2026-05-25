package com.guardian.adbnavigator.core

import android.view.accessibility.AccessibilityNodeInfo
import android.graphics.Rect
import android.util.Log
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Node
import org.w3c.dom.NodeList
import org.xml.sax.InputSource

/**
 * UiScout - The "Eyes" of the Ralph Loop.
 * Parses uiautomator XML dumps to find UI elements by text, ID, or class.
 */
object UiScout {

    data class UiElement(
        val index: Int,
        val text: String,
        val resourceId: String,
        val className: String,
        val bounds: String,
        val centerX: Int,
        val centerY: Int,
        val isClickable: Boolean,
        val isScrollable: Boolean
    )

    fun parseSimplifiedTree(xml: String): List<UiElement> {
        val elements = mutableListOf<UiElement>()
        try {
            val factory = DocumentBuilderFactory.newInstance()
            val builder = factory.newDocumentBuilder()
            val doc = builder.parse(InputSource(StringReader(xml)))
            val nodes = doc.getElementsByTagName("node")
            
            for (i in 0 until nodes.length) {
                val node = nodes.item(i) ?: continue
                val attributes = node.attributes ?: continue
                
                val text = attributes.getNamedItem("text")?.nodeValue ?: ""
                val contentDesc = attributes.getNamedItem("content-desc")?.nodeValue ?: ""
                val displayedText = text.ifBlank { contentDesc }
                
                val resourceId = attributes.getNamedItem("resource-id")?.nodeValue ?: ""
                val className = attributes.getNamedItem("class")?.nodeValue ?: ""
                val bounds = attributes.getNamedItem("bounds")?.nodeValue ?: ""
                val isClickable = attributes.getNamedItem("clickable")?.nodeValue == "true"
                val isScrollable = attributes.getNamedItem("scrollable")?.nodeValue == "true"
                
                // Keep only meaningful elements (interactive or containing text)
                if (displayedText.isNotBlank() || isClickable || isScrollable) {
                    val (x, y) = parseBounds(bounds)
                    elements.add(
                        UiElement(
                            index = elements.size,
                            text = displayedText,
                            resourceId = resourceId,
                            className = className,
                            bounds = bounds,
                            centerX = x,
                            centerY = y,
                            isClickable = isClickable,
                            isScrollable = isScrollable
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("UiScout", "Perception Failure: ${e.message}")
        }
        return elements
    }

    /**
     * NATIVE PERCEPTION: Parses AccessibilityNodeInfo directly (No ADB dump lag)
     */
    fun parseNodesRecursively(root: AccessibilityNodeInfo, elements: MutableList<UiElement> = mutableListOf()): List<UiElement> {
        val count = root.childCount
        for (i in 0 until count) {
            val child = root.getChild(i) ?: continue
            
            val text = child.text?.toString() ?: ""
            val contentDesc = child.contentDescription?.toString() ?: ""
            val displayedText = text.ifBlank { contentDesc }
            val resourceId = child.viewIdResourceName ?: ""
            val className = child.className?.toString() ?: ""
            val isClickable = child.isClickable
            val isScrollable = child.isScrollable

            if (displayedText.isNotBlank() || isClickable || isScrollable) {
                val rect = Rect()
                child.getBoundsInScreen(rect)
                elements.add(
                    UiElement(
                        index = elements.size,
                        text = displayedText,
                        resourceId = resourceId,
                        className = className,
                        bounds = "[${rect.left},${rect.top}][${rect.right},${rect.bottom}]",
                        centerX = rect.centerX(),
                        centerY = rect.centerY(),
                        isClickable = isClickable,
                        isScrollable = isScrollable
                    )
                )
            }
            parseNodesRecursively(child, elements)
        }
        return elements
    }

    fun buildUiContextString(elements: List<UiElement>): String {
        val sb = StringBuilder()
        for (el in elements) {
            val type = el.className.substringAfterLast(".")
            sb.append("[${el.index}] $type ")
            if (el.text.isNotBlank()) sb.append("text=\"${el.text}\" ")
            if (el.resourceId.isNotBlank()) sb.append("id=\"${el.resourceId.substringAfterLast("/")}\" ")
            if (el.isClickable) sb.append("(Clickable) ")
            if (el.isScrollable) sb.append("(Scrollable) ")
            sb.append("\n")
        }
        return sb.toString()
    }

    fun findElement(xml: String, targetText: String): UiElement? {
        val elements = parseSimplifiedTree(xml)
        return elements.find { it.text.contains(targetText, ignoreCase = true) }
    }

    private fun parseBounds(bounds: String): Pair<Int, Int> {
        // Format: [x1,y1][x2,y2]
        val match = Regex("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]").find(bounds)
        return if (match != null) {
            val x1 = match.groupValues[1].toInt()
            val y1 = match.groupValues[2].toInt()
            val x2 = match.groupValues[3].toInt()
            val y2 = match.groupValues[4].toInt()
            Pair((x1 + x2) / 2, (y1 + y2) / 2)
        } else Pair(0, 0)
    }
}
