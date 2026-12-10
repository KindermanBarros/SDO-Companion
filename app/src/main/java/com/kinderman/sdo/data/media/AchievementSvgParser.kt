package com.kinderman.sdo.data.media

import com.kinderman.sdo.domain.model.AchievementIcon
import androidx.compose.ui.graphics.vector.PathParser
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

object AchievementSvgParser {
    const val MAX_BYTES = 32_768

    fun parse(bytes: ByteArray): AchievementIcon {
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES)
        val text = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        require(text.none { it.code == 0 })
        // Android's XML factory does not support the JDK's disallow-doctype feature.
        // Reject every declaration except comments before parsing, and deny entity resolution.
        require(!Regex("<!(?!--)").containsMatchIn(text))
        require(!Regex("<\\?(?!xml\\s)").containsMatchIn(text))
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities are disabled") }
        }
        val document = builder.parse(org.xml.sax.InputSource(java.io.StringReader(text)))
        val root = document.documentElement
        require(root.localName == "svg" && root.namespaceURI in setOf(null, "", "http://www.w3.org/2000/svg"))
        val viewBox = root.getAttribute("viewBox").trim().split(Regex("[\\s,]+"))
            .map { it.toFloat() }
        val paths = mutableListOf<String>()
        fun visit(element: Element, depth: Int) {
            require(depth <= 8 && element.localName in setOf("svg", "g", "path", "title", "desc"))
            for (i in 0 until element.attributes.length) {
                val attribute = element.attributes.item(i)
                require(attribute.nodeName in setOf("xmlns", "xmlns:svg", "version", "id", "viewBox",
                    "width", "height", "fill", "stroke", "stroke-width", "fill-rule", "d", "class"))
                require(attribute.nodeValue.length <= 24_000)
                if (attribute.nodeName == "stroke") require(attribute.nodeValue == "none")
                if (attribute.nodeName == "fill-rule") require(attribute.nodeValue == "nonzero")
            }
            if (element.localName == "path" && element.getAttribute("fill") != "none") {
                val path = element.getAttribute("d")
                require(path.isNotBlank() && path.length <= 24_000)
                require(Regex("[MmZzLlHhVvCcSsQqTtAa0-9eE+.,\\s-]+").matches(path))
                require(Regex("[-+]?(?:[0-9]*[.])?[0-9]+(?:[eE][-+]?[0-9]+)?")
                    .findAll(path).all { it.value.toDouble().let { value -> value.isFinite() && kotlin.math.abs(value) <= 1_000_000 } })
                PathParser().parsePathString(path).toNodes()
                paths += path
                require(paths.size <= 64)
            }
            for (i in 0 until element.childNodes.length) {
                val child = element.childNodes.item(i)
                if (child is Element) visit(child, depth + 1)
            }
        }
        visit(root, 0)
        return AchievementIcon(paths, viewBox).also { require(it.isValid()) }
    }
}
