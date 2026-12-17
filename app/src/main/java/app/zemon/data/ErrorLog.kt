package app.zemon.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Serializable
data class ErrorRecord(val time: Long, val source: String, val action: String, val message: String, val trace: String)

/** Last errors raised by extensions / downloads, so a broken source can be identified. */
class ErrorLog(context: Context) {
    private val sp = context.getSharedPreferences("zemon_errlog", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = ListSerializer(ErrorRecord.serializer())

    private val _items = MutableStateFlow(
        runCatching { sp.getString("list", null)?.let { json.decodeFromString(ser, it) } }.getOrNull().orEmpty(),
    )
    val items: StateFlow<List<ErrorRecord>> = _items

    @Synchronized
    fun add(source: String, action: String, e: Throwable) {
        val rec = ErrorRecord(
            System.currentTimeMillis(), source, action,
            "${e.javaClass.simpleName}: ${e.message ?: ""}".trim(),
            e.stackTraceToString().take(1800),
        )
        _items.value = (listOf(rec) + _items.value).take(80)
        sp.edit().putString("list", json.encodeToString(ser, _items.value)).apply()
    }

    @Synchronized
    fun clear() {
        _items.value = emptyList()
        sp.edit().remove("list").apply()
    }
}

fun logError(source: String, action: String, e: Throwable) {
    runCatching { Injekt.get<ErrorLog>().add(source, action, e) }
}
