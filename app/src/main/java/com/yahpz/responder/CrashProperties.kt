package com.yahpz.responder

/** What a crash report may say about the phone and the app. Anything the library adds beyond these stays on the phone. */
private val SENT_AS_IS = setOf(
    "\$lib", "\$lib_version", "\$app_version", "\$app_build", "\$app_namespace",
    "\$os_name", "\$os_version", "\$device_manufacturer", "\$device_model", "\$device_type",
    "\$exception_level", "\$session_id",
)

private const val EXCEPTIONS = "\$exception_list"
private val EXCEPTION_PARTS = setOf("type", "module", "mechanism", "stacktrace", "thread_id")

/**
 * The properties of a crash report that may leave the phone. An error's own message is dropped: it can quote a server
 * answer, and with it a name, a phone number or a report's text. The kind of error and the lines of code remain.
 */
internal fun crashProperties(all: Map<String, Any>): Map<String, Any> = buildMap {
    putAll(all.filterKeys { it in SENT_AS_IS })
    val errors = (all[EXCEPTIONS] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
    put(EXCEPTIONS, errors.map { error -> error.filterKeys { it in EXCEPTION_PARTS } + ("value" to "") })
    put("app", "android")
    put("\$geoip_disable", true)
}
