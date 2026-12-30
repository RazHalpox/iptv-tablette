package org.xmlpull.v1

import java.io.InputStream

class XmlPullParserException(message: String) : Exception(message)

interface XmlPullParser {
    fun setFeature(name: String, state: Boolean)
    fun setInput(input: InputStream, encoding: String?)
    val eventType: Int
    val name: String?
    fun getAttributeValue(namespace: String?, name: String): String?
    fun next(): Int
    fun nextText(): String

    companion object {
        const val START_DOCUMENT = 0
        const val END_DOCUMENT = 1
        const val START_TAG = 2
        const val END_TAG = 3
        const val FEATURE_PROCESS_NAMESPACES = "http://xmlpull.org/v1/doc/features.html#process-namespaces"
    }
}
