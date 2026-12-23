package io.github.enerccio.nomd.app.core

/** The app's own settings on this device (the server's address, the units picked, the health sync), as text by key. */
interface Settings {
    operator fun get(key: String): String?

    /** Null forgets it. */
    operator fun set(key: String, value: String?)
}

class MemorySettings : Settings {
    private val values = mutableMapOf<String, String>()

    override fun get(key: String): String? = values[key]

    override fun set(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

/** The app's texts outside the screens (`stringResource` inside them); set at the start, in tests a text is its number. */
object Texts {
    var source: (Int, Array<out Any>) -> String = { id, args -> "$id ${args.joinToString()}".trim() }

    fun get(id: Int, vararg args: Any): String = source(id, args)
}
