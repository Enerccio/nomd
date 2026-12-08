import Foundation

/// A number typed as a calculation: `144/30`, `3*60`, `(250-12)/2`, `2,5*4`, as the web's number fields take it. The
/// operators are `+ - * /` (also `× x · ÷ : −`) with parentheses and a leading minus; a decimal separator is a point or a
/// comma. Spaces do not matter.
public enum Formula {
    /// The value of the text, `nil` when it is blank or not a calculation (or divides by zero).
    public static func evaluate(_ text: String) -> Double? {
        var parser = Parser(Array(text.filter { !$0.isWhitespace }))
        guard !parser.chars.isEmpty, let value = try? parser.sum(), parser.at == parser.chars.count, value.isFinite else {
            return nil
        }
        return value
    }

    /// Whether the text is a calculation rather than a plain number.
    public static func isCalculation(_ text: String) -> Bool {
        let plain = text.trimmingCharacters(in: .whitespaces)
        return plain.range(of: #"^-?[0-9]*[.,]?[0-9]*$"#, options: .regularExpression) == nil
    }

    private struct Invalid: Error {}

    private struct Parser {
        let chars: [Character]
        var at = 0

        init(_ chars: [Character]) {
            self.chars = chars
        }

        mutating func sum() throws -> Double {
            var value = try product()
            while at < chars.count {
                switch chars[at] {
                case "+":
                    at += 1
                    value += try product()
                case "-", "−":
                    at += 1
                    value -= try product()
                default:
                    return value
                }
            }
            return value
        }

        mutating func product() throws -> Double {
            var value = try factor()
            while at < chars.count {
                switch chars[at] {
                case "*", "×", "x", "X", "·":
                    at += 1
                    value *= try factor()
                case "/", "÷", ":":
                    at += 1
                    let divisor = try factor()
                    guard divisor != 0 else { throw Invalid() }
                    value /= divisor
                default:
                    return value
                }
            }
            return value
        }

        mutating func factor() throws -> Double {
            guard at < chars.count else { throw Invalid() }
            let c = chars[at]
            if c == "-" || c == "−" || c == "+" {
                at += 1
                let value = try factor()
                return c == "+" ? value : -value
            }
            if c == "(" {
                at += 1
                let value = try sum()
                guard at < chars.count, chars[at] == ")" else { throw Invalid() }
                at += 1
                return value
            }
            var number = ""
            var separator = false
            while at < chars.count {
                let d = chars[at]
                if d.isASCII, d.isNumber {
                    number.append(d)
                } else if (d == "." || d == ",") && !separator {
                    separator = true
                    number.append(".")
                } else {
                    break
                }
                at += 1
            }
            guard number != "", number != ".", let value = Double(number) else { throw Invalid() }
            return value
        }
    }
}
