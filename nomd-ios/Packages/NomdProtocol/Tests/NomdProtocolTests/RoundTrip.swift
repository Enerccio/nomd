import Foundation
@testable import NomdProtocol

// No Testing here: with Foundation in the same file it needs a cross-import module that the Command Line Tools do not have.
// A fixture that fails throws, and the test (Generated/FixtureTests.swift) fails with it.

struct FixtureError: Error, CustomStringConvertible {
    let description: String
}

/// Decodes a sample of the server's JSON as `T`, encodes it again, and expects the same JSON.
func roundTrip<T: Codable & Equatable>(_ type: T.Type, _ json: String) throws {
    let original = try JSONSerialization.jsonObject(with: Data(json.utf8)) as AnyObject
    let value = try NomdJSON.makeDecoder().decode(T.self, from: Data(json.utf8))
    let again = try JSONSerialization.jsonObject(with: try NomdJSON.makeEncoder().encode(value)) as AnyObject
    guard original.isEqual(again) else {
        throw FixtureError(description: "\(T.self) came out different:\n\(original)\n\(again)")
    }
}

// Helpers of HandWrittenTests (which has no Foundation, see above).

func decode<T: Decodable>(_ type: T.Type, _ json: String) throws -> T {
    try NomdJSON.makeDecoder().decode(T.self, from: Data(json.utf8))
}

func encodeToString<T: Encodable>(_ value: T) throws -> String {
    String(decoding: try NomdJSON.makeEncoder().encode(value), as: UTF8.self)
}
