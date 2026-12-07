package app.morpheus.telemetry

/**
 * Morpheus sends no analytics. Upstream code called the PostHog SDK at about fifty places;
 * those calls now land here and do nothing, so no event, device detail or identifier
 * leaves the device. Remove the call sites over time and then delete this object.
 */
object PostHog {
    @Suppress("UNUSED_PARAMETER")
    fun capture(
        event: String,
        distinctId: String? = null,
        properties: Map<String, Any?>? = null,
    ) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun register(key: String, value: Any) = Unit
}
