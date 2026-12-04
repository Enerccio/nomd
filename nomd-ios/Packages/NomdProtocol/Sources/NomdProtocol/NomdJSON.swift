import Foundation

/// The JSON coders of nomd's API. Dates are strings in the protocol (a day `2026-12-04`, a time with its offset), so the
/// coders need nothing but sorted keys (a stable body) and base64 for photos, which are Foundation's defaults.
public enum NomdJSON {
    public static func makeDecoder() -> JSONDecoder {
        JSONDecoder()
    }

    public static func makeEncoder() -> JSONEncoder {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
        return encoder
    }
}

extension Array where Element == NutrientValue {
    /// The value of a nutrient by its code (`energy`, `protein`...), nil when the list has none.
    public func value(_ code: String) -> Double? {
        first { $0.code == code }?.value
    }
}

// The messages with an `id` are identified by it (lists and sheets of SwiftUI take them as they are).
extension FoodSummary: Identifiable {}
extension Food: Identifiable {}
extension DiaryEntry: Identifiable {}
extension Exercise: Identifiable {}
extension Biometric: Identifiable {}
extension Stack: Identifiable {}
extension Cookware: Identifiable {}
