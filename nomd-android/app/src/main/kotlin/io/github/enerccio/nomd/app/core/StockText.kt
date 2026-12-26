package io.github.enerccio.nomd.app.core

import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.client.BasketLine
import io.github.enerccio.nomd.protocol.Cooking
import io.github.enerccio.nomd.protocol.EntryStock
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.Inventory
import io.github.enerccio.nomd.protocol.ProductPhoto
import io.github.enerccio.nomd.protocol.ShoppingItem
import io.github.enerccio.nomd.protocol.StapleLevel
import io.github.enerccio.nomd.protocol.StockDateKind
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.StockMoveKind
import io.github.enerccio.nomd.protocol.StockPlace
import io.github.enerccio.nomd.protocol.StockUnit
import io.github.enerccio.nomd.protocol.StoragePlace
import java.text.NumberFormat

/** The words of the inventory. */
object StockText {
    /** What it is: the food, the name typed, or its barcode. */
    fun name(item: StockItem): String = item.food?.name ?: item.name ?: listOfNotNull(Texts.get(R.string.unknown_product), item.barcode).joinToString(" ")

    fun name(line: BasketLine): String = line.name
        ?: listOfNotNull(Texts.get(R.string.unknown_product).takeIf { line.state != BasketLine.State.SENDING }, line.barcode).joinToString(" ")

    /** A measure of the food: grams, or the units of a supplement. */
    fun measure(value: Double, food: FoodSummary?): String = Format.number(value) + " " + (food?.baseUnit ?: "g")

    /** "200 g", "3 capsules": an amount in the unit of a recipe's ingredient. */
    fun measure(value: Double, unit: String): String = Format.number(value) + " " + unit

    /** What a lot of an unknown size is counted in. */
    fun unit(unit: StockUnit): String = when (unit) {
        StockUnit.GRAMS -> "g"
        StockUnit.PIECE -> Texts.get(R.string.pieces)
        else -> Texts.get(R.string.packages)
    }

    /** How much of a recipe: "the whole recipe", "0.5 × the whole recipe", "3 × 1 bowl". */
    fun share(amount: Double?, portion: String?): String {
        val of = portion ?: Texts.get(R.string.whole_recipe)
        return if (amount == null || amount == 1.0) of else Format.number(amount) + " × " + of
    }

    /** "Cooked on 3 Jan 2027: the whole recipe. Takes: Rice 200 g". */
    fun cooking(cooking: Cooking): String {
        // the lots of one food together
        val took = cooking.taken.groupBy { it.name }.map { (name, lots) ->
            name + " " + if (lots.all { it.grams != null }) Format.grams(lots.sumOf { it.grams ?: 0.0 }) else lots.joinToString(" + ") { count(it.amount, it.unit) }
        } + cooking.leftovers.map { it.name + " " + Format.grams(it.grams) }
        return Texts.get(R.string.cooked_on, Days.medium(cooking.day), share(cooking.amount, cooking.portion)) + ". " +
            if (took.isEmpty()) Texts.get(R.string.cooking_takes_nothing) else Texts.get(R.string.cooking_takes, took.joinToString(", "))
    }

    fun count(amount: Double, unit: StockUnit): String = when (unit) {
        StockUnit.GRAMS -> Format.grams(amount)
        StockUnit.PIECE -> Texts.get(R.string.pcs, Format.number(amount))
        else -> Texts.get(R.string.pkg, Format.number(amount))
    }

    /** What is left: "3 × 150 g", "75 / 150 g" of an opened package, "250 g", "5 pcs", "Running low". */
    fun amount(item: StockItem): String {
        val size = item.size
        return when {
            item.unit == StockUnit.STAPLE -> level(item.level ?: StapleLevel.HAVE)
            item.unit != StockUnit.PACKAGE || size == null -> count(item.left, item.unit)
            item.left < 1 -> Format.number(item.left * size) + " / " + measure(size, item.food)
            else -> Format.number(item.left) + " × " + measure(size, item.food)
        }
    }

    fun level(level: StapleLevel): String = Texts.get(when (level) {
        StapleLevel.LOW -> R.string.running_low
        StapleLevel.OUT -> R.string.out
        else -> R.string.have_it
    })

    fun kind(kind: StockDateKind?): String = Texts.get(when (kind) {
        StockDateKind.USE_BY -> R.string.use_by_2
        StockDateKind.ESTIMATED -> R.string.estimated_until
        else -> R.string.best_before
    })

    /** "Best before 14 Mar 2027", null without a date. */
    fun until(item: StockItem): String? = item.until?.let { kind(item.dateKind) + " " + Days.medium(it) }

    /** What an entry took: "75 g (Fridge)". */
    fun taken(stock: List<EntryStock>, food: FoodSummary): String = stock.joinToString(", ") { one ->
        (one.grams?.let { measure(it, food) } ?: count(one.amount, one.unit)) + " (" + (one.placeName ?: Texts.get(R.string.to_put_away)) + ")"
    }

    /** "1,234.50 CZK"; a whole number without decimals. */
    fun money(value: Double, currency: String?): String {
        val cents = Math.round(value * 100)
        val digits = if (cents % 100 == 0L) 0 else 2
        val number = NumberFormat.getNumberInstance().apply {
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(cents / 100.0)
        return listOfNotNull(number, currency).joinToString(" ")
    }

    /** What it cost, as a receipt said it; null without a price. */
    fun price(item: StockItem): String? {
        val price = item.price ?: return null
        return when (item.unit) {
            StockUnit.STAPLE -> null
            StockUnit.GRAMS -> Texts.get(R.string.price_per_100_g, money(price * 100, item.currency))
            StockUnit.PIECE -> Texts.get(R.string.price_a_piece, money(price, item.currency))
            else -> Texts.get(R.string.price_a_package, money(price, item.currency))
        }
    }

    /** A place's name; the one of new food has none of its own. */
    fun place(place: StockPlace?): String = if (place == null || place.waiting) Texts.get(R.string.to_put_away) else place.name ?: kind(place.kind)

    fun kind(kind: StoragePlace?): String = Texts.get(when (kind) {
        StoragePlace.FREEZER -> R.string.freezer
        StoragePlace.FRIDGE -> R.string.fridge
        else -> R.string.room_temperature
    })

    fun photo(photo: ProductPhoto): String = Texts.get(when (photo) {
        ProductPhoto.LABEL -> R.string.nutrition_table
        ProductPhoto.DATE -> R.string.date
        else -> R.string.front
    })

    fun move(kind: StockMoveKind): String = Texts.get(when (kind) {
        StockMoveKind.BOUGHT -> R.string.added
        StockMoveKind.EATEN -> R.string.eaten_2
        StockMoveKind.THROWN_AWAY -> R.string.thrown_away
        StockMoveKind.OPENED -> R.string.opened
        StockMoveKind.MOVED -> R.string.moved
        StockMoveKind.COOKED -> R.string.cooked
        else -> R.string.corrected
    })

    /** A row of the shopping list as a line of text: "Rice, 2 × 500 g (for Chicken and rice)". */
    fun row(row: ShoppingItem): String =
        listOfNotNull(row.name, row.amountText).joinToString(", ") + if (row.plans.isEmpty()) "" else row.why?.let { " ($it)" }.orEmpty()

    fun amount(line: BasketLine): String = if (line.byWeight) Format.grams(line.amount) else Format.number(line.amount)

    /** What is known of a line of the basket: the brand and the size, or that nobody knows it. */
    fun state(line: BasketLine): String = when (line.state) {
        BasketLine.State.SENDING -> Texts.get(R.string.not_looked_up_yet)
        BasketLine.State.UNKNOWN -> Texts.get(if (line.photos.isEmpty()) R.string.nobody_knows_this_barcode else R.string.photos_kept)
        BasketLine.State.UNREACHABLE -> Texts.get(R.string.open_food_facts_cannot_be_asked_now)
        BasketLine.State.KNOWN -> listOfNotNull(line.food?.brand, line.size?.let { measure(it, line.food) }).joinToString(" · ")
    }
}

/** Whether nothing is left of a lot. */
val StockItem.usedUp: Boolean get() = unit != StockUnit.STAPLE && left <= 0

/** What waits to be put away. */
val Inventory.waiting: List<StockItem> get() = items.filter { it.waiting }

/** How many days ahead a date is warned of. */
val Inventory.warnDays: Int get() = settings.warnDays ?: 3

/** A part of a lot to move or throw away, null when it is all of it. */
fun StockItem.partOf(amount: Double?): Double? = amount?.takeIf { it > 0 && it < left - 0.004 }

/**
 * The codes the live camera sees, frame after frame: a code counts when it was read twice shortly after each other (a single reading may be
 * wrong), and again only after the package was away: the camera looked at several pictures without it, for a while. A slow device that looks
 * seldom does not count the package lying there again.
 */
class SeenCodes(private val quiet: Long = 2000, private val frames: Int = 6) {
    private class Seen(var at: Long, var missed: Int = 0)

    private val seen = mutableMapOf<String, Seen>()
    private var candidate: String? = null
    private var candidateAt = 0L

    /** A picture looked at: the code in it (null: none) at a time in milliseconds. Whether it is a new package. */
    fun isNew(code: String?, at: Long): Boolean {
        seen.forEach { (one, last) -> if (one != code) last.missed++ }
        if (code == null) return false
        val before = seen[code]
        if (before != null && (at - before.at < quiet || before.missed < frames)) {
            before.at = at
            before.missed = 0
            return false
        }
        if (candidate != code || at - candidateAt > quiet) {
            candidate = code
            candidateAt = at
            return false
        }
        candidate = null
        seen[code] = Seen(at)
        return true
    }
}
