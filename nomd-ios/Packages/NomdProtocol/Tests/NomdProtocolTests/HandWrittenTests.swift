import Testing
@testable import NomdProtocol

/// What the samples do not cover: a newer server's values, fields left out, the constants.
@Suite struct HandWrittenTests {

    @Test func anEnumValueOfANewerServerIsKept() throws {
        let kind = try decode(FoodKind.self, "\"drink\"")
        #expect(kind == .unknown("drink"))
        #expect(kind.rawValue == "drink")
        #expect(try decode(FoodKind.self, "\"recipe\"") == .recipe)
        #expect(try encodeToString(FoodKind.supplement) == "\"supplement\"")
    }

    @Test func optionalFieldsAreLeftOutAndUnknownOnesIgnored() throws {
        #expect(try encodeToString(EntryChange(amount: 2)) == #"{"amount":2}"#)
        let value = try decode(NutrientValue.self, #"{"code":"energy","value":52,"newer":true}"#)
        #expect(value == NutrientValue(code: "energy", value: 52))
        #expect([value].value("energy") == 52)
        #expect([value].value("protein") == nil)
    }

    @Test func theConstantsAreTheServers() {
        #expect(NomdProtocolInfo.api == "/api/v1")
        #expect(NomdProtocolInfo.pairScheme == "nomd")
        #expect(AuthProtocolInfo.passwordGrant == "password")
    }
}
