package com.kinderman.sdo.ui

import com.kinderman.sdo.domain.model.AchievementIcon
import androidx.compose.ui.graphics.vector.PathParser
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

object AchievementSvgParser {
    const val MAX_BYTES = 32_768
    private const val MAX_DEPTH = 8
    private const val MAX_ATTR_LENGTH = 24_000
    private const val MAX_PATHS = 64
    private const val MAX_COORD_ABS = 1_000_000.0
    private val ALLOWED_NAMESPACES = setOf<String?>(null, "", "http://www.w3.org/2000/svg")
    private val ALLOWED_TAGS = setOf("svg", "g", "path", "title", "desc")
    private val ALLOWED_ATTRIBUTES = setOf(
        "xmlns", "xmlns:svg", "version", "id", "viewBox",
        "width", "height", "fill", "stroke", "stroke-width", "fill-rule", "d", "class",
    )
    private val PATH_CHAR_PATTERN = Regex("[MmZzLlHhVvCcSsQqTtAa0-9eE+.,\\s-]+")
    private val NUMBER_PATTERN = Regex("[-+]?(?:[0-9]*[.])?[0-9]+(?:[eE][-+]?[0-9]+)?")

    fun parse(bytes: ByteArray): AchievementIcon {
        val text = decodeAndValidateRawSvg(bytes)
        val root = parseSvgRoot(text)
        val viewBox = root.getAttribute("viewBox").trim().split(Regex("[\\s,]+")).map(String::toFloat)
        val paths = mutableListOf<String>()
        collectValidatedPaths(root, depth = 0, paths = paths)
        return AchievementIcon(paths, viewBox).also { require(it.isValid()) }
    }

    private fun decodeAndValidateRawSvg(bytes: ByteArray): String {
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES)
        val text = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        require(text.none { it.code == 0 })
        // Android's XML factory does not support the JDK's disallow-doctype feature.
        // Reject every declaration except comments before parsing, and deny entity resolution.
        require(!Regex("<!(?!--)").containsMatchIn(text))
        require(!Regex("<\\?(?!xml\\s)").containsMatchIn(text))
        return text
    }

    private fun parseSvgRoot(text: String): Element {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities are disabled") }
        }
        val root = builder.parse(org.xml.sax.InputSource(java.io.StringReader(text))).documentElement
        require(root.localName == "svg" && root.namespaceURI in ALLOWED_NAMESPACES)
        return root
    }

    private fun collectValidatedPaths(element: Element, depth: Int, paths: MutableList<String>) {
        require(depth <= MAX_DEPTH && element.localName in ALLOWED_TAGS)
        validateElementAttributes(element)
        if (element.localName == "path" && element.getAttribute("fill") != "none") {
            val path = validatePathData(element.getAttribute("d"))
            paths += path
            require(paths.size <= MAX_PATHS)
        }
        for (i in 0 until element.childNodes.length) {
            val child = element.childNodes.item(i)
            if (child is Element) collectValidatedPaths(child, depth + 1, paths)
        }
    }

    private fun validateElementAttributes(element: Element) {
        for (i in 0 until element.attributes.length) {
            val attribute = element.attributes.item(i)
            require(attribute.nodeName in ALLOWED_ATTRIBUTES)
            require(attribute.nodeValue.length <= MAX_ATTR_LENGTH)
            if (attribute.nodeName == "stroke") require(attribute.nodeValue == "none")
            if (attribute.nodeName == "fill-rule") require(attribute.nodeValue == "nonzero")
        }
    }

    private fun validatePathData(path: String): String {
        require(path.isNotBlank() && path.length <= MAX_ATTR_LENGTH)
        require(PATH_CHAR_PATTERN.matches(path))
        require(
            NUMBER_PATTERN.findAll(path).all { match ->
                val value = match.value.toDouble()
                value.isFinite() && kotlin.math.abs(value) <= MAX_COORD_ABS
            },
        )
        PathParser().parsePathString(path).toNodes()
        return path
    }
}
