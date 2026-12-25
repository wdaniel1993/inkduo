package io.github.wdaniel1993.inkduo.core.data

import kotlin.math.abs

/** A small JSON tree: enough for versioned game sessions and the gallery, without a dependency. */
sealed interface Json {
    data class Obj(val fields: Map<String, Json>) : Json
    data class Arr(val items: List<Json>) : Json
    data class Str(val value: String) : Json
    data class Num(val value: Double) : Json
    data class Bool(val value: Boolean) : Json
    data object Null : Json
}

fun obj(vararg fields: Pair<String, Json>): Json.Obj = Json.Obj(linkedMapOf(*fields))
fun arr(items: List<Json>): Json.Arr = Json.Arr(items)
fun Json.Arr.strings(): List<String> = items.map { (it as Json.Str).value }
fun Json.Arr.ints(): List<Int> = items.map { (it as Json.Num).value.toInt() }

fun Json.Obj.str(key: String): String = (fields.getValue(key) as Json.Str).value
fun Json.Obj.int(key: String): Int = (fields.getValue(key) as Json.Num).value.toInt()
fun Json.Obj.long(key: String): Long = (fields.getValue(key) as Json.Num).value.toLong()
fun Json.Obj.float(key: String): Float = (fields.getValue(key) as Json.Num).value.toFloat()
fun Json.Obj.bool(key: String): Boolean = (fields.getValue(key) as Json.Bool).value
fun Json.Obj.obj(key: String): Json.Obj = fields.getValue(key) as Json.Obj
fun Json.Obj.arr(key: String): Json.Arr = fields.getValue(key) as Json.Arr

fun Json.stringify(): String = StringBuilder().also { writeJson(it, this) }.toString()

private fun writeJson(out: StringBuilder, json: Json) {
    when (json) {
        is Json.Obj -> {
            out.append('{')
            var first = true
            for ((key, value) in json.fields) {
                if (!first) out.append(',')
                first = false
                writeString(out, key)
                out.append(':')
                writeJson(out, value)
            }
            out.append('}')
        }
        is Json.Arr -> {
            out.append('[')
            json.items.forEachIndexed { i, value ->
                if (i > 0) out.append(',')
                writeJson(out, value)
            }
            out.append(']')
        }
        is Json.Str -> writeString(out, json.value)
        is Json.Num -> out.append(numString(json.value))
        is Json.Bool -> out.append(json.value)
        Json.Null -> out.append("null")
    }
}

/** Integral doubles print as integers; every other number prints its exact (shortest) double text. */
private fun numString(value: Double): String {
    require(value.isFinite()) { "JSON cannot carry $value" }
    if (value == value.toLong().toDouble() && abs(value) < 1e15) return value.toLong().toString()
    return value.toString()
}

private fun writeString(out: StringBuilder, text: String) {
    out.append('"')
    for (ch in text) {
        when (ch) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (ch < ' ') out.append("\\u").append(ch.code.toString(16).padStart(4, '0')) else out.append(ch)
        }
    }
    out.append('"')
}

fun parseJson(text: String): Json = JsonParser(text).parse()

private class JsonParser(private val text: String) {
    private var at = 0

    fun parse(): Json {
        val value = value()
        skipWhitespace()
        require(at == text.length) { "trailing characters at $at" }
        return value
    }

    private fun skipWhitespace() {
        while (at < text.length && text[at].isWhitespace()) at++
    }

    private fun value(): Json {
        skipWhitespace()
        require(at < text.length) { "unexpected end of JSON" }
        return when (text[at]) {
            '{' -> objectValue()
            '[' -> arrayValue()
            '"' -> Json.Str(string())
            't' -> {
                expect("true")
                Json.Bool(true)
            }
            'f' -> {
                expect("false")
                Json.Bool(false)
            }
            'n' -> {
                expect("null")
                Json.Null
            }
            else -> Json.Num(number())
        }
    }

    private fun objectValue(): Json.Obj {
        at++
        val fields = LinkedHashMap<String, Json>()
        skipWhitespace()
        require(at < text.length) { "unterminated object" }
        if (text[at] == '}') {
            at++
            return Json.Obj(fields)
        }
        while (true) {
            skipWhitespace()
            val key = string()
            skipWhitespace()
            require(at < text.length) { "expected ':' at $at" }
            require(text[at] == ':') { "expected ':' at $at" }
            at++
            fields[key] = value()
            skipWhitespace()
            require(at < text.length) { "unterminated object" }
            when (text[at]) {
                ',' -> at++
                '}' -> {
                    at++
                    return Json.Obj(fields)
                }
                else -> error("expected ',' or '}' at $at")
            }
        }
    }

    private fun arrayValue(): Json.Arr {
        at++
        val items = ArrayList<Json>()
        skipWhitespace()
        require(at < text.length) { "unterminated array" }
        if (text[at] == ']') {
            at++
            return Json.Arr(items)
        }
        while (true) {
            items.add(value())
            skipWhitespace()
            require(at < text.length) { "unterminated array" }
            when (text[at]) {
                ',' -> at++
                ']' -> {
                    at++
                    return Json.Arr(items)
                }
                else -> error("expected ',' or ']' at $at")
            }
        }
    }

    private fun string(): String {
        require(at < text.length && text[at] == '"') { "expected a string at $at" }
        at++
        val out = StringBuilder()
        while (true) {
            require(at < text.length) { "unterminated string" }
            val ch = text[at++]
            when (ch) {
                '"' -> return out.toString()
                '\\' -> {
                    require(at < text.length) { "unterminated escape" }
                    val esc = text[at++]
                    when (esc) {
                        '"' -> out.append('"')
                        '\\' -> out.append('\\')
                        '/' -> out.append('/')
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            require(at + 4 <= text.length) { "short unicode escape at $at" }
                            out.append(text.substring(at, at + 4).toInt(16).toChar())
                            at += 4
                        }
                        else -> error("bad escape '\\$esc' at $at")
                    }
                }
                else -> out.append(ch)
            }
        }
    }

    private fun number(): Double {
        val start = at
        if (text[at] == '-') at++
        while (at < text.length && (text[at].isDigit() || text[at] in ".eE+-")) at++
        val value = text.substring(start, at).toDouble()
        require(value.isFinite()) { "number out of range at $start" }
        return value
    }

    private fun expect(word: String) {
        require(text.startsWith(word, at)) { "expected $word at $at" }
        at += word.length
    }
}
